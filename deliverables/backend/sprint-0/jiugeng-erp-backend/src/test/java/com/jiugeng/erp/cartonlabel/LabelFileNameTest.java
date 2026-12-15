package com.jiugeng.erp.cartonlabel;

import static org.assertj.core.api.Assertions.assertThat;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class LabelFileNameTest {
    @Test void usesShipmentDateQuantityUnitAndLabelProductName() {
        assertThat(LabelFileName.carton("2026-12-09",new BigDecimal("50.000"),"件","合成产品-红色"))
            .isEqualTo("1209-50件-合成产品-红色-外箱标.pdf");
        assertThat(LabelFileName.carton("2026-01-02",new BigDecimal("2.5"),"SET","合成产品"))
            .isEqualTo("0102-2.5套-合成产品-外箱标.pdf");
    }
    @Test void keepsTheOriginalNamingRuleForLegacySnapshots() {
        assertThat(LabelFileName.legacyCarton("2026-12-09",new BigDecimal("50.000"),"SET","合成产品"))
            .isEqualTo("12-09-50套-合成产品-外箱标_100x100.pdf");
    }
    @Test void sanitizesUnsafeNamesAndTruncatesWithoutBreakingUnicode() {
        String name=LabelFileName.carton("2026-12-09",BigDecimal.ONE,"套","合成/产品\\样品:\n😀".repeat(40));
        assertThat(name).doesNotContain("/","\\",":","\n","�").endsWith("-外箱标.pdf");
        assertThat(name.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(240);
        assertThat(LabelFileName.carton("2026-12-09",BigDecimal.ONE,"套","a".repeat(300)).length()).isLessThanOrEqualTo(200);
    }
}
