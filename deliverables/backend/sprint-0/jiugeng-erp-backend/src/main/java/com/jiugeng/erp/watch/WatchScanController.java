package com.jiugeng.erp.watch;

import com.jiugeng.erp.iam.AuthenticatedActor;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @Profile("!mock") @RequestMapping("/api/v1/watch/discovery/ai")
@PreAuthorize("hasAuthority('watch.read') and hasAuthority('watch.write')")
class WatchScanController {
    private final WatchScanTasks tasks;
    WatchScanController(WatchScanTasks tasks){this.tasks=tasks;}
    @ExceptionHandler(ResponseStatusException.class)
    org.springframework.http.ResponseEntity<Map<String,String>> error(ResponseStatusException ex){
        return org.springframework.http.ResponseEntity.status(ex.getStatusCode())
            .body(Map.of("detail",Objects.requireNonNullElse(ex.getReason(),"初筛请求未完成")));
    }
    @GetMapping @Transactional(readOnly=true)
    WatchScanTasks.History history(@AuthenticationPrincipal AuthenticatedActor actor,
            @RequestParam(defaultValue="1") int page,@RequestParam(required=false) Set<String> keys){
        return tasks.history(actor.userId(),page,keys==null?Set.of():keys);
    }
    @PostMapping @Transactional
    List<WatchScanTasks.Task> submit(@AuthenticationPrincipal AuthenticatedActor actor,
                                    @RequestBody List<WatchScanTasks.Request> items){
        return tasks.submit(actor.userId(),items);
    }
    @DeleteMapping("/{id}") @Transactional
    void cancel(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable String id){
        tasks.cancel(actor.userId(),id);
    }
}
