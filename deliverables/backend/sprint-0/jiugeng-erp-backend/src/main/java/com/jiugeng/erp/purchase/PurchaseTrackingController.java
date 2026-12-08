package com.jiugeng.erp.purchase;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Remote queries deliberately run without a database transaction. */
@RestController @Profile("!mock")
@RequestMapping("/api/v1/purchases/manage")
class PurchaseTrackingController {
    private final JdbcClient jdbc;
    private final Kuaidi100Tracking tracking;
    PurchaseTrackingController(JdbcClient jdbc, Kuaidi100Tracking tracking) { this.jdbc=jdbc; this.tracking=tracking; }
    record Identify(String trackingNumber) {}
    @PostMapping("/{orderId}/tracking/identify")
    @PreAuthorize("hasAuthority('purchases.write')")
    Kuaidi100Tracking.Identification identify(@PathVariable String orderId,@RequestBody Identify input) {
        if(jdbc.sql("SELECT COUNT(*) FROM purchase_order WHERE id=:id").param("id",orderId).query(Long.class).single()==0)
            throw new PurchaseException(404,"PURCHASE_NOT_FOUND","采购单不存在");
        return tracking.identify(input.trackingNumber());
    }
    record Query(String carrierCode, String phone) {}
    @PostMapping("/{orderId}/shipments/{shipmentId}/tracking")
    @PreAuthorize("hasAuthority('purchases.read')")
    Kuaidi100Tracking.Result query(@PathVariable String orderId, @PathVariable String shipmentId, @RequestBody(required=false) Query input) {
        var shipment=shipmentId.equals("legacy")?jdbc.sql("SELECT carrier,tracking_number FROM purchase_order WHERE id=:order AND NOT EXISTS (SELECT 1 FROM purchase_shipment WHERE order_id=:order)").param("order",orderId)
            .query((r,n)->new String[]{r.getString(1),r.getString(2)}).optional().orElseThrow(()->new PurchaseException(404,"PURCHASE_SHIPMENT_NOT_FOUND","原物流资料已转为运单，请刷新列表")):jdbc.sql("SELECT carrier,tracking_number FROM purchase_shipment WHERE id=:id AND order_id=:order")
            .param("id",shipmentId).param("order",orderId).query((r,n)->new String[]{r.getString(1),r.getString(2)}).optional()
            .orElseThrow(()->new PurchaseException(404,"PURCHASE_SHIPMENT_NOT_FOUND","运单不存在或不属于该采购单"));
        return tracking.query(shipment[0],shipment[1],input==null?null:input.carrierCode(),input==null?null:input.phone());
    }
}
