package com.jiugeng.erp.collection;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Actual provider constructors and environment binding; no external calls. */
class ProviderEnvironmentTest {
    @Test void bindsProviderEnvironmentWithoutSpringOverrides() throws Exception {
        Class<?> logistics = Class.forName("com.jiugeng.erp.purchase.Kuaidi100Tracking");
        Map<String, Object> env = Map.of(
            "ERP_LOGISTICS_KUAIDI100_CUSTOMER", "synthetic-customer",
            "ERP_LOGISTICS_KUAIDI100_KEY", "synthetic-key",
            "ERP_COLLECTION_APIFY_TOKEN", "synthetic-token",
            "ERP_COLLECTION_APIFY_ENABLED", "true",
            "ERP_COLLECTION_AMAZON_ENABLED", "true",
            "ERP_COLLECTION_APIFY_DAILY_LIMIT_USD", "3",
            "ERP_COLLECTION_APIFY_PRODUCT_LIMIT_USD", "0.02",
            "ERP_COLLECTION_APIFY_STORE_LIMIT_USD", "0.4",
            "ERP_COLLECTION_APIFY_STORE_PAGES", "2");
        runner(logistics, env).run(context -> {
            assertThat(context).hasNotFailed();
            ApifyAdapter adapter = context.getBean(ApifyAdapter.class);
            assertThat(adapter.approved()).isTrue();
            assertThat(context.getBean(AmazonPublicAdapter.class).approved()).isTrue();
            assertThat(ReflectionTestUtils.getField(adapter, "token")).isEqualTo("synthetic-token");
            assertThat(ReflectionTestUtils.getField(adapter, "dailyLimit")).isEqualTo(new BigDecimal("3"));
            assertThat(ReflectionTestUtils.getField(adapter, "productLimit")).isEqualTo(new BigDecimal("0.02"));
            assertThat(ReflectionTestUtils.getField(adapter, "storeLimit")).isEqualTo(new BigDecimal("0.4"));
            assertThat(ReflectionTestUtils.getField(adapter, "storePages")).isEqualTo(2);
            Object tracking = context.getBean(logistics);
            assertThat(ReflectionTestUtils.getField(tracking, "customer")).isEqualTo("synthetic-customer");
            assertThat(ReflectionTestUtils.getField(tracking, "key")).isEqualTo("synthetic-key");
        });
        runner(logistics, Map.of("ERP_COLLECTION_APIFY_TOKEN", "synthetic-token",
                "ERP_COLLECTION_APIFY_ENABLED", "false")).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ApifyAdapter.class).approved()).isFalse();
        });
    }

    private ApplicationContextRunner runner(Class<?> logistics, Map<String, Object> env) {
        return new ApplicationContextRunner()
            .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                new SystemEnvironmentPropertySource("provider-test", env)))
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withBean(ApifyRuns.class, () -> mock(ApifyRuns.class))
            .withUserConfiguration(ApifyAdapter.class, AmazonPublicAdapter.class, logistics);
    }
}
