package com.jiugeng.erp.customer;

import com.jiugeng.erp.iam.AuditTrail;
import com.jiugeng.erp.product.ProductCreated;
import com.jiugeng.erp.product.ProductCustomerSelection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class DefaultCustomerProductRegistration {
    private final JdbcClient jdbc;
    private final AuditTrail audit;
    DefaultCustomerProductRegistration(JdbcClient jdbc, AuditTrail audit) {
        this.jdbc = jdbc; this.audit = audit;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void register(ProductCreated event) {
        try {
            select(new ProductCustomerSelection(event.productId(), event.skus().stream()
                .map(s -> new ProductCustomerSelection.Sku(s.id(), s.code(), s.name(), null)).toList(), false, event.actor()));
        } catch (ProductCustomerSelection.RegistrationException e) {
            throw new ProductCreated.RegistrationException(e.getMessage());
        }
    }

    // Intentionally synchronous: either the product and all selected customer goods save, or none do.
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void select(ProductCustomerSelection event) {
        String defaultId = jdbc.sql("SELECT COALESCE(default_customer_id,'') FROM customer_preferences WHERE id=1 FOR UPDATE")
            .query(String.class).optional().orElse("");
        var requested = new java.util.TreeMap<String, List<ProductCustomerSelection.Sku>>();
        for (var sku : event.skus()) {
            var ids = sku.customerIds();
            if (ids == null) {
                if (defaultId.isBlank()) throw invalid(409, "DEFAULT_CUSTOMER_REQUIRED", "请先设置默认客户，或在关联客户中明确选择客户");
                ids = List.of(defaultId);
            }
            for (var id : ids.stream().distinct().toList()) requested.computeIfAbsent(id, ignored -> new java.util.ArrayList<>()).add(sku);
        }
        for (var entry : requested.entrySet()) {
            String customer = entry.getKey();
            String status = jdbc.sql("SELECT status FROM customer WHERE id=:id FOR UPDATE").param("id", customer)
                .query(String.class).optional().orElse("");
            for (var sku : entry.getValue()) {
                if (jdbc.sql("SELECT COUNT(*) FROM customer_product WHERE customer_id=:customer AND variant_id=:variant AND deleted_at IS NULL")
                    .param("customer", customer).param("variant", sku.id()).query(Long.class).single() > 0) continue;
                if (!customer.equals(defaultId) && !event.canManageCustomers())
                    throw invalid(403, "CUSTOMER_LINK_FORBIDDEN", "关联其他客户需要客户资料编辑权限");
                if (!"ACTIVE".equals(status)) throw invalid(409, customer.equals(defaultId) ? "DEFAULT_CUSTOMER_REQUIRED" : "CUSTOMER_DISABLED", "所选客户已停用或不存在，请重新选择");
                String code = sku.code().startsWith("SYS-SKU-") ? "" : sku.code();
                if (!code.isBlank() && jdbc.sql("SELECT COUNT(*) FROM customer_product WHERE customer_id=:customer AND UPPER(TRIM(sku_code))=:code AND variant_id<>:variant AND deleted_at IS NULL")
                    .param("customer", customer).param("code", code.trim().toUpperCase(java.util.Locale.ROOT)).param("variant", sku.id()).query(Long.class).single() > 0)
                    throw invalid(409, "CUSTOMER_SKU_CODE_DUPLICATE", "所选客户已有相同 SKU 编码，请在客户商品中核对");
                String id = UUID.randomUUID().toString();
                jdbc.sql("""
                    INSERT INTO customer_product(id,customer_id,product_id,variant_id,sku_code,product_name,
                        supply_price,price_unit,status,created_by,updated_by)
                    VALUES(:id,:customer,:product,:variant,:sku,:name,NULL,'套','ACTIVE',:actor,:actor)
                    """).params(Map.of("id", id, "customer", customer, "product", event.productId(), "variant", sku.id(),
                        "sku", code, "name", sku.name(), "actor", event.actor().userId())).update();
                var actor = event.actor();
                audit.record(new AuditTrail.BusinessOperation(actor.userId(), actor.loginName(), actor.displayName(),
                    "CUSTOMER_PRODUCT_CREATE", "CUSTOMER_PRODUCT", id, true, null,
                    Map.of("customerId", customer, "variantId", sku.id(), "supplyPrice", "未定价", "priceUnit", "套", "status", "ACTIVE", "source", "PRODUCT_CUSTOMER_SELECTION"),
                    "产品保存同步建立客户商品"));
            }
        }
    }
    private ProductCustomerSelection.RegistrationException invalid(int status, String code, String message) {
        return new ProductCustomerSelection.RegistrationException(status, code, message);
    }
}
