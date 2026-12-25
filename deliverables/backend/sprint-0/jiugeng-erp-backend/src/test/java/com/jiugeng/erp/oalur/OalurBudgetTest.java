package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static com.jiugeng.erp.oalur.OalurChannel.*;
import static com.jiugeng.erp.oalur.OalurPool.Mode.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class OalurBudgetTest {
    @Autowired JdbcClient db;
    @Autowired OalurBudget budget;
    @Autowired ObjectMapper json;
    @Autowired OalurStore store;
    @Autowired OalurSnapshots snapshots;
    @Autowired MockMvc mvc;
    final Login login=new Login("",UUID.randomUUID().toString());
    final Access access=new Access(login,null);
    final String asin="B0DEMO0777";
    static final String PATH="/api/v1/oalur/erp-quota";

    @AfterTransaction void restoreTestBalance(){
        db.sql("DELETE FROM oalur_erp_hold").update();
        db.sql("UPDATE oalur_erp_quota SET allowance=10000, requests=0, consumed=0, revision=0 WHERE id=1").update();
    }
    private OalurApi api(OalurApi.Transport transport){
        return new OalurApi(json,transport,Clock.systemUTC(),budget);
    }
    private OalurApi.Reply ok(String data){
        return new OalurApi.Reply(200,"{\"code\":0,\"data\":"+data+"}");
    }
    private String token(String role)throws Exception{
        var id=UUID.randomUUID().toString();
        String loginName="budget-"+id.substring(0,10),password=UUID.randomUUID()+"aA1!";
        db.sql("""
            INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password)
            VALUES(:u,:l,:l,:p,:r,'ENABLED',FALSE)
            """).param("u",id).param("l",loginName).param("r",role)
            .param("p",new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(password)).update();
        db.sql("INSERT INTO iam_user_role(user_id,role_id) VALUES(:u,:r)").param("u",id).param("r",role).update();
        var logged=mvc.perform(post("/api/v1/auth/login").contentType("application/json")
            .content(json.writeValueAsBytes(Map.of("loginName",loginName,"password",password))))
            .andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer "+json.readTree(logged.getContentAsByteArray()).path("token").asText();
    }
    @Test void adminOnlyAndEditingPreservesSpending()throws Exception{
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        var staff=token("SELECTION");
        mvc.perform(get(PATH).header("Authorization",staff)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/oalur/key/initialize?revision=0").header("Authorization",staff)).andExpect(status().isForbidden());
        mvc.perform(put(PATH).header("Authorization",staff).contentType("application/json").content("{}")).andExpect(status().isForbidden());
        var admin=token("ADMIN");
        mvc.perform(get("/api/v1/oalur/status").header("Authorization",admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.settings.hour").isNumber()).andExpect(jsonPath("$.erpQuota.remaining").value(10000))
            .andExpect(jsonPath("$.erpQuota.startedAt").isString());
        for(String invalid:List.of("-1","1.5","null","1000000000","\"123\"","true")){
            mvc.perform(put(PATH).header("Authorization",admin).contentType("application/json")
                .content("{\"total\":"+invalid+",\"revision\":0}")).andExpect(status().isBadRequest());
        }
        String ticket=budget.reserve();
        mvc.perform(put(PATH).header("Authorization",admin).contentType("application/json")
            .content("{\"total\":0,\"revision\":0}")).andExpect(status().isConflict());
        budget.settle(ticket,true);
        budget.settle(ticket,true);
        mvc.perform(put(PATH).header("Authorization",admin).contentType("application/json")
            .content("{\"total\":80,\"revision\":0,\"consumed\":0}")).andExpect(status().isOk())
            .andExpect(jsonPath("$.remaining").value(79)).andExpect(jsonPath("$.revision").value(1));
        mvc.perform(put(PATH).header("Authorization",admin).contentType("application/json")
            .content("{\"total\":10,\"revision\":0}")).andExpect(status().isConflict());
        mvc.perform(get(PATH).header("Authorization",admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.consumed").value(1)).andExpect(jsonPath("$.requests").value(1));
    }

    @Test void gatewayCountsSuccessBeforeParsingAndReleasesErrors(){
        var replies=new ArrayDeque<>(List.of(new OalurApi.Reply(401,""),ok("{\"records\":[]}"),
            new OalurApi.Reply(200,"{\"code\":50404}"),new OalurApi.Reply(403,""),ok("{\"asin\":\"B0OTHER999\"}")));
        var api=api(r->{
            if(r.uri().getPath().endsWith("/summary"))return ok("{\"invokes\":75000,\"rest\":25000}");
            if(r.uri().getPath().endsWith("/token/get"))return ok("{\"access_token\":\""+login.token()+"\",\"expires_in\":3600}");
            if(replies.isEmpty())throw new HttpTimeoutException("timeout");
            return replies.remove();
        });
        assertThat(api.verify(login).remaining()).isEqualTo(25000);
        assertThat(budget.current().requests()).isZero();
        api.search(new Access(login,()->api.issue(new Application("demo","demo"))),
            "/v2/oalur/v2/product/search",json.createObjectNode(),"产品筛选");
        assertThat(budget.current().consumed()).isOne();
        assertThat(budget.current().requests()).isEqualTo(2);
        assertThat(api.lookup(login,asin,Extras.NONE).note()).contains("50404");
        for(var reason:List.of(Failure.PERMISSION,Failure.LAYOUT,Failure.UNAVAILABLE))
            assertThatThrownBy(()->api.lookup(login,asin,Extras.NONE)).hasMessage(reason.name());
        var result=budget.current();
        assertThat(result.requests()).isEqualTo(6);
        assertThat(result.consumed()).isEqualTo(2);
        assertThat(result.remaining()).isEqualTo(9998);
        assertThat(result.reserved()).isZero();
    }

    @Test void cacheAndNegativeCacheDoNotSpendAcrossModules(){
        AtomicInteger sent=new AtomicInteger();
        var api=api(r->sent.incrementAndGet()==1?ok("{\"asin\":\""+asin+"\",\"sale_num\":12}"):new OalurApi.Reply(200,"{\"code\":50404}"));
        var pool=new OalurPool(db,store,new MarketGateway(json,api,snapshots),json);
        var q=MarketQuery.product("MARKET",asin);
        pool.collect(asin,Extras.NONE,SMART,()->access);
        for(var mode:List.of(SMART,LOCAL,MISSING))pool.load(q,mode,"candidate",()->access);
        assertThat(budget.current().requests()).isOne();
        var archive=pool.archive(asin);
        pool.load(archive,SMART,"WATCH",()->access);
        pool.load(archive,SMART,"SYNC",()->access);
        assertThat(sent).hasValue(2);
        assertThat(budget.current().requests()).isEqualTo(2);
        assertThat(budget.current().consumed()).isOne();
        pool.load(q,FORCE,"SYNC",()->access);
        assertThat(budget.current().requests()).isEqualTo(3);
    }

    @Test void expiredHoldIsReleasedAndLateSettlementCannotChargeAgain(){
        db.sql("INSERT INTO oalur_erp_hold(ticket,expires_at) VALUES('expired',0)").update();
        assertThat(budget.current().reserved()).isZero();
        budget.settle("expired",true);
        assertThat(budget.current().consumed()).isZero();
        String next=budget.reserve();
        assertThat(budget.current().remaining()).isEqualTo(9999);
        budget.settle(next,false);
        assertThat(budget.current().remaining()).isEqualTo(10000);
    }

    @Test void onlyOneCallerCanUseLastUnitAndBalanceStillWorks()throws Exception{
        String admin=token("ADMIN");
        mvc.perform(put(PATH).header("Authorization",admin).contentType("application/json")
            .content("{\"total\":1,\"revision\":0}")).andExpect(status().isOk());
        CountDownLatch sent=new CountDownLatch(1),finish=new CountDownLatch(1);
        AtomicInteger count=new AtomicInteger();
        var api=api(r->{
            if(r.uri().getPath().endsWith("/summary"))return ok("{\"invokes\":9,\"rest\":10}");
            count.incrementAndGet();sent.countDown();
            if(!finish.await(5,TimeUnit.SECONDS))throw new HttpTimeoutException("timeout");
            return ok("{\"asin\":\""+asin+"\",\"price\":50}");
        });
        try(var workers=Executors.newVirtualThreadPerTaskExecutor()){
            var first=workers.submit(()->api.lookup(login,asin,Extras.NONE));
            try{
                assertThat(sent.await(4,TimeUnit.SECONDS)).isTrue();
                assertThat(budget.current().reserved()).isOne();
                assertThatThrownBy(()->api.search(access,"/v2/oalur/v2/product/search",json.createObjectNode(),"搜索"))
                    .isInstanceOf(OalurBudget.Exhausted.class);
            }finally{finish.countDown();}
            first.get(5,TimeUnit.SECONDS);
        }
        assertThat(budget.current().remaining()).isZero();
        assertThatThrownBy(()->api.lookup(login,asin,Extras.NONE)).isInstanceOf(OalurBudget.Exhausted.class);
        assertThat(api.verify(login).remaining()).isEqualTo(10);
        assertThat(count).hasValue(1);
        assertThat(budget.current().requests()).isOne();
    }
}
