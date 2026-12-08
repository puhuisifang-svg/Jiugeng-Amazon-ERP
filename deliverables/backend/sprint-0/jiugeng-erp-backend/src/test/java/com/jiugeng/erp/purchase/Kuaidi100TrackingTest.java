package com.jiugeng.erp.purchase;
import static org.assertj.core.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class Kuaidi100TrackingTest {
    final ObjectMapper json=new ObjectMapper();
    @Test void signedRequestAndCacheAvoidDuplicateQueries() throws Exception {
        var calls=new AtomicInteger();
        var service=new Kuaidi100Tracking(json,"synthetic-customer","synthetic-key",body->{
            calls.incrementAndGet();assertThat(body).contains("customer=synthetic-customer","sign=","param=");
            return json.readTree("{\"status\":\"200\",\"state\":\"3\",\"nu\":\"TEST123\",\"data\":[{\"ftime\":\"2026-12-01 10:00:00\",\"context\":\"签收\"}]}");
        });
        var result=service.query("中通","TEST123",null,null);
        assertThat(result.state()).isEqualTo("已签收");assertThat(result.events()).hasSize(1);
        assertThat(service.query("中通","TEST123",null,null)).isEqualTo(result);assertThat(calls.get()).isOne();
    }
    @Test void validatesUnsafeInputAndPhoneBeforeCallingProvider() {
        var service=new Kuaidi100Tracking(json,"synthetic","synthetic",body->{throw new AssertionError("No network expected");});
        assertThatThrownBy(()->service.query("顺丰","TEST123",null,null)).hasMessageContaining("后4位");
        assertThatThrownBy(()->service.query("中通","TEST123","../unsafe",null)).hasMessageContaining("编码无效");
        assertThatThrownBy(()->service.query("中通","TEST123",null,"secret")).hasMessageContaining("手机号");
        assertThatThrownBy(()->service.query("中通","",null,null)).hasMessageContaining("有效物流单号");
    }
    @Test void carrierAliasesAndDirectQueryUseVerifiedProviderCarrier() throws Exception {
        assertThat(Kuaidi100Tracking.carrierCode("一米滴答")).isEqualTo("yimidida");
        assertThat(Kuaidi100Tracking.carrierCode("壹米滴答")).isEqualTo("yimidida");
        assertThat(Kuaidi100Tracking.carrierCode("安能")).isEqualTo("annengwuliu");
        var service=new Kuaidi100Tracking(json,"synthetic","synthetic",body->{
            String decoded=java.net.URLDecoder.decode(body,java.nio.charset.StandardCharsets.UTF_8);
            assertThat(decoded).contains("\"com\":\"\"");
            return json.readTree("{\"status\":\"200\",\"com\":\"annengwuliu\",\"data\":[{\"context\":\"Synthetic event\"}]}");
        });
        assertThat(service.query("未识别公司","TEST123",null,null).carrier()).isEqualTo("安能物流");
        assertThat(service.query(null,"TEST123",null,null).carrierCode()).isEqualTo("annengwuliu");
        assertThat(service.query("申通","TEST123","auto",null).carrier()).isEqualTo("安能物流");
        assertThat(service.query(null,"TEST123",null,null).message()).contains("可能有误");
    }
    @Test void identificationFallsBackWhenStandaloneEntitlementIsUnavailable() throws Exception {
        var calls=new AtomicInteger();
        var service=new Kuaidi100Tracking(json,"synthetic","synthetic",body->{calls.incrementAndGet();return json.readTree("{\"status\":\"200\",\"com\":\"yimidida\",\"data\":[{\"context\":\"Synthetic event\"}]}");},body->json.readTree("{\"returnCode\":\"601\"}"));
        assertThat(service.identify("TEST123").candidates()).containsExactly(new Kuaidi100Tracking.Carrier("yimidida","壹米滴答"));
        assertThat(service.identify("TEST123").message()).contains("候选");assertThat(calls.get()).isOne();assertThat(service.identify("TEST123").autoFill()).isFalse();
    }
    @Test void oneStandaloneGuessMayFillButRepeatedIdentificationUsesCache() throws Exception {
        var calls=new AtomicInteger();
        var service=new Kuaidi100Tracking(json,"synthetic","synthetic",body->{throw new AssertionError("No trace query");},body->{calls.incrementAndGet();return json.readTree("[{\"comCode\":\"yimidida\",\"name\":\"壹米滴答\"}]");});
        assertThat(service.identify("TEST123").autoFill()).isTrue();assertThat(service.identify("TEST123").message()).contains("猜测");assertThat(calls.get()).isOne();
    }
    @Test void ambiguousGuessesRemainCandidatesAndDoNotQueryAutomatically() throws Exception {
        var service=new Kuaidi100Tracking(json,"synthetic","synthetic",body->{throw new AssertionError("No trace call");},body->json.readTree("[{\"comCode\":\"zhongtong\",\"name\":\"中通\"},{\"comCode\":\"shentong\",\"name\":\"申通\"},{\"comCode\":\"../unsafe\",\"name\":\"bad\"}]"));
        assertThat(service.identify("TEST123").candidates()).hasSize(2);assertThat(service.identify("TEST123").message()).contains("猜测");
    }
    @Test void emptyResultsDifferFromErrorsAndMismatchedNumbers() throws Exception {
        assertThat(Kuaidi100Tracking.parse(json.readTree("{\"returnCode\":\"500\"}"),"中通","TEST123").events()).isEmpty();
        assertThatThrownBy(()->Kuaidi100Tracking.parse(json.readTree("{\"returnCode\":\"403\",\"message\":\"sensitive provider message\"}"),"中通","TEST123")).hasMessageNotContaining("sensitive");
        assertThatThrownBy(()->Kuaidi100Tracking.parse(json.readTree("{\"status\":\"200\",\"nu\":\"OTHER\",\"data\":[]}"),"中通","TEST123")).hasMessageContaining("不一致");
    }
}
