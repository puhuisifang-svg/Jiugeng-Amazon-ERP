package com.jiugeng.erp.cartonlabel;

import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

final class LabelFileName {
    private LabelFileName() {}
    static String carton(String date, BigDecimal quantity, String unit, String product) {
        return carton(date, quantity, unit, product, "MMdd", "-外箱标.pdf");
    }
    static String legacyCarton(String date, BigDecimal quantity, String unit, String product) {
        return carton(date, quantity, unit, product, "MM-dd", "-外箱标_100x100.pdf");
    }
    private static String carton(String date, BigDecimal quantity, String unit, String product, String pattern, String suffix) {
        String prefix = LocalDate.parse(date).format(DateTimeFormatter.ofPattern(pattern)) + "-"
            + quantity.stripTrailingZeros().toPlainString() + safe(unit == null || unit.equals("SET") ? "套" : unit) + "-";
        String name = safe(product);
        // Keep names valid on Windows/macOS and below common 255-byte filesystem limits.
        while (!name.isEmpty() && ((prefix + name + suffix).length() > 200
                || (prefix + name + suffix).getBytes(StandardCharsets.UTF_8).length > 240))
            name = name.substring(0, name.offsetByCodePoints(name.length(), -1));
        return prefix + name + suffix;
    }
    private static String safe(String value) {
        return value.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-").trim();
    }
}
