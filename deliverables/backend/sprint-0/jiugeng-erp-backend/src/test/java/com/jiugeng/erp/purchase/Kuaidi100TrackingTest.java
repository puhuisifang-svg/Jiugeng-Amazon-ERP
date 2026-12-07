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
    @Test void validatesCarrierAndPhoneBeforeCallingProvider() {
        var service=new Kuaidi100Tracking(json,"synthetic","synthetic",body->{throw new AssertionError("No network expected");});
        assertThatThrownBy(()->service.query("顺丰","TEST123",null,null)).hasMessageContaining("后4位");
        assertThatThrownBy(()->service.query("专线物流","TEST123",null,null)).hasMessageContaining("请选择快递公司");
        assertThatThrownBy(()->service.query(null,"TEST123",null,null)).hasMessageContaining("请选择快递公司");
        assertThatThrownBy(()->service.query("中通","",null,null)).hasMessageContaining("有效物流单号");
    }
    @Test void emptyResultsDifferFromErrorsAndMismatchedNumbers() throws Exception {
        assertThat(Kuaidi100Tracking.parse(json.readTree("{\"returnCode\":\"500\"}"),"中通","TEST123").events()).isEmpty();
        assertThatThrownBy(()->Kuaidi100Tracking.parse(json.readTree("{\"returnCode\":\"403\",\"message\":\"sensitive provider message\"}"),"中通","TEST123")).hasMessageNotContaining("sensitive");
        assertThatThrownBy(()->Kuaidi100Tracking.parse(json.readTree("{\"status\":\"200\",\"nu\":\"OTHER\",\"data\":[]}"),"中通","TEST123")).hasMessageContaining("不一致");
    }
}
