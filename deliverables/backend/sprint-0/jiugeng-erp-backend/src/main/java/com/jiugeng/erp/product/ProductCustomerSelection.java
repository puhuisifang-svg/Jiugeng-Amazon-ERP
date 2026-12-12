package com.jiugeng.erp.product;

import com.jiugeng.erp.iam.AuthenticatedActor;
import java.util.List;

/** Additive customer selections, handled synchronously inside the product transaction. */
public record ProductCustomerSelection(String productId, List<Sku> skus, boolean canManageCustomers, AuthenticatedActor actor) {
    public ProductCustomerSelection { skus = List.copyOf(skus); }
    /** Null retains legacy creation defaults; empty explicitly means no new associations. */
    public record Sku(String id, String code, String name, List<String> customerIds) {
        public Sku { if (customerIds != null) customerIds = List.copyOf(customerIds); }
    }
    public static final class RegistrationException extends RuntimeException {
        private final int status;
        private final String code;
        public RegistrationException(int status, String code, String message) {
            super(message); this.status = status; this.code = code;
        }
        public int status() { return status; }
        public String code() { return code; }
    }
}
