package com.jiugeng.erp.watch;

import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.iam.AuditTrail;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @Profile("!mock") @RequestMapping("/api/v1/watch")
@Transactional
class WatchWorkbench {
    private final com.jiugeng.erp.selection.SelectionCandidateGateway candidates;private final JdbcClient jdbc;private final WatchRepository repository;private final AuditTrail audit;
    WatchWorkbench(JdbcClient jdbc,WatchRepository repository,AuditTrail audit,com.jiugeng.erp.selection.SelectionCandidateGateway candidates){this.candidates=candidates;this.jdbc=jdbc;this.repository=repository;this.audit=audit;}
    record StoreEdit(Long version,String name,String owner,String remark,boolean enabled){}
    record EventEdit(Long version,boolean ignored,String reason){}
    record Product(String asin,String firstDetectedAt,boolean online,String source){}
    record Detail(WatchTypes.StoreView store,List<WatchTypes.RunView> runs,List<Product> products,List<Map<String,Object>> automaticProducts){}
    @GetMapping("/today") @PreAuthorize("hasAuthority('watch.read')") @Transactional(readOnly=true)
    List<WatchRepository.TodayCounts> today(){
        var zone=java.time.ZoneId.of("Asia/Shanghai");
        var day=java.time.LocalDate.now(zone);
        return repository.today(day.atStartOfDay(zone).toInstant(),day.plusDays(1).atStartOfDay(zone).toInstant());
    }
    @GetMapping("/stores/{id}") @PreAuthorize("hasAuthority('watch.read')")
    Detail detail(@PathVariable String id){
        var store=repository.store(id).orElseThrow(()->error(404,"店铺不存在"));
        var active=repository.baseline(id);
        var products=jdbc.sql("SELECT a.asin,MIN(r.completed_at) AS first_at FROM watch_snapshot_asin a JOIN watch_run r ON r.id=a.run_id WHERE r.store_id=:id AND r.decision='PROMOTED' GROUP BY a.asin ORDER BY first_at DESC,a.asin")
            .param("id",id).query((r,n)->new Product(r.getString("asin"),r.getTimestamp("first_at").toInstant().toString(),active.contains(r.getString("asin")),"MANUAL")).list();
        var automatic=jdbc.sql("SELECT provider,asin,title,image_url AS imageUrl,price,price_type AS priceType,rating,(SELECT MIN(history.first_at) FROM watch_presence history WHERE history.store_id=p.store_id AND history.asin=p.asin) AS firstAt,last_at AS lastAt,missing_count AS missingCount,missing_at AS missingAt FROM watch_presence p WHERE store_id=:id AND NOT EXISTS (SELECT 1 FROM watch_presence newer WHERE newer.store_id=p.store_id AND newer.asin=p.asin AND (newer.last_at>p.last_at OR (newer.last_at=p.last_at AND newer.provider>p.provider))) ORDER BY first_at DESC,asin").param("id",id).query().listOfRows();
        return new Detail(store,repository.recentRuns(id),products,automatic);
    }
    record CandidateRequest(String asin){}
    @PostMapping("/stores/{id}/candidates") @PreAuthorize("hasAuthority('watch.read') and hasAuthority('selection.write')")
    com.jiugeng.erp.selection.SelectionCandidateGateway.Confirmation addCandidate(@PathVariable String id,@RequestBody CandidateRequest input,@AuthenticationPrincipal AuthenticatedActor actor){
        var store=repository.store(id).orElseThrow(()->error(404,"店铺不存在"));
        if(jdbc.sql("SELECT removed FROM watch_store WHERE id=:id").param("id",id).query(Boolean.class).single())throw error(409,"店铺已移除");
        String asin=input.asin()==null?"":input.asin().trim().toUpperCase(Locale.ROOT);
        return jdbc.sql("SELECT asin,title,image_url,first_at FROM watch_presence WHERE store_id=:id AND asin=:asin ORDER BY last_at DESC LIMIT 1").param("id",id).param("asin",asin).query((r,n)->candidates.confirmStoreProduct(r.getString(1),r.getString(2),r.getString(3),id,store.storeName(),r.getTimestamp(4).toInstant(),actor)).optional().orElseThrow(()->error(404,"该店铺没有此商品，请刷新列表后重试"));
    }
    @GetMapping("/stores/{id}/events") @PreAuthorize("hasAuthority('watch.read')")
    List<WatchTypes.EventView> events(@PathVariable String id){
        repository.store(id).orElseThrow(()->error(404,"店铺不存在"));
        return repository.storeEvents(id);
    }
    @PutMapping("/stores/{id}") @PreAuthorize("hasAuthority('watch.write')")
    WatchTypes.StoreView edit(@PathVariable String id,@RequestBody StoreEdit in,@AuthenticationPrincipal AuthenticatedActor actor){
        repository.lockStore(id);var store=repository.store(id).orElseThrow();version(in.version(),store.version());
        if(jdbc.sql("SELECT removed FROM watch_store WHERE id=:id").param("id",id).query(Boolean.class).single())throw error(409,"店铺已移除，请重新添加");
        if(in.name()==null||in.name().isBlank()||in.name().length()>200||in.owner()!=null&&in.owner().length()>100||in.remark()!=null&&in.remark().length()>1000)throw error(400,"名称必填，名称/监控人/备注长度超限");
        jdbc.sql("UPDATE watch_store SET store_name=:name,owner_name=:owner,remark=:remark,status=:status,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id")
            .param("id",id).param("name",in.name().trim()).param("owner",in.owner()).param("remark",in.remark()).param("status",in.enabled()?"ACTIVE":"DISABLED").update();
        record(actor,"WATCH_STORE_UPDATE",id);return repository.store(id).orElseThrow();
    }
    record RemarkEdit(Long version,String remark){}
    @PatchMapping("/stores/{id}/remark") @PreAuthorize("hasAuthority('watch.write')")
    WatchTypes.StoreView remark(@PathVariable String id,@RequestBody RemarkEdit in,@AuthenticationPrincipal AuthenticatedActor actor){
        repository.lockStore(id);var store=repository.store(id).orElseThrow();version(in.version(),store.version());
        if(in.remark()==null||in.remark().length()>1000)throw error(400,"备注不能超过1000字");
        jdbc.sql("UPDATE watch_store SET remark=:remark,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id AND removed=FALSE")
            .param("remark",in.remark()).param("id",id).update();
        record(actor,"WATCH_STORE_REMARK",id);return repository.store(id).orElseThrow();
    }
    @DeleteMapping("/stores/{id}") @PreAuthorize("hasAuthority('watch.remove')")
    void remove(@PathVariable String id,@RequestParam Long version,@AuthenticationPrincipal AuthenticatedActor actor){
        repository.lockStore(id);var store=repository.store(id).orElseThrow();version(version,store.version());
        jdbc.sql("UPDATE watch_store SET removed=TRUE,status='DISABLED',version=version+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id")
            .param("id",id).update();
        record(actor,"WATCH_STORE_REMOVE",id);
    }
    @PutMapping("/events/{id}/handling") @PreAuthorize("hasAuthority('watch.write')")
    WatchTypes.EventView handling(@PathVariable String id,@RequestBody EventEdit in,@AuthenticationPrincipal AuthenticatedActor actor){
        repository.lockEvent(id);var event=repository.event(id).orElseThrow();version(in.version(),event.version());
        if(event.candidateId()!=null)throw error(409,"已转候选的来源关系不可解除");
        if(in.ignored()&&(in.reason()==null||in.reason().isBlank()||in.reason().length()>1000))throw error(400,"忽略原因必填且不超过1000字");
        jdbc.sql("UPDATE watch_new_product_event SET ignored=:ignored,ignore_reason=:reason,version=version+1 WHERE id=:id").param("id",id).param("ignored",in.ignored()).param("reason",in.ignored()?in.reason().trim():null).update();
        record(actor,in.ignored()?"WATCH_EVENT_IGNORE":"WATCH_EVENT_RESTORE",id);return repository.event(id).orElseThrow();
    }
    private void version(Long expected,long current){if(expected==null)throw error(400,"版本号必填");if(expected!=current)throw error(409,"记录已更新，请刷新后重试");}
    private WatchException error(int status,String message){return new WatchException(status,"WATCH_WORKBENCH",message);}
    private void record(AuthenticatedActor actor,String action,String id){audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),action,"WATCH",id,true,null,null,"监控工作台更新"));}
}
