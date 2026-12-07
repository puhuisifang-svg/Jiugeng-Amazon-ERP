package com.jiugeng.erp.customer;

import static com.jiugeng.erp.customer.ReplenishmentTypes.*;
import com.jiugeng.erp.iam.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController @Profile("!mock") @Validated @RequestMapping("/api/v1/fba/replenishment-plans")
class ReplenishmentController {
    private final ReplenishmentService service;
    private final ReplenishmentExport exporter;
    private final AuditHistoryLookup history;
    ReplenishmentController(ReplenishmentService service,ReplenishmentExport exporter,AuditHistoryLookup history){this.service=service;this.exporter=exporter;this.history=history;}
    @GetMapping @PreAuthorize("hasAuthority('replenishment.read')")
    CustomerTypes.Page<Summary> list(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String customerId,@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,@RequestParam(defaultValue="0") @Min(0) @Max(100000) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){return service.list(q,customerId,from,to,page,size);}
    @GetMapping("/products") @PreAuthorize("hasAuthority('replenishment.read')")
    CustomerTypes.Page<Product> products(@RequestParam String customerId,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") @Min(0) @Max(100000) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){return service.choices(customerId,q,page,size);}
    @GetMapping("/related") @PreAuthorize("hasAuthority('replenishment.read')")
    List<Related> related(@RequestParam String customerId,@RequestParam List<String> ids,@RequestParam(defaultValue="") String exclude){return service.related(customerId,ids,exclude);}
    @GetMapping("/{id}") @PreAuthorize("hasAuthority('replenishment.read')") View get(@PathVariable String id){return service.get(id);}
    @PostMapping @PreAuthorize("hasAuthority('replenishment.write')") View create(@Valid @RequestBody Input input,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal AuthenticatedActor actor){return service.save(null,input,actor,key);}
    @PutMapping("/{id}") @PreAuthorize("hasAuthority('replenishment.write')") View update(@PathVariable String id,@Valid @RequestBody Input input,@AuthenticationPrincipal AuthenticatedActor actor){return service.save(id,input,actor,null);}
    @DeleteMapping("/{id}") @PreAuthorize("hasAuthority('replenishment.delete')") @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id,@RequestParam @Min(0) long version,@AuthenticationPrincipal AuthenticatedActor actor){service.delete(id,version,actor);}
    @GetMapping("/{id}/history") @PreAuthorize("hasAuthority('replenishment.read')")
    AuditHistoryLookup.HistoryPage history(@PathVariable String id,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){service.get(id);return history.page("FBA_REPLENISHMENT_PLAN",id,page,size);}
    @GetMapping("/{id}/image-data") @PreAuthorize("hasAuthority('replenishment.export')")
    View imageData(@PathVariable String id){return service.get(id);}
    @GetMapping("/{id}/export") @PreAuthorize("hasAuthority('replenishment.export')")
    ResponseEntity<byte[]> export(@PathVariable String id,@RequestParam(defaultValue="false") boolean needed){var view=service.get(id);return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+view.number()+".xlsx\"").contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).body(exporter.export(view,needed));}
}
