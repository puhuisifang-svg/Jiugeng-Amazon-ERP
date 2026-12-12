package com.jiugeng.erp.customer;

import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Minimal selector: no contact details, prices or private customer fields. */
@RestController
@Profile("!mock")
@RequestMapping("/api/v1/customers/product-links")
class ProductCustomerLinks {
    private final JdbcClient jdbc;
    ProductCustomerLinks(JdbcClient jdbc) { this.jdbc = jdbc; }
    record Customer(String id, String name, String status, boolean defaultCustomer, boolean selectable) {}
    record Link(String variantId, String customerId, String status) {}
    record Page(List<Customer> items, long totalCount, List<Link> links) {}

    @GetMapping
    @PreAuthorize("hasAuthority('products.write')")
    @Transactional(readOnly = true)
    Page list(@RequestParam(required = false) @Size(max = 100) List<@Size(max = 36) String> variantIds,
              @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page,
              @RequestParam(defaultValue = "100") @Min(1) @Max(100) int size, Authentication auth) {
        boolean read = has(auth, "customers.read"), write = has(auth, "customers.write");
        String defaultId = jdbc.sql("SELECT COALESCE(default_customer_id,'') FROM customer_preferences WHERE id=1")
            .query(String.class).optional().orElse("");
        String filter = " FROM customer WHERE (:read=TRUE OR id=:default) ";
        var items = jdbc.sql("SELECT id,name,status " + filter + "ORDER BY CASE WHEN id=:default THEN 0 ELSE 1 END,name,id LIMIT :size OFFSET :offset")
            .param("read", read).param("default", defaultId).param("size", size).param("offset", page * size)
            .query((r,n) -> new Customer(r.getString(1), r.getString(2), r.getString(3), defaultId.equals(r.getString(1)),
                "ACTIVE".equals(r.getString(3)) && (write || defaultId.equals(r.getString(1))))).list();
        long total = jdbc.sql("SELECT COUNT(*) " + filter).param("read", read).param("default", defaultId).query(Long.class).single();
        List<Link> links = variantIds == null || variantIds.isEmpty() ? List.of() : jdbc.sql("""
            SELECT cp.variant_id,cp.customer_id,cp.status FROM customer_product cp
            JOIN product_variant v ON v.id=cp.variant_id JOIN product p ON p.id=v.product_id
            WHERE cp.deleted_at IS NULL AND v.deleted_at IS NULL AND p.deleted_at IS NULL
              AND cp.variant_id IN (:ids) AND (:read=TRUE OR cp.customer_id=:default)
            ORDER BY cp.variant_id,cp.customer_id
            """).param("ids", variantIds).param("read", read).param("default", defaultId)
            .query((r,n) -> new Link(r.getString(1), r.getString(2), r.getString(3))).list();
        return new Page(items, total, links);
    }
    private boolean has(Authentication auth, String authority) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(authority));
    }
}
