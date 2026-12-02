package com.jiugeng.erp.product;

import java.util.Optional;

/** Public, read-only product boundary for other application modules. */
public interface ProductLookup {
    /** Presentation only; never changes a document's stored name or identity. */
    default NamePresentation namePresentation(String productId, String variantId, String snapshotName) { return null; }
    record NamePresentation(boolean highlighted, java.util.List<NameSpan> styles) {}
    record NameSpan(int start, int end, String color, boolean bold) {}
    default String skuSpecification(String productId,String variantId) { return ""; }
    Optional<ProductReference> findById(String productId);
    default Optional<SkuReference> findSku(String productId, String variantId) { return Optional.empty(); }
    /** For an existing document only; deleted identities remain available, disabled status is still enforced. */
    default Optional<SkuReference> findExistingSku(String productId,String variantId) { return findSku(productId,variantId); }
    default java.util.List<String> skuCodes(String productId) { return java.util.List.of(); }

    /** Lightweight presentation batch, including deleted identities for historical documents. */
    default java.util.List<SamplePresentation> samplePresentations(java.util.List<String> variantIds) { return java.util.List.of(); }
    record SamplePresentation(String productId,String variantId,String productName,String skuName,String status,String imageId,String imageUrl) {}

    /** Lightweight customer catalogue display, without supplier/material relations or internal codes. */
    default java.util.List<CustomerPresentation> customerPresentations(java.util.List<String> variantIds) { return java.util.List.of(); }
    record CustomerPresentation(String productId, String variantId, String parentName, String parentImageId,
        String skuName, String specification, String status, String imageId, String imageUrl, NamePresentation namePresentation) {}

    record ProductReference(String id, String productCode, String name, boolean active) {}
    record SkuReference(String id, String skuCode, String name, boolean active) {}
}
