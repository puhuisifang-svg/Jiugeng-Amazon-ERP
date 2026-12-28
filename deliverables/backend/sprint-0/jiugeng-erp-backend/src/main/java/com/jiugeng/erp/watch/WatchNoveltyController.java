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

@RestController @Profile("!mock") @RequestMapping("/api/v1/watch/events")
class WatchNoveltyController {
    private final JdbcClient jdbc;private final WatchRepository repository;private final AuditTrail audit;
    WatchNoveltyController(JdbcClient jdbc,WatchRepository repository,AuditTrail audit){this.jdbc=jdbc;this.repository=repository;this.audit=audit;}
    record Mark(Long version,String action){}
    @PutMapping("/{id}/novelty") @PreAuthorize("hasAuthority('watch.write')") @Transactional
    WatchTypes.EventView mark(@PathVariable String id,@RequestBody Mark input,@AuthenticationPrincipal AuthenticatedActor actor){
        if(input==null||input.version()==null||input.action()==null||!Set.of("CONFIRMED","EXCLUDED","RESET").contains(input.action()))throw new WatchException(400,"WATCH_NOVELTY_INPUT","请选择确认新品、排除或撤销人工标记，并提供版本号");
        repository.lockEvent(id);var old=repository.event(id).orElseThrow();
        if(input.version()!=old.noveltyVersion())throw new WatchException(409,"WATCH_NOVELTY_VERSION","人工标记已更新，请刷新后重试");
        jdbc.sql("UPDATE watch_new_product_event SET novelty_override=:mark,novelty_version=novelty_version+1 WHERE id=:id").param("mark",input.action().equals("RESET")?null:input.action()).param("id",id).update();
        audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),"WATCH_NOVELTY_MARK","WATCH",id,true,Map.of("mark",Objects.toString(old.noveltyOverride(),"AUTO")),Map.of("mark",input.action()),"新品人工标记"));
        return repository.event(id).orElseThrow();
    }
}
