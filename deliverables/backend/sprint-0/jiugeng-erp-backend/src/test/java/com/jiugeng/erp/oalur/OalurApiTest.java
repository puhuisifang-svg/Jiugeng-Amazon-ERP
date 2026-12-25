package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static com.jiugeng.erp.oalur.OalurChannel.*;
import static org.assertj.core.api.Assertions.*;

class OalurApiTest {
    private final Login login=new Login("example-app",UUID.randomUUID().toString());
    private final String asin="B0DEMO0001";
    private final ObjectMapper json=new ObjectMapper();
    private final List<HttpRequest> requests=new ArrayList<>();
    private final Deque<OalurApi.Reply> replies=new ArrayDeque<>();
    private final OalurApi api=new OalurApi(json,r->{requests.add(r);return replies.removeFirst();},Clock.systemUTC());
    private void reply(String json){replies.add(new OalurApi.Reply(200,json));}
    private void token(){reply("{\"code\":0,\"data\":{\"access_token\":\""+UUID.randomUUID()+"\",\"expires_in\":3600}}");}
    @Test void officialDetailTrendAndKeywordContracts(){
        reply("""
            {"code":0,"data":{"invokes":12,"rest":456}}
            """);
        reply("""
            {"asin":"B0DEMO0001","pasin":"B0PARENT01","sale_num":0,"sale_volume":900,"price":19.9,
             "total_rating_num":134,"total_comment_num":9,"score":4.2,"amz_pub_sales":50,"amz_pub_period":"month",
             "inventory_num":21,"offsale":false,"top_bsr":[{"bsr":129}],"last_bsr":{"bsr":12},"bullet_points":["Demo"]}
            """);
        reply("""
            {"code":0,"data":{"asin":"B0DEMO0001","month_sales":{"2026-08":73}}}
            """);
        reply("""
            {"code":0,"data":{"asin":"B0DEMO0001","sale_num":2}}
            """);
        reply("""
            {"code":0,"data":{"records":[{"asin":"B0DEMO0001","keyword":"example","search_volume":300,"avg_day_search":8,
            "nature_rank_position":"7(p1,7/48)","sp_rank_position":"2(p1,2/6)","cpc_price":1.25},{"asin":"B0DEMO0002","keyword":"wrong item","search_volume":123}]}}
            """);
        assertThat(api.verify(login)).isEqualTo(new Quota(12,456));
        var result=api.lookup(login,asin,new Extras(true,true,true));
        var d=result.data();
        assertThat(result.note()).isEmpty();
        assertThat(d.path("sales30").asInt(-1)).isZero();
        assertThat(d.path("purchases").asText()).isEqualTo("50");
        assertThat(d.path("ratingCount").asInt()).isEqualTo(134);
        assertThat(d.path("reviewCount").asInt()).isEqualTo(9);
        assertThat(d.path("availability").asText()).isEqualTo("AVAILABLE");
        assertThat(d.at("/keywords/0/cpc").asDouble()).isEqualTo(1.25);
        assertThat(d.at("/keywords/0/sponsored").asInt()).isEqualTo(2);
        assertThat(d.path("bsr").asInt()).isEqualTo(129);
        assertThat(d.path("subBsr").asInt()).isEqualTo(12);
        assertThat(d.path("monthly").path("2026-08").asInt()).isEqualTo(73);
        assertThat(d.path("last1").asInt()).isEqualTo(2);
        assertThat(d.path("keywords").size()).isOne();
        assertThat(d.at("/keywords/0/organic").asInt()).isEqualTo(7);
        assertThat(d.at("/keywords/0/searches30").isMissingNode()).isTrue();
        assertThat(requests).hasSize(5);
        assertThat(requests).allMatch(r->r.method().equals("GET"));
        assertThat(requests.get(1).uri().getQuery()).contains("period=last30","platform=AMAZON","marketplace=US");
        assertThat(requests.get(3).uri().getQuery()).contains("period=last1");
        for(var r:requests){
            assertThat(r.uri().getHost()).isEqualTo("gw.oalur.com");
            assertThat(r.uri().toString()).doesNotContain(login.token(),login.appId());
        }
    }
    @Test void noPeriodDetailStillReadsIndependentMonthlyAndUnkeyedTerms(){
        reply("{\"code\":50404}");
        reply("""
            {"code":0,"data":{"asin":"B0DEMO0001","month_sales":{"2026-08":73}}}
            """);
        reply("""
            {"code":0,"data":{"records":[{"keyword":"demo","avg_day_search":0,"nature_rank_position":"7(p1,7/48)"},
             {"keyword":"no metrics"},{"keyword":"mixed","asin":"B0DEMO0002"},{"keyword":"other","region":"CA"},
             {"keyword":"wrong channel","platform":"other"},{"keyword":""}]}}
            """);
        var result=api.lookup(login,asin,new Extras(true,true,false));
        assertThat(result.note()).contains("50404","近 30 天暂无详情");
        assertThat(result.data().has("sales30")).isFalse();
        assertThat(result.data().at("/monthly/2026-08").asInt()).isEqualTo(73);
        var terms=result.data().path("keywords");
        assertThat(terms.size()).isEqualTo(2);
        assertThat(terms.at("/0/avgDaily").asInt(-1)).isZero();
        assertThat(terms.at("/0/organic").asInt()).isEqualTo(7);
        assertThat(terms.at("/1/term").asText()).isEqualTo("no metrics");
        assertThat(terms.at("/1/searchVolume").isMissingNode()).isTrue();
        assertThat(requests).hasSize(3);
    }
    @Test void rejectsConflictingEnvelopesAndFallsBackToSafeGalleryCover(){
        reply("""
            {"asin":"B0DEMO0001","inventory_num":0,"offsale":false,"img":"https://example.invalid/a.jpg","imgs":["http://127.0.0.1/x","https://m.media-amazon.com/images/I/demo.jpg"]}
            """);
        reply("""
            {"data":{"asin":"B0DEMO0002","records":[{"keyword":"wrong","avg_day_search":1}]}}
            """);
        var result=api.lookup(login,asin,new Extras(false,true,false));
        assertThat(result.data().has("keywords")).isFalse();
        assertThat(result.note()).contains("关键词");
        assertThat(result.data().path("availability").asText()).isEqualTo("UNAVAILABLE");
        assertThat(result.data().path("imageUrl").asText()).isEqualTo("https://m.media-amazon.com/images/I/demo.jpg");
    }
    @Test void keepsTheCoreResultOnOptionalPermissionFailure(){
        reply("{\"code\":0,\"data\":{\"asin\":\"B0DEMO0001\",\"sale_num\":17}}");
        replies.add(new OalurApi.Reply(403,""));
        var result=api.lookup(login,asin,new Extras(false,true,false));
        assertThat(result.data().path("sales30").asInt()).isEqualTo(17);
        assertThat(result.note()).contains("关键词","HTTP 403","权限");
        assertThat(requests.stream().filter(r->r.method().equals("POST"))).isEmpty();
    }
    @Test void refusesWrongAsinAndNeverRelaysProviderOrCredentialText(){
        reply("{\"asin\":\"B0OTHER000\",\"sale_num\":93}");
        assertThatThrownBy(()->api.lookup(login,asin,Extras.NONE)).hasMessage("LAYOUT");
        reply("{\"code\":1999,\"message\":\"额度不足 "+login.token()+"\"}");
        assertThatThrownBy(()->api.lookup(login,asin,Extras.NONE)).hasMessage("QUOTA");
        replies.add(new OalurApi.Reply(429,""));
        assertThatThrownBy(()->api.lookup(login,asin,Extras.NONE)).hasMessage("RATE");
        assertThatThrownBy(()->api.lookup(login,"wrong",Extras.NONE)).hasMessage("LAYOUT");
        assertThat(login.toString()).doesNotContain(login.token());
    }
    @Test void importedTokensRejectMissingOrExpiredAndNeverReissueOn401(){
        var expired=new Login("",login.token(),Instant.now().getEpochSecond()-1);
        assertThatThrownBy(()->api.verify(expired)).hasMessage("AUTH");
        assertThatThrownBy(()->api.verify(new Login("",null))).hasMessage("SESSION");
        assertThat(requests).isEmpty();
        for(int i=0;i<2;i++)replies.add(new OalurApi.Reply(401,"{\"code\":401,\"message\":\"token expired\"}"));
        assertThatThrownBy(()->api.verify(login)).hasMessage("AUTH");
        assertThatThrownBy(()->api.lookup(login,asin,Extras.NONE)).hasMessage("AUTH");
        reply("{\"asin\":\"B0DEMO0001\",\"sale_num\":3}");
        replies.add(new OalurApi.Reply(401,""));
        assertThatThrownBy(()->api.lookup(login,asin,new Extras(true,true,false))).hasMessage("AUTH");
        assertThat(requests).hasSize(4).allMatch(r->r.method().equals("GET")&&!r.uri().getPath().contains("token/get"));
    }
    @Test void reportsSanitizedDiagnosticsAndDistinguishesNoData(){
        for(String code:List.of("50404","50405")){
            reply("{\"code\":"+code+",\"message\":\""+login.token()+"\"}");
            var missing=api.lookup(login,asin,Extras.NONE);
            assertThat(missing.note()).contains("商品详情","HTTP 200",code).doesNotContain(login.token());
            assertThat(missing.data().has("sales30")).isFalse();
        }
        for(var sample:List.of(new OalurApi.Reply(200,"{\"code\":50535,\"message\":\""+login.token()+"\"}"),
            new OalurApi.Reply(200,"{\"code\":12345,\"message\":\"未开通服务 "+login.token()+"\"}"),
            new OalurApi.Reply(403,"{\"code\":1008,\"message\":\"IP白名单 "+login.token()+"\"}"),
            new OalurApi.Reply(502,"<html>"+login.token()+"</html>"),
            new OalurApi.Reply(200,"{\"code\":\""+login.token()+"\",\"message\":\"bad\"}"))){
            replies.add(sample);
            Halt h=catchThrowableOfType(Halt.class,()->api.lookup(login,asin,Extras.NONE));
            assertThat(h.detail).contains("商品详情","HTTP "+sample.status()).doesNotContain(login.token(),"html");
            if(sample.body().contains("50535"))assertThat(h.detail).contains("50535","参数错误");
            if(sample.body().contains("12345"))assertThat(h.detail).contains("12345","未开通");
            if(sample.status()==403)assertThat(h.detail).contains("1008","白名单");
            if(sample.status()==502)assertThat(h.detail).contains("网关");
        }
        reply("{\"code\":73015,\"message\":\"该接口不在当前套餐范围内\"}");
        Halt business=catchThrowableOfType(Halt.class,()->api.lookup(login,asin,Extras.NONE));
        assertThat(business.detail).contains("73015","该接口不在当前套餐范围内");
        var timeout=new OalurApi(json,r->{throw new java.net.http.HttpTimeoutException(login.token());},Clock.systemUTC());
        Halt h=catchThrowableOfType(Halt.class,()->timeout.verify(login));
        assertThat(h.detail).contains("查询额度","超时").doesNotContain(login.token(),"业务码");
    }
    @Test void manualIssuanceIsSeparateFromRead(){
        token();
        var issued=api.issue(new Application("demo-app",UUID.randomUUID().toString()));
        replies.add(new OalurApi.Reply(401,""));
        assertThatThrownBy(()->api.verify(issued)).hasMessage("AUTH");
        assertThat(requests).extracting(r->r.uri().getPath()).containsExactly("/v2/token/get","/v2/flow/access/summary");
    }
    @Test void onlyReplaysRejectedOptionalGetAndDoesNotRetryPermissionOrMessageOnlyFailures(){
        var access=new Access(login,()->api.issue(new Application(login.appId(),UUID.randomUUID().toString())));
        reply("{\"asin\":\"B0DEMO0001\",\"sale_num\":3}");
        replies.add(new OalurApi.Reply(401,""));token();reply("{\"records\":[]}");
        assertThat(api.lookup(access,asin,new Extras(false,true,false)).data().path("sales30").asInt()).isEqualTo(3);
        assertThat(requests).extracting(r->r.uri().getPath()).containsExactly("/v2/oalur/v2/product/detail","/v2/oalur/v1/asin-keywords","/v2/token/get","/v2/oalur/v1/asin-keywords");
        var fresh=new Access(login,()->{throw new AssertionError("unexpected token request");});
        replies.add(new OalurApi.Reply(403,""));reply("{\"code\":12345,\"message\":\"token\"}");
        assertThatThrownBy(()->api.verify(fresh)).hasMessage("PERMISSION");
        assertThatThrownBy(()->api.verify(fresh)).hasMessage("AUTH");
    }
    @Test void locallyExpiredTokenRenewsBeforeFirstRead(){
        var access=new Access(new Login(login.appId(),login.token(),1),()->api.issue(new Application(login.appId(),UUID.randomUUID().toString())));
        token();reply("{\"rest\":2,\"invokes\":3}");
        assertThat(api.verify(access)).isEqualTo(new Quota(3,2));
        assertThat(requests).extracting(r->r.method()).containsExactly("POST","GET");
    }
}
