package com.jiugeng.erp.dashboard;

import static com.jiugeng.erp.dashboard.DashboardTypes.*;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.dashboard.DashboardController.ShipmentRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!mock")
@RequestMapping("/api/v1/dashboard-maintenance/fba-batches")
@PreAuthorize("hasAuthority('dashboard.shipments.manage')")
class ShipmentBatchController {
    private final ShipmentBatchService service;
    ShipmentBatchController(ShipmentBatchService service){this.service=service;}
    record Create(@NotNull BatchDetails details,@NotBlank String scope,@NotEmpty @Size(max=200) List<@NotNull @Valid ShipmentRequest> items) {}
    record Add(@Min(0) long version,@NotBlank String scope,@NotEmpty @Size(max=200) List<@NotNull @Valid ShipmentRequest> items) {}
    record Update(@NotNull BatchDetails details,@Min(0) long version) {}
    @PostMapping FbaBatch create(@Valid @RequestBody Create request,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal AuthenticatedActor actor){return service.create(request.details(),request.scope(),request.items(),key,actor);}
    @PostMapping("/{id}/items") FbaBatch add(@PathVariable String id,@Valid @RequestBody Add request,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal AuthenticatedActor actor){return service.add(id,request.version(),request.scope(),request.items(),key,actor);}
    @PutMapping("/{id}") FbaBatch update(@PathVariable String id,@Valid @RequestBody Update request,@AuthenticationPrincipal AuthenticatedActor actor){return service.update(id,request.details(),request.version(),actor);}
}
