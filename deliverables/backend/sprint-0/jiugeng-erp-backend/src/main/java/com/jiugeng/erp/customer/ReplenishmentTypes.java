package com.jiugeng.erp.customer;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.List;

final class ReplenishmentTypes {
    private ReplenishmentTypes() {}
    record ItemInput(@NotBlank @Size(max=36) String customerProductId,
        @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using=StrictLong.class) @NotNull @Min(0) @Max(999999999) Long monthlySales,
        @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using=StrictLong.class) @NotNull @Min(0) @Max(999999999) Long fbaStock,
        @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using=StrictLong.class) @NotNull @Min(0) @Max(999999999) Long awdStock,
        @Size(max=1000) String remark,
        @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using=StrictLong.class) @Min(0) @Max(119999999880L) Long quantity,
        @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using=StrictLong.class) @Min(0) @Max(999999999) Long cartons) {}
    record Input(@NotBlank @Size(max=100) String name, @NotBlank @Size(max=36) String customerId,
        @Size(max=100) String market, @NotNull LocalDate planDate,
        @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using=StrictInteger.class) @Min(1) @Max(120) int months, @Size(max=1000) String remark,
        @NotEmpty @Size(max=200) List<@NotNull @Valid ItemInput> items, @PositiveOrZero Long version) {}
    record Product(String id,String customerId,String productId,String variantId,String parentName,
        String name,String sku,String unit,String imageId,String imageUrl,boolean available,String labelCode) {}
    record Item(Product product,long monthlySales,long fbaStock,long awdStock,long quantity,String remark,Long suggestedQuantity,Long cartons) {}
    record Details(String name,String customerId,String market,LocalDate planDate,int months,String remark,List<Item> items) {}
    record View(String id,String number,String customerName,Details details,long version,Instant updatedAt) {}
    record Summary(String id,String number,String customerName,String name,String market,LocalDate planDate,int months,
        String remark,Product firstProduct,int itemCount,long neededItems,java.util.Map<String,Long> totals,long version,Instant updatedAt) {}
    record Related(String id,String name,LocalDate planDate,int matchingItems) {}
    record Version(@NotNull @PositiveOrZero Long version) {}
    static class StrictLong extends com.fasterxml.jackson.databind.JsonDeserializer<Long> {
        @Override public Long deserialize(com.fasterxml.jackson.core.JsonParser p,com.fasterxml.jackson.databind.DeserializationContext c)throws java.io.IOException {
            if(!p.hasToken(com.fasterxml.jackson.core.JsonToken.VALUE_NUMBER_INT))throw com.fasterxml.jackson.databind.JsonMappingException.from(p,"数量必须为整数");
            return p.getLongValue();
        }
    }
    static class StrictInteger extends com.fasterxml.jackson.databind.JsonDeserializer<Integer> {
        @Override public Integer deserialize(com.fasterxml.jackson.core.JsonParser p,com.fasterxml.jackson.databind.DeserializationContext c)throws java.io.IOException {
            if(!p.hasToken(com.fasterxml.jackson.core.JsonToken.VALUE_NUMBER_INT))throw com.fasterxml.jackson.databind.JsonMappingException.from(p,"月数必须为整数");
            return p.getIntValue();
        }
    }
    static long quantity(long sales,int months,long fba,long awd) {
        if(sales<0||sales>999999999L||months<1||months>120||fba<0||fba>999999999L||awd<0||awd>999999999L)
            throw new CustomerException(400,"PLAN_INVALID","数量或备货月数超出范围");
        return Math.max(0, sales*months-fba-awd);
    }
}
