package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.JsonNode;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;

@RestController @Profile("!mock") @RequestMapping("/api/v1/oalur")
@PreAuthorize("hasAuthority('system.users.manage')")
class OalurController {
    private final OalurSync sync;
    private final OalurBudget budget;
    OalurController(OalurSync sync,OalurBudget budget){this.sync=sync;this.budget=budget;}
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    org.springframework.http.ResponseEntity<?> error(org.springframework.web.server.ResponseStatusException error){
        return org.springframework.http.ResponseEntity.status(error.getStatusCode())
            .body(java.util.Map.of("detail",java.util.Objects.toString(error.getReason(),"鸥鹭请求失败")));
    }
    record Summary(@JsonUnwrapped OalurSync.Status status,OalurBudget.Balance erpQuota){}
    @GetMapping("/status") Object status(){return new Summary(sync.status(),budget.current());}
    @PostMapping("/key/initialize") Object initializeKey(@RequestParam long revision,@AuthenticationPrincipal AuthenticatedActor actor){
        sync.initializeKey(revision,actor);
        return status();
    }
    @GetMapping("/erp-quota") Object erpQuota(){return budget.current();}
    @PutMapping("/erp-quota") Object erpQuota(@RequestBody JsonNode input,@AuthenticationPrincipal AuthenticatedActor actor){
        return budget.configure(input,actor);
    }
    @GetMapping("/runs") Object runs(){return sync.runs(20);}
    @GetMapping("/items") Object items(@RequestParam(defaultValue="0") int page){return sync.page(page);}
    record Credentials(String appId,String secret,boolean useSaved,boolean confirmIssue){
        @Override public String toString(){return "[private]";}
    }
    @PutMapping("/application") void bind(@RequestBody Credentials input,@RequestParam long revision,@AuthenticationPrincipal AuthenticatedActor actor){
        sync.bindApplication(input.appId(),input.secret(),input.useSaved(),input.confirmIssue(),revision,actor);
    }
    record ExistingToken(String token){
        @Override public String toString(){return "[private]";}
    }
    @PutMapping("/access-token") void useExisting(@RequestBody ExistingToken input,@RequestParam long revision,@AuthenticationPrincipal AuthenticatedActor actor){
        sync.bindToken(input.token(),revision,actor);
    }
    @PostMapping("/quota") void quota(){sync.refreshQuota();}
    @PutMapping("/settings") void settings(@RequestBody OalurSync.Settings input,@AuthenticationPrincipal AuthenticatedActor actor){
        sync.settings(input,actor);
    }
    @GetMapping("/estimate") Object estimate(@RequestParam OalurPool.Mode mode){return sync.estimate(mode);}
    @PostMapping("/sync") void manual(@AuthenticationPrincipal AuthenticatedActor actor,
            @RequestParam(defaultValue="SMART") OalurPool.Mode mode,@RequestParam(defaultValue="false") boolean confirmed){
        MarketQuery.valid(mode!=OalurPool.Mode.FORCE||confirmed,"请先确认强制刷新");
        sync.manual(actor,mode);
    }
    @PostMapping("/monitoring") @PreAuthorize("hasAuthority('monitoring.read')")
    Object monitoring(@RequestBody List<String> ids){return sync.facts(ids,1);}
    @PostMapping("/candidates") @PreAuthorize("hasAuthority('selection.read')")
    Object candidates(@RequestBody List<String> ids){return sync.facts(ids,2);}
}

@Component @Profile("!mock & !test")
class OalurPolling {
    private final OalurSync sync;
    private final AtomicBoolean running=new AtomicBoolean();
    OalurPolling(OalurSync sync){this.sync=sync;}
    // Never occupy Spring's shared scheduler thread, including while a browser is waiting for a page.
    @Scheduled(fixedDelay=5000,initialDelay=10000)
    void poll(){
        if(running.compareAndSet(false,true))Thread.startVirtualThread(()->{
            try{sync.tick(Instant.now());}finally{running.set(false);}
        });
    }
}
