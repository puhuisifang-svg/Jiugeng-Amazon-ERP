package com.jiugeng.erp.customer;

import jakarta.validation.constraints.*;
import com.jiugeng.erp.product.CustomsProfile;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

final class CustomerTypes {
    private CustomerTypes() {}
    enum Status { ACTIVE, DISABLED }
    record InvoiceTitle(@NotBlank @Size(max=200) String invoiceTitle,
        @Size(max=64) String taxNumber, @Size(max=500) String registeredAddress,
        @Size(max=32) String registeredPhone, @Size(max=200) String bankName,
        @Size(max=64) String bankAccount) {}
    record Address(@Size(max=64) String contactPerson, @Size(max=32) String phone,
        @NotBlank @Size(max=500) String address, boolean defaultAddress) {}
    record ExportProfile(@Size(max=300) String name,@Size(max=20) String prefix,
        @Size(max=1000) String address,@Size(max=100) String phone,@Size(max=100) String fax) {}
    record CustomerInput(@NotBlank @Size(max=128) String name,
        @Size(max=100) String account1688, @Size(max=64) String contactPerson,
        @Size(max=32) String phone, @Size(max=100) String wechatId,
        @Size(max=500) String address, @Size(max=500) String remark,
        @NotNull Status status, @PositiveOrZero Long version,
        @Size(max=200) String invoiceTitle, @Size(max=64) String taxNumber,
        @Size(max=500) String registeredAddress, @Size(max=32) String registeredPhone,
        @Size(max=200) String bankName, @Size(max=64) String bankAccount, Boolean defaultCustomer,
        @Size(max=50) List<@NotNull @Valid InvoiceTitle> invoiceTitles, @Size(max=50) List<@NotNull @Valid Address> addresses, @Size(max=36) String wechatImageId, Boolean exportEnabled, @Valid ExportProfile exportProfile) {}
    record CustomerView(String id, String name, String account1688, String contactPerson,
        String phone, String wechatId, String address, String remark, Status status,
        long version, Instant updatedAt, String invoiceTitle, String taxNumber, String registeredAddress,
        String registeredPhone, String bankName, String bankAccount, boolean defaultCustomer, List<InvoiceTitle> invoiceTitles, List<Address> addresses, String wechatImageId, boolean exportEnabled, ExportProfile exportProfile) {}
    record ProductInput(@NotBlank @Size(max=36) String customerId,
        @NotBlank @Size(max=36) String productId, @NotBlank @Size(max=36) String variantId,
        @DecimalMin("0") @Digits(integer=12, fraction=2) BigDecimal supplyPrice,
        @NotBlank @Size(max=16) String priceUnit, @Size(max=128) String customerProductCode,
        @Size(max=2000) String requirements, @NotNull Status status, @PositiveOrZero Long version, @Size(max=64) String skuCode, @Valid CustomsProfile customs) {}
    record ProductView(String id, String customerId, String customerName, Status customerStatus,
        String productId, String variantId, String skuCode, String productName,
        BigDecimal supplyPrice, String priceUnit, String customerProductCode, String requirements,
        Status status, long version, Instant updatedAt, String specification, CustomsProfile customs) {}
    record CustomsHistoryView(String id, String customerName, String productName, String skuCode,
        Status status, Instant updatedAt, CustomsProfile customs) {}
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    record CustomsOption(String chinaCode, String nameZh) {}
    record Page<T>(List<T> items, long totalCount, int page, int size) {}
}
