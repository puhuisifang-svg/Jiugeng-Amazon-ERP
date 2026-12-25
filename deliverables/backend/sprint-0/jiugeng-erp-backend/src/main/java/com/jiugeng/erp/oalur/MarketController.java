package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.*;
import static com.jiugeng.erp.oalur.MarketQuery.*;

@RestController @Profile("!mock") @RequestMapping("/api/v1/oalur")
@PreAuthorize("hasAuthority('selection.read')")
class MarketController {
    private final OalurPool pool;private final OalurStore store;private final OalurSync sync;private final JdbcClient db;private final ObjectMapper json;
    MarketController(OalurPool pool,OalurStore store,OalurSync sync,JdbcClient db,ObjectMapper json){
        this.pool=pool;this.store=store;this.sync=sync;this.db=db;this.json=json;
    }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> error(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("detail",Objects.toString(e.getReason(),"请检查查询条件")));}
    @ExceptionHandler(OalurChannel.Halt.class)
    ResponseEntity<?> failure(OalurChannel.Halt e){return ResponseEntity.status(409).body(Map.of("detail",e.detail));}
    @PostMapping("/market/local")
    Object read(@RequestBody JsonNode body){return query(body,OalurPool.Mode.LOCAL);}
    @PostMapping("/market/query") @PreAuthorize("hasAuthority('selection.read') and hasAuthority('selection.write')")
    Object run(@RequestBody JsonNode body){return query(body,OalurPool.Mode.SMART);}
    private Object query(JsonNode body,OalurPool.Mode mode){
        var q=parse(body,json);
        var module=text(body,"module",20);
        valid(Set.of("search","new","opportunity","keywords","candidate","development").contains(module),"功能来源无效");
        var res=pool.load(q,mode,module,sync::marketAccess);
        ObjectNode answer=json.valueToTree(res);
        if(q.asin()!=null){
            var product=store.products(List.of(q.asin())).get(q.asin());
            if(product!=null)answer.set("product",product);
        }
        if(res.data()!=null&&res.observedAt()!=null&&Set.of("SEARCH","EXACT_WEEK","EXACT_MONTH","WEEK","MONTH","MARKET","REVERSE").contains(q.kind())){
            long version=Instant.parse(res.observedAt()).getEpochSecond();
            if(mode==OalurPool.Mode.LOCAL&&q.exact()){
                var saved=store.find(q);
                if(saved==null||saved.empty()!=null||saved.at()!=version||saved.data()==null
                    ||!saved.data().path("rows").equals(res.data().path("rows"))){
                    if(res.state().equals("HIT"))answer.put("note",res.note()+"。按需查询可保存这组分析资料");
                    return answer;
                }
            }
            answer.put("subjectId",q.id().substring(0,36)).put("revision",version);
        }
        return answer;
    }
    @GetMapping("/market/library")
    Object library(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int page){
        valid(page>=0&&page<50000&&q.length()<=120,"查询条件无效");
        var term="%"+q.strip().toUpperCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%";
        var ids=db.sql("""
            SELECT asin,MAX(received) dt FROM oalur_pool WHERE kind IN ('PROFILE','MARKET','MONTHLY','REVERSE','DAILY','SIZE','FEES') AND payload IS NOT NULL
            AND (asin LIKE :q ESCAPE '!' OR UPPER(payload) LIKE :q ESCAPE '!') GROUP BY asin ORDER BY dt DESC,asin LIMIT 41 OFFSET :offset
            """).param("q",term).param("offset",page*40).query((r,n)->r.getString(1)).list();
        var visible=ids.stream().limit(40).toList();
        var data=store.products(visible);
        return Map.of("more",ids.size()>40,"rows",visible.stream().map(data::get).filter(Objects::nonNull).toList());
    }
    @GetMapping("/market/recent")
    Object recent(){
        return db.sql("""
          SELECT kind,asin,subject,query_json,received FROM oalur_pool WHERE payload IS NOT NULL
          AND kind IN ('REVERSE','FREQUENCY','DISTRIBUTION','WEEK','MONTH','EXACT_WEEK','EXACT_MONTH') ORDER BY received DESC,cache_id LIMIT 20
          """).query((r,n)->{
            var p=store.decode(r.getString(4));
            var words=new ArrayList<String>();
            p.path("keywords").forEach(k->words.add(k.asText()));
            return json.createObjectNode().put("kind",r.getString(1)).put("asin",Objects.toString(r.getString(2),""))
                .put("term",p.path("keyword").asText(String.join(",",words))).put("period",p.path("period").asText(""))
                .put("page",p.path("page_no").asInt(1)).put("label",r.getString(3))
                .put("at",Instant.ofEpochSecond(r.getLong(5)).toString());
        }).list();
    }
    @GetMapping("/market/history") @PreAuthorize("hasAuthority('monitoring.read') or hasAuthority('selection.read')")
    Object history(@RequestParam String asin,org.springframework.security.core.Authentication principal){
        product("MARKET",asin);
        if(principal.getAuthorities().stream().noneMatch(a->a.getAuthority().equals("selection.read"))&&!sync.facts(List.of(asin),1).containsKey(asin))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"该商品不在监控范围");
        return db.sql("SELECT day_key,payload FROM oalur_history WHERE asin=:a AND kind='MARKET' ORDER BY day_key DESC LIMIT 90")
            .param("a",asin).query((r,n)->store.decode(r.getString(2)).put("day",r.getString(1))).list();
    }
    @GetMapping("/market/reviews")
    Object reviews(@RequestParam String asin,@RequestParam(defaultValue="false") boolean parent){
        product("MARKET",asin);
        return db.sql("SELECT payload FROM oalur_review WHERE asin=:a AND is_parent=:p ORDER BY received DESC,review_key LIMIT 500")
            .param("a",asin).param("p",parent).query((r,n)->store.decode(r.getString(1))).list();
    }
    @GetMapping("/market/mine")
    Object mine(@AuthenticationPrincipal AuthenticatedActor actor,@RequestParam String type){
        return db.sql("SELECT item_key,payload,changed_at FROM oalur_workspace WHERE owner_id=:u AND item_type=:t ORDER BY changed_at DESC LIMIT 500")
            .param("u",actor.userId()).param("t",type).query((r,n)->Map.of("key",r.getString(1),"data",store.decode(r.getString(2)),"at",r.getString(3))).list();
    }
    @PutMapping("/market/mine") @PreAuthorize("hasAuthority('selection.read') and hasAuthority('selection.write')")
    void save(@AuthenticationPrincipal AuthenticatedActor actor,@RequestBody JsonNode body){
        var type=text(body,"type",24);var key=text(body,"key",150);var data=body.path("data");
        valid(Set.of("CALC","TERM","PLAN","OPINION","ALERT").contains(type)&&!key.isBlank(),"保存类型不正确");
        if(body.path("remove").asBoolean()){
            db.sql("DELETE FROM oalur_workspace WHERE owner_id=:u AND item_type=:t AND item_key=:k")
                .param("u",actor.userId()).param("t",type).param("k",key).update();return;
        }
        valid(data.isObject()&&data.toString().length()<=(type.equals("OPINION")?40000:14000),"内容过长");
        db.sql("""
          INSERT INTO oalur_workspace(owner_id,item_type,item_key,payload,changed_at) VALUES(:u,:t,:k,:p,:d)
          ON DUPLICATE KEY UPDATE payload=:p,changed_at=:d
          """).param("u",actor.userId()).param("t",type).param("k",key).param("p",data.toString()).param("d",Instant.now().toString()).update();
    }
    @GetMapping("/pool") @PreAuthorize("hasAuthority('system.users.manage')")
    Object pool(@RequestParam(defaultValue="0") int page){
        valid(page>=0&&page<=50000,"页码无效");
        var policy=store.policy();
        var rows=db.sql("SELECT kind,subject,received,empty_at,note,CASE WHEN kind IN ('EXACT_MONTH','EXACT_WEEK') THEN payload END FROM oalur_pool ORDER BY COALESCE(empty_at,received) DESC,cache_id LIMIT 30 OFFSET :n")
            .param("n",page*30).query((r,n)->{
                var o=json.createObjectNode().put("kind",r.getString(1)).put("subject",r.getString(2)).put("note",r.getString(5));
                var empty=r.getObject(4,Long.class);
                long received=r.getLong(3);
                if(received>0)o.put("at",Instant.ofEpochSecond(received).toString());
                long until=empty==null?OalurWords.expiry(r.getString(1),store.decode(r.getString(6)),received,policy):empty+policy.get("EMPTY")*3600L;
                return o.put("negative",empty!=null).put("until",Instant.ofEpochSecond(until).toString());
            }).list();
        var metrics=db.sql("""
          SELECT module_name,kind,outcome,SUM(hits) amount FROM oalur_usage WHERE day_key>=:since
          GROUP BY module_name,kind,outcome ORDER BY module_name,kind,outcome
          """).param("since",LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(29).toString())
            .query((r,n)->Map.of("module",r.getString(1),"kind",r.getString(2),"outcome",r.getString(3),"count",r.getLong(4))).list();
        return Map.of("policy",policy,"rows",rows,"usage",metrics,
            "total",db.sql("SELECT COUNT(*) FROM oalur_pool").query(Long.class).single(),
            "products",db.sql("SELECT COUNT(DISTINCT asin) FROM oalur_pool WHERE kind IN ('PROFILE','MARKET','MONTHLY','REVERSE','DAILY','SIZE','FEES') AND payload IS NOT NULL").query(Long.class).single(),
            "reviews",db.sql("SELECT COUNT(*) FROM oalur_review").query(Long.class).single(),
            "history",db.sql("SELECT COUNT(*) FROM oalur_history").query(Long.class).single());
    }
    @PutMapping("/pool") @PreAuthorize("hasAuthority('system.users.manage')") @Transactional
    void policy(@RequestBody Map<String,Integer> settings){
        var current=store.policy();
        valid(settings.keySet().equals(current.keySet()),"时效项目有变动，请重新加载");
        settings.forEach((k,v)->{
            valid(v!=null&&v>0&&v<=8760,"有效期必须在 1 至 8760 小时之间");
            db.sql("UPDATE oalur_policy SET hours=:h WHERE kind=:k").param("h",v).param("k",k).update();
        });
    }
}
