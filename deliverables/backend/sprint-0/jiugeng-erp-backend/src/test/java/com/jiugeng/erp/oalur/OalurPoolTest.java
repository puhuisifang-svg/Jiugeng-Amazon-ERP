package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static com.jiugeng.erp.oalur.MarketQuery.*;
import static com.jiugeng.erp.oalur.OalurPool.Mode.*;
import static com.jiugeng.erp.oalur.OalurChannel.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class OalurPoolTest {
    @Autowired OalurStore store;
    @Autowired JdbcClient db;
    @Autowired ObjectMapper json;
    @Autowired OalurSnapshots snapshots;
    @Autowired MockMvc mvc;
    final String asin="B0DEMO0099";
    final AtomicInteger calls=new AtomicInteger();
    String reply,uri;
    OalurPool pool;
    final Access auth=new Access(new Login("",UUID.randomUUID().toString()),null);
    @BeforeEach void init(){
        var api=new OalurApi(json,r->{uri=r.uri().toString();calls.incrementAndGet();return new OalurApi.Reply(200,reply);},Clock.systemUTC());
        pool=new OalurPool(db,store,new MarketGateway(json,api,snapshots),json);
    }
    @Test void migratedStartupRunsBothBackfills(){
        assertThat(db.sql("""
            SELECT item_type FROM oalur_workspace
            WHERE owner_id='SYSTEM' AND item_type IN ('SEED','WORD_SEED')
            """).query(String.class).list()).containsExactlyInAnyOrder("SEED","WORD_SEED");
    }
    @Test void watchUsesOnlyVerifiedUsBuyBoxMatchesAndReusesTheSellerPage() {
        var sync=org.mockito.Mockito.mock(OalurSync.class);
        org.mockito.Mockito.when(sync.marketAccess()).thenReturn(auth);
        var gateway=new OalurStorefront(pool,store,sync,json);
        reply="""
            {"code":0,"data":{"records":[
                {"asin":"B0DEMO0099","marketplace":"US","title":"First","price":0,"score":4.8,"buy_box_seller_id":"SELLERTEST"},
                {"asin":"B0DEMO0099","title":"Duplicate","buy_box_seller_id":"SELLERTEST"},
                {"asin":"B0DEMO0098","title":"Other seller","buy_box_seller_id":"DIFFERENT"},
                {"asin":"B0DEMO0097","title":"Unverified"},
                {"asin":"B0DEMO0096","marketplace":"DE","title":"Different region","buy_box_seller_id":"SELLERTEST"}]}}
            """;
        var first=gateway.seller("SELLERTEST");
        assertThat(uri).contains("/v2/oalur/v2/product/search");
        assertThat(first.products()).hasSize(1);
        assertThat(first.products().getFirst().path("asin").asText()).isEqualTo(asin);
        assertThat(gateway.seller("SELLERTEST").at()).isEqualTo(first.at());
        var page=gateway.sellerPage("SELLERTEST",1);
        assertThat(page.received()).isEqualTo(5);
        assertThat(page.unverified()).isEqualTo(2);
        assertThat(page.discarded()).isOne();
        assertThat(page.total()).isZero();
        assertThat(calls).hasValue(1);
        var data=gateway.local(List.of(asin)).get(asin);
        assertThat(data.path("price").isNumber()).isTrue();
        assertThat(data.path("price").asInt()).isZero();
        assertThat(data.path("rating").asDouble()).isEqualTo(4.8);
        assertThat(store.products(List.of(asin)).get(asin).has("buyBoxSellerId")).isFalse();
        var q=parse(json.createObjectNode().put("kind","SEARCH").put("seller_id","SELLERTEST").put("sort","generateDate"),json);
        assertThat(q.params().at("/seller_id/0").asText()).isEqualTo("SELLERTEST");
        assertThat(store.find(q).data().path("rows")).hasSize(4);
        store.absent(q,Instant.now(),"无结果");
        assertThat(gateway.seller("SELLERTEST").products()).isEmpty();
        assertThat(calls).hasValue(1);
    }
    @Test void sellerPageUsesBeijingDayForHitsAndMissesWithoutChangingOtherMarketQueries(){
        var sync=org.mockito.Mockito.mock(OalurSync.class);
        org.mockito.Mockito.when(sync.marketAccess()).thenReturn(auth);
        var gateway=new OalurStorefront(pool,store,sync,json);
        reply="""
            {"code":0,"data":{"records":[{"asin":"B0DEMO0099","title":"First","price":12,"buy_box_seller_id":"SELLERTEST"}]}}
            """;
        var q=parse(json.createObjectNode().put("kind","SEARCH").put("seller_id","SELLERTEST").put("sort","generateDate"),json);
        var zone=ZoneId.of("Asia/Shanghai");
        long yesterday=LocalDate.now(zone).atStartOfDay(zone).toEpochSecond()-1;
        var fetched=gateway.sellerPage("SELLERTEST",1);
        assertThat(fetched.at().getNano()).isZero();
        assertThat(gateway.sellerPage("SELLERTEST",1).at()).isEqualTo(fetched.at());
        assertThat(calls).hasValue(1);
        db.sql("UPDATE oalur_pool SET received=:at WHERE cache_id=:id").param("id",q.id()).param("at",yesterday).update();
        gateway.sellerPage("SELLERTEST",1);
        assertThat(calls).hasValue(2);
        store.absent(q,Instant.now(),"暂无");
        assertThat(gateway.sellerPage("SELLERTEST",1).products()).isEmpty();
        assertThat(calls).hasValue(2);
        db.sql("UPDATE oalur_pool SET received=:at,empty_at=:at WHERE cache_id=:id").param("id",q.id()).param("at",yesterday).update();
        gateway.sellerPage("SELLERTEST",1);
        assertThat(calls).hasValue(3);
        gateway.sellerPage("SELLERTEST",2);
        assertThat(calls).hasValue(4);
    }
    @Test void watchCanCompleteAnIncompleteSearchProfileOncePerDetailWindow(){
        var sync=org.mockito.Mockito.mock(OalurSync.class);
        org.mockito.Mockito.when(sync.marketAccess()).thenReturn(auth);
        var gateway=new OalurStorefront(pool,store,sync,json);
        reply="""
            {"code":0,"data":{"records":[{"asin":"B0DEMO0099","title":"First","buy_box_seller_id":"SELLERTEST"}]}}
            """;
        gateway.seller("SELLERTEST");
        assertThat(gateway.local(List.of(asin)).get(asin).has("imageUrl")).isFalse();
        reply="""
            {"code":0,"data":{"asin":"B0DEMO0099","img":"https://m.media-amazon.com/images/I/second.jpg"}}
            """;
        gateway.detail(asin,true);
        gateway.detail(asin,true);
        assertThat(gateway.local(List.of(asin)).get(asin).path("imageUrl").asText()).endsWith("second.jpg");
        assertThat(calls).hasValue(2);
    }
    @Test void watchDetailMissKeepsTheFreshSellerPriceAndUsesOnlyHistoricalStaticFields(){
        var sync=org.mockito.Mockito.mock(OalurSync.class);
        org.mockito.Mockito.when(sync.marketAccess()).thenReturn(auth);
        var gateway=new OalurStorefront(pool,store,sync,json);
        var q=parse(json.createObjectNode().put("kind","SEARCH").put("seller_id","SELLERTEST").put("sort","generateDate"),json);
        var page=json.createObjectNode();
        page.putArray("rows").addObject().put("asin",asin).put("site","US").put("price",15).put("buyBoxSellerId","SELLERTEST");
        store.store(q,page,Instant.now());
        assertThat(gateway.cachedSeller("SELLERTEST").products()).hasSize(1);
        assertThat(gateway.attempts(List.of(asin))).isEmpty();
        reply="{\"code\":50404,\"message\":\"no data\"}";
        gateway.detail(asin,false);
        assertThat(gateway.attempts(List.of(asin)).get(asin)).contains("MARKET","PROFILE");
        reply="{\"code\":0,\"data\":{\"asin\":\""+asin+"\",\"title\":\"past\",\"price\":99,\"score\":3.5}}";
        gateway.archive(asin);
        var data=gateway.local(List.of(asin)).get(asin);
        assertThat(data.path("price").asInt()).isEqualTo(15);
        assertThat(data.path("title").asText()).isEqualTo("past");
        assertThat(data.has("rating")).isFalse();
        assertThat(gateway.attempts(List.of(asin)).get(asin)).contains("ARCHIVE");
        assertThat(calls).hasValue(2);
    }
    @Test void watchDoesNotPromoteStaleSellerPagesOrOldPrices() {
        var sync=org.mockito.Mockito.mock(OalurSync.class);
        org.mockito.Mockito.when(sync.marketAccess()).thenReturn(auth);
        var gateway=new OalurStorefront(pool,store,sync,json);
        var q=parse(json.createObjectNode().put("kind","SEARCH").put("seller_id","SELLERTEST").put("sort","generateDate"),json);
        var page=json.createObjectNode();
        page.putArray("rows").addObject().put("asin",asin).put("site","US").put("price",15).put("title","Title")
            .put("imageUrl","https://m.media-amazon.com/images/I/test.jpg").put("buyBoxSellerId","SELLERTEST");
        store.store(q,page,Instant.now().minus(Duration.ofHours(30)));
        reply="{\"code\":500,\"message\":\"failed\"}";
        assertThat(gateway.seller("SELLERTEST").products()).isEmpty();
        var row=gateway.local(List.of(asin)).get(asin);
        assertThat(row.has("price")).isFalse();assertThat(row.path("title").asText()).isEqualTo("Title");
        assertThat(gateway.imageAsins("https://m.media-amazon.com/images/I/test.jpg")).contains(asin);
        assertThat(gateway.imageAsins("https://other.invalid/images/I/test.jpg")).isEmpty();
    }
    @Test void storesByGroupAndRespectsClockAndRealZero(){
        var q=product("MARKET",asin);
        assertThat(store.policy()).containsEntry("PROFILE",72).containsEntry("REVERSE",72);
        var now=Instant.now();
        store.store(q,json.createObjectNode().put("price",10).put("title","known").put("sales30",9).put("rating",4.0),now.minusSeconds(90000));
        store.store(product("REVERSE",asin),json.createObjectNode().set("keywords",json.createArrayNode().add(json.createObjectNode().put("term","dog bed"))),now);
        assertThat(pool.estimate(pool.requests(asin,new Extras(false,true,false)),SMART)).isEqualTo(1);
        assertThat(pool.estimate(List.of(product("PROFILE",asin)),SMART)).isZero();
        assertThat(pool.load(q,MISSING,"search",()->auth).requests()).isZero();
        reply="{\"code\":0,\"data\":{\"asin\":\""+asin+"\",\"sale_num\":0,\"price\":12}}";
        assertThat(pool.load(q,SMART,"search",()->auth).state()).isEqualTo("UPDATED");
        var saved=snapshots.latest(asin).orElseThrow();
        assertThat(saved.path("title").asText()).isEqualTo("known");
        assertThat(saved.path("sales30").asInt(-1)).isZero();
        assertThat(saved.path("stale").toString()).contains("rating").doesNotContain("title");
        assertThat(saved.path("keywords").size()).isOne();
        assertThat(pool.load(q,SMART,"candidate",()->auth).requests()).isZero();
        assertThat(calls).hasValue(1);
        reply="{\"code\":50404}";
        assertThat(pool.load(q,FORCE,"candidate",()->auth).state()).isEqualTo("EMPTY");
        assertThat(pool.load(q,SMART,"new",()->auth).requests()).isZero();
        assertThat(snapshots.latest(asin).orElseThrow().path("price").asInt()).isEqualTo(12);
        assertThat(calls).hasValue(2);
    }
    @Test void searchAndSyncReuseWithoutTouchingApify()throws Exception{
        var before=db.sql("SELECT COUNT(*) FROM collection_schedule").query(Long.class).single();
        var search=parse(json.readTree("{\"kind\":\"SEARCH\",\"term\":\" dog bed  \"}"),json);
        reply="{\"code\":0,\"data\":{\"records\":[{\"asin\":\""+asin+"\",\"sale_num\":9,\"title\":\"dog bed\"}]}}";
        pool.load(search,SMART,"search",()->auth);
        var second=parse(json.readTree("{\"term\":\"dog bed\",\"kind\":\"SEARCH\",\"page\":1}"),json);
        assertThat(pool.load(second,SMART,"new",()->auth).state()).isEqualTo("HIT");
        assertThat(pool.collect(asin,Extras.NONE,SMART,()->auth).data().path("sales30").asInt()).isEqualTo(9);
        assertThat(calls).hasValue(1);
        assertThat(db.sql("SELECT COUNT(*) FROM collection_schedule").query(Long.class).single()).isEqualTo(before);
        assertThatThrownBy(()->parse(json.readTree("{\"kind\":\"SEARCH\",\"page\":-3}"),json)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void pagingAndCachedFactsAreNotNewMeasurements()throws Exception{
        reply="{\"code\":0,\"data\":{\"records\":[{\"keyword\":\"dog bed\",\"searches\":50}]}}";
        for(int page=1;page<3;page++){
            var q=parse(json.readTree("{\"kind\":\"MONTH\",\"term\":\"bed\",\"page\":"+page+"}"),json);
            pool.load(q,SMART,"keywords",()->auth);
            assertThat(uri).contains("page_no="+page);
        }
        var q=product("MARKET",asin);
        store.store(q,json.createObjectNode().put("sales30",20).put("fbaFee",2),Instant.now().minusSeconds(9*86400));
        reply="{\"code\":0,\"data\":{\"asin\":\""+asin+"\",\"price\":12}}";
        var update=pool.collect(asin,Extras.NONE,SMART,()->auth);
        assertThat(update.observed().has("sales30")).isFalse();
        assertThat(update.data().has("sales30")).isFalse();
        assertThat(store.products(List.of(asin)).get(asin).path("stale").toString()).contains("sales30");
        assertThat(pool.collect(asin,Extras.NONE,SMART,()->auth).observed()).isNull();
        assertThat(calls).hasValue(3);
    }
    @Test void amazonMediaPathIsNormalizedBeforeImageAuthorization()throws Exception{
        var q=parse(json.readTree("{\"kind\":\"SEARCH\",\"term\":\"image\"}"),json);
        reply="""
            {"code":0,"data":{"records":[
                {"asin":"B0DEMO0011","img":"https://m.media-amazon.com/images/W/BW_MEDIAX_AVIF_123-T4/images/I/demo._AC_SL1500_.jpg"},
                {"asin":"B0DEMO0012","imgs":["https://m.media-amazon.com/images/W/BW-X/images/I/demo.jpg"]},
                {"asin":"B0DEMO0013","title":"invalid","img":"https://m.media-amazon.com/images/W/../images/I/x.jpg"},
                {"asin":"B0DEMO0014","title":"invalid","img":"https://other.invalid/images/W/BW-X/images/I/x.jpg"}]}}
            """;
        var rows=pool.load(q,SMART,"search",()->auth).data().path("rows");
        assertThat(rows.get(0).path("imageUrl").asText()).isEqualTo("https://m.media-amazon.com/images/I/demo._AC_SL1500_.jpg");
        assertThat(rows.get(1).path("imageUrl").asText()).isEqualTo("https://m.media-amazon.com/images/I/demo.jpg");
        assertThat(rows.get(2).has("imageUrl")||rows.get(3).has("imageUrl")).isFalse();
    }
    @Test void unpagedTrafficKeepsLongListsAndGroupsWithoutTitle()throws Exception{
        var response=json.createObjectNode().put("code",0);
        var rows=response.putArray("data");
        for(int i=0;i<332;i++)rows.addObject().put("keyword","term "+i).put("count",i).put("per",0.1);
        reply=response.toString();
        var freq=product("FREQUENCY",asin);
        assertThat(pool.load(freq,SMART,"keywords",()->auth).data().path("rows").size()).isEqualTo(332);
        assertThat(pool.load(freq,SMART,"candidate",()->auth).requests()).isZero();
        reply="""
            {"code":0,"data":[{"title":"中文","per":0.04},{"title":"","amazon_title":"traffic","count":9},
             {"title":null,"relation_type":"related","per":15},{"count":1},{"other":"unknown"}]}
            """;
        var groups=pool.load(product("DISTRIBUTION",asin),SMART,"keywords",()->auth).data().path("rows");
        assertThat(groups.size()).isEqualTo(4);
        assertThat(groups.get(1).path("term").asText()).isEqualTo("traffic");
        assertThat(groups.get(2).path("term").asText()).isEqualTo("related");
        assertThat(calls).hasValue(2);
    }
    @Test void searchFeesCanBeCompletedOnceAndSharedWithDevelopment()throws Exception{
        var search=parse(json.readTree("{\"kind\":\"SEARCH\",\"term\":\"fba\"}"),json);
        reply="{\"code\":0,\"data\":{\"records\":[{\"asin\":\""+asin+"\",\"fba_fee\":2,\"price\":10}]}}";
        pool.load(search,SMART,"search",()->auth);
        var fees=product("FEES",asin);
        assertThat(pool.estimate(List.of(fees),SMART)).isOne();
        reply="{\"code\":0,\"data\":{\"asin\":\""+asin+"\",\"commission\":0,\"sale_num\":17}}";
        var data=pool.load(fees,SMART,"candidate",()->auth).data();
        assertThat(data.path("commission").asInt(-1)).isZero();
        assertThat(data.path("fbaFee").asInt()).isEqualTo(2);
        assertThat(pool.load(fees,SMART,"development",()->auth).requests()).isZero();
        assertThat(pool.load(product("SIZE",asin),SMART,"development",()->auth).state()).isEqualTo("EMPTY");
        assertThat(pool.collect(asin,Extras.NONE,SMART,()->auth).data().path("sales30").asInt()).isEqualTo(17);
        assertThat(calls).hasValue(2);
    }
    @Test void expiringOldFeesDoNotRepeatAJustCompletedDetailLookup(){
        // Fees were still valid at the last successful detail request, which returned only sales.
        var market=product("MARKET",asin);
        var fees=product("FEES",asin);
        db.sql("UPDATE oalur_policy SET hours=48 WHERE kind='MARKET'").update();
        var now=Instant.now();
        store.store(fees,json.createObjectNode().put("commission",2).put("fbaFee",3),now.minus(Duration.ofDays(7)).minusSeconds(60));
        store.store(market,json.createObjectNode().put("sales30",9),now.minusSeconds(3700));
        assertThat(store.products(List.of(asin)).get(asin).path("stale").toString()).contains("commission","fbaFee");
        reply="{\"code\":0,\"data\":{\"asin\":\""+asin+"\",\"sale_num\":10,\"fba_fee\":4,\"commission\":5}}";
        assertThat(pool.estimate(List.of(market,fees),SMART)).isZero();
        assertThat(pool.estimate(List.of(fees),FORCE)).isOne();
        assertThat(pool.load(market,SMART,"SYNC",()->auth).state()).isEqualTo("HIT");
        assertThat(pool.load(fees,SMART,"candidate",()->auth).state()).isEqualTo("STALE");
        assertThat(calls).hasValue(0);
        db.sql("UPDATE oalur_policy SET hours=1 WHERE kind='EMPTY'").update();
        assertThat(pool.estimate(List.of(market),SMART)).isOne();
        assertThat(pool.load(fees,SMART,"candidate",()->auth).state()).isEqualTo("UPDATED");
        assertThat(pool.load(market,SMART,"SYNC",()->auth).requests()).isZero();
        assertThat(calls).hasValue(1);
    }
    @Test void missingCommissionAndMissingDetailDoNotLoop(){
        reply="{\"code\":0,\"data\":{\"asin\":\""+asin+"\",\"fba_fee\":2,\"price\":10}}";
        pool.load(product("MARKET",asin),SMART,"search",()->auth);
        for(var k:DETAIL)assertThat(pool.load(product(k,asin),SMART,"candidate",()->auth).requests()).isZero();
        reply="{\"code\":50404}";
        for(var k:DETAIL)assertThat(pool.load(product(k,"B0DEMO0000"),SMART,"candidate",()->auth).state()).isEqualTo("EMPTY");
        assertThat(calls).hasValue(2);
    }
    @Test void fallbackOnlyFillsStaticFieldsAndNeverRepeatsAValidArchive(){
        var q=product("MARKET",asin);
        store.absent(q,Instant.now(),"无资料");
        reply="{\"code\":0,\"data\":{\"asin\":\""+asin+"\",\"title\":\"archive\",\"price\":70,\"sale_num\":123}}";
        assertThat(pool.collect(asin,Extras.NONE,SMART,()->auth,"known","https://example.invalid/item.jpg",true).data().has("title")).isFalse();
        assertThat(calls).hasValue(0);
        var first=pool.collect(asin,Extras.NONE,SMART,()->auth,asin,"",true);
        assertThat(first.data().get("title").asText()).isEqualTo("archive");
        assertThat(first.data().has("sales30")).isFalse();
        assertThat(store.products(List.of(asin)).get(asin).has("price")).isFalse();
        pool.collect(asin,Extras.NONE,SMART,()->auth,asin,"",true);
        assertThat(calls).hasValue(1);
    }
    private MarketQuery exact(String words){
        return parse(json.createObjectNode().put("kind","EXACT_MONTH").put("period","2026-10").put("term",words),json);
    }
    private String sequence(int n){
        return java.util.stream.IntStream.range(0,n).mapToObj(i->"batch term "+i).collect(java.util.stream.Collectors.joining("\n"));
    }
    private final List<List<String>> batches=new CopyOnWriteArrayList<>();
    private void recordBatches(int fail){
        var gateway=org.mockito.Mockito.mock(MarketGateway.class);
        org.mockito.Mockito.when(gateway.fetch(org.mockito.Mockito.any(),org.mockito.Mockito.any(),org.mockito.Mockito.any())).thenAnswer(inv->{
            MarketQuery q=inv.getArgument(1);
            var value=json.createObjectNode();var rows=value.putArray("rows");
            var sent=new ArrayList<String>();
            for(var v:q.params().path("keywords")){
                sent.add(v.asText());
                rows.addObject().put("term",v.asText()).put("searches",0).put("period",q.params().path("period").asText());
            }
            batches.add(sent);
            if(batches.size()==fail)throw new Halt(Failure.UNAVAILABLE);
            return value;
        });
        pool=new OalurPool(db,store,gateway,json);
    }
    @Test void exactChunksOnlyMissingWordsAndResumesAfterInterruption(){
        recordBatches(2);
        var q=exact(sequence(203));
        assertThat(q.subject().length()).isLessThanOrEqualTo(180);
        assertThat(pool.estimate(List.of(q),SMART)).isEqualTo(3);
        assertThat(pool.load(q,LOCAL,"keywords",()->{throw new AssertionError();}).note()).contains("预计 3 次");
        var interrupted=pool.load(q,SMART,"keywords",()->auth);
        assertThat(interrupted.state()).isEqualTo("STALE");
        assertThat(interrupted.data().path("rows").size()).isEqualTo(100);
        assertThat(store.find(q)).isNull();
        assertThat(pool.estimate(List.of(q),SMART)).isEqualTo(2);
        var resumed=pool.load(q,SMART,"keywords",()->auth);
        assertThat(resumed.requests()).isEqualTo(2);
        assertThat(resumed.data().path("rows").size()).isEqualTo(203);
        assertThat(batches.stream().map(List::size)).containsExactly(100,100,100,3);
        assertThat(batches.get(0)).doesNotContainAnyElementsOf(batches.get(2));
        assertThat(pool.load(exact(" BATCH  term 50，batch term 0\tbatch term 0\n"),SMART,"opportunity",()->{throw new AssertionError();}).data().path("rows").size()).isEqualTo(2);
        assertThat(exact(sequence(500)).params().path("keywords").size()).isEqualTo(500);
        assertThatThrownBy(()->exact(sequence(501))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(()->exact("a".repeat(141))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void seedKeepsLegacyObservationTimesAndLocalLookupIsReadOnly(){
        var old=Instant.now().minusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        var group=exact("desk,lamp");
        var page=json.createObjectNode();
        page.putArray("rows").addObject().put("term","desk").put("searches",7).put("period","2026-10");
        store.store(group,page,old);
        db.sql("DELETE FROM oalur_word WHERE period_key='2026-10'").update();
        db.sql("DELETE FROM oalur_workspace WHERE owner_id='SYSTEM' AND item_type='WORD_SEED'").update();
        store.seedWords();store.seedWords();
        var one=exact("desk");
        var local=pool.load(one,LOCAL,"opportunity",()->{throw new AssertionError();});
        assertThat(local.state()).isEqualTo("HIT");
        assertThat(local.observedAt()).isEqualTo(old.toString());
        assertThat(store.find(one)).isNull();
        assertThat(pool.load(exact("lamp"),SMART,"keywords",()->{throw new AssertionError();}).state()).isEqualTo("EMPTY");
        assertThat(pool.load(one,SMART,"opportunity",()->{throw new AssertionError();}).requests()).isZero();
        assertThat(store.find(one).at()).isEqualTo(old.getEpochSecond());
    }
    @Test void mixedSourcesDoNotRenewOlderTermsOrMixPeriods()throws Exception{
        var old=Instant.now().minusSeconds(3590).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        db.sql("UPDATE oalur_policy SET hours=1 WHERE kind='MONTH'").update();
        var page=parse(json.createObjectNode().put("kind","MONTH").put("period","2026-10").put("term","shoe"),json);
        var pageData=json.createObjectNode();
        pageData.putArray("rows").addObject().put("term","red shoe").put("searches",2.0).put("period","2026-10").put("reported","2026-10");
        store.store(page,pageData,old);
        recordBatches(0);
        var q=exact("RED  shoe,blue shoe");
        var r=pool.load(q,SMART,"opportunity",()->auth);
        assertThat(batches).containsExactly(List.of("blue shoe"));
        assertThat(r.expiresAt()).isEqualTo(old.plusSeconds(3600).toString());
        assertThat(pool.load(q,SMART,"keywords",()->{throw new AssertionError();}).data()).isEqualTo(r.data());
        var source=new OpportunitySource(db,store,snapshots,json);
        var proof=json.createObjectNode();
        proof.putObject("资料").set("term",r.data().at("/rows/0"));
        proof.putArray("同批对照").add(r.data().at("/rows/1"));
        assertThat(source.current(q.id().substring(0,36),proof.toString(),"",null)).isTrue();
        db.sql("UPDATE oalur_word SET observed=observed-7200 WHERE kind='MONTH'").update();
        assertThat(source.current(q.id().substring(0,36),proof.toString(),"",null)).isFalse();
        pool.load(q,SMART,"keywords",()->auth);
        assertThat(batches.getLast()).containsExactly("red shoe");
        var week=parse(json.createObjectNode().put("kind","EXACT_WEEK").put("period","2026-10-10").put("term","red shoe"),json);
        var prior=parse(json.createObjectNode().put("kind","EXACT_MONTH").put("period","2026-09").put("term","red shoe"),json);
        assertThat(pool.estimate(List.of(week,prior),SMART)).isEqualTo(2);
    }
    @Test void partialAndEmptyExactResponsesUseIndependentCooldowns(){
        reply="""
            {"code":0,"data":[{"keyword":"bed","searches":"0","time":"2026-10"}]}
            """;
        var set=exact("bed,mat");
        assertThat(pool.load(set,SMART,"keywords",()->auth).data().at("/rows/0/searches").asInt(-1)).isZero();
        assertThat(pool.load(exact("mat"),SMART,"opportunity",()->{throw new AssertionError();}).state()).isEqualTo("EMPTY");
        db.sql("UPDATE oalur_word SET observed=observed-300000 WHERE payload IS NULL").update();
        reply="{\"code\":50404}";
        assertThat(pool.load(set,SMART,"keywords",()->auth).data().path("rows").size()).isEqualTo(1);
        assertThat(pool.load(set,SMART,"keywords",()->auth).requests()).isZero();
        reply="{\"code\":0,\"data\":[{\"keyword\":\"mat\",\"searches\":\"12\",\"time\":\"2025-10\"}]}";
        assertThatThrownBy(()->pool.load(exact("other"),SMART,"keywords",()->auth)).isInstanceOf(Halt.class);
        assertThat(pool.estimate(List.of(exact("other")),SMART)).isEqualTo(1);
        reply="{\"code\":0,\"data\":[{\"keyword\":\"mat\",\"searches\":\"12\"}]}";
        pool.load(exact("mat"),FORCE,"keywords",()->auth);
        assertThat(pool.load(set,SMART,"keywords",()->auth).data().path("rows").size()).isEqualTo(2);
    }
    @Test void combinedProductFiltersSharePagesButNotIndependentSearches(){
        var body=json.createObjectNode().put("kind","SEARCH").put("term","bbb, aaa\nbbb").put("brands","zz，aa")
            .put("category_ids","2,1").put("pasins","b0demo0123,B0DEMO0100").put("shop_name","x,y").put("seller_id","DEMO2,DEMO1");
        var q=parse(body,json);
        for(String key:List.of("keywords","brands","category_ids","pasins","shop_name","seller_id"))assertThat(q.params().path(key).size()).isEqualTo(2);
        assertThat(q.params().at("/pasins/0").asText()).isEqualTo("B0DEMO0100");
        assertThat(parse(body.put("term","aaa，bbb"),json).id()).isEqualTo(q.id());
        assertThat(parse(body.put("page",2),json).id()).isNotEqualTo(q.id());
        assertThat(parse(body.put("page",1).put("term","aaa"),json).id()).isNotEqualTo(q.id());
        assertThatThrownBy(()->parse(body.put("term",sequence(21)),json)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void concurrentOverlappingExactSetsOnlyFetchIntersectionOnce()throws Exception{
        recordBatches(0);
        String prefix=UUID.randomUUID().toString();
        var first=exact(prefix+" a,"+prefix+" b");var second=exact(prefix+" b,"+prefix+" c");
        var start=new CountDownLatch(1);var resume=new CountDownLatch(1);
        try(var threads=Executors.newVirtualThreadPerTaskExecutor()){
            var one=threads.submit(()->pool.load(first,SMART,"keywords",()->{
                start.countDown();try{resume.await(3,TimeUnit.SECONDS);}catch(InterruptedException e){throw new IllegalStateException(e);}return auth;
            }));
            assertThat(start.await(3,TimeUnit.SECONDS)).isTrue();
            var two=threads.submit(()->pool.load(second,SMART,"opportunity",()->auth));
            resume.countDown();
            assertThat(one.get().data().path("rows").size()).isEqualTo(2);
            assertThat(two.get().data().path("rows").size()).isEqualTo(2);
            assertThat(batches).containsExactly(List.of(prefix+" a",prefix+" b"),List.of(prefix+" c"));
        }finally{
            db.sql("DELETE FROM oalur_pool WHERE cache_id IN (:ids)").param("ids",List.of(first.id(),second.id())).update();
            db.sql("DELETE FROM oalur_word WHERE term LIKE :p").param("p",prefix+"%").update();
        }
    }
    @Test void exactWordsAndReviewsAreWhitelisted()throws Exception{
        var q=parse(json.readTree("{\"kind\":\"EXACT_MONTH\",\"term\":\"dog bed\",\"period\":\"2026-10\"}"),json);
        reply="{\"code\":0,\"data\":[{\"keyword\":\"dog bed\",\"searches\":\"123\",\"cpc_price\":0.5,\"other\":\"private\"}]}";
        var data=pool.load(q,SMART,"keywords",()->auth).data();
        assertThat(data.toString()).contains("cpcPrice","123").doesNotContain("private");
        var review=parse(json.readTree("{\"kind\":\"REVIEWS\",\"asin\":\""+asin+"\"}"),json);
        reply="{\"code\":0,\"data\":{\"records\":[{\"review_id\":\"x\",\"star\":2,\"content\":\"test\",\"author\":\"private\"}]}}";
        for(int i=0;i<2;i++)assertThat(pool.load(review,FORCE,"candidate",()->auth).data().toString()).doesNotContain("private");
        assertThat(db.sql("SELECT COUNT(*) FROM oalur_review WHERE asin=:a").param("a",asin).query(Long.class).single()).isEqualTo(1);
        reply="{\"code\":403}";
        assertThatThrownBy(()->pool.load(review,FORCE,"candidate",()->auth)).isInstanceOf(Halt.class);
    }
    @Test void keywordOnlyItemsCanBeReopenedAcrossPagesWithoutAuthenticationToOalur()throws Exception{
        var q=product("REVERSE",asin);
        store.store(q,(com.fasterxml.jackson.databind.node.ObjectNode)json.readTree("{\"keywords\":[{\"term\":\"bed\"}]}"),Instant.now());
        String uid=UUID.randomUUID().toString(),login="market-"+uid.substring(0,10),secret=UUID.randomUUID()+"aA1!";
        db.sql("""
            INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password)
            VALUES(:u,:l,:l,:p,'ADMIN','ENABLED',FALSE)
            """).param("u",uid).param("l",login).param("p",new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(secret)).update();
        db.sql("INSERT INTO iam_user_role(user_id,role_id) VALUES(:u,'ADMIN')").param("u",uid).update();
        var logged=mvc.perform(post("/api/v1/auth/login").contentType("application/json")
            .content(json.writeValueAsBytes(Map.of("loginName",login,"password",secret))))
            .andExpect(status().isOk()).andReturn().getResponse();
        String header="Bearer "+json.readTree(logged.getContentAsByteArray()).path("token").asText();
        mvc.perform(get("/api/v1/oalur/market/library").param("q",asin).header("Authorization",header))
            .andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].keywords[0].term").value("bed"));
        mvc.perform(get("/api/v1/oalur/market/recent").header("Authorization",header))
            .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.asin == '"+asin+"')]").isNotEmpty());
        for(String endpoint:List.of("local","query"))mvc.perform(post("/api/v1/oalur/market/"+endpoint)
            .header("Authorization",header).contentType("application/json")
            .content(json.writeValueAsBytes(Map.of("asin",asin,"kind","REVERSE","module","keywords"))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("HIT"))
            .andExpect(jsonPath("$.requests").value(0)).andExpect(jsonPath("$.observed").doesNotExist());
        mvc.perform(get("/api/v1/oalur/pool").header("Authorization",header))
            .andExpect(status().isOk()).andExpect(jsonPath("$.policy.REVERSE").value(72));
        mvc.perform(put("/api/v1/oalur/pool").header("Authorization",header).contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/oalur/sync?mode=FORCE").header("Authorization",header)).andExpect(status().isBadRequest());
    }
    @Test void aChangedReferenceInvalidatesOnlyLiveAnalysis()throws Exception{
        var source=new OpportunitySource(db,store,snapshots,json);
        var q=product("MARKET",asin);
        store.store(q,json.createObjectNode().put("sales30",12),Instant.now().minusSeconds(1));
        var frozen=store.products(List.of(asin)).get(asin);
        var evidence=json.createObjectNode();
        evidence.putObject("product").put("asin",asin).put("site","US").put("sales30",12);
        assertThat(source.current(null,evidence.toString(),asin,null)).isTrue();
        assertThat(source.current(null,evidence.toString(),"B0DEMO0098",null)).isFalse();
        store.store(q,json.createObjectNode().put("sales30",15),Instant.now());
        assertThat(source.current(null,evidence.toString(),asin,null)).isFalse();
        evidence.put("商品来源","转入快照");
        assertThat(source.current(null,evidence.toString(),asin,frozen)).isTrue();
        assertThat(source.current(null,evidence.toString(),asin,null)).isFalse();
    }
    @Test void guardsNewEndpoints()throws Exception{
        mvc.perform(get("/api/v1/oalur/pool")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/oalur/market/query").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
    }
    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void sharedInflight()throws Exception{
        var start=new CountDownLatch(1);var finish=new CountDownLatch(1);
        var q=product("REVERSE","B0DEMO9099");
        reply="{\"code\":0,\"data\":{\"records\":[{\"keyword\":\"sleep\"}]}}";
        try(var threads=Executors.newVirtualThreadPerTaskExecutor()){
            var first=threads.submit(()->pool.load(q,FORCE,"search",()->{
                start.countDown();try{finish.await(4,TimeUnit.SECONDS);}catch(InterruptedException e){throw new IllegalStateException(e);}return auth;
            }));
            assertThat(start.await(4,TimeUnit.SECONDS)).isTrue();
            var second=threads.submit(()->pool.load(q,SMART,"candidate",()->auth));
            finish.countDown();
            assertThat(first.get().data()).isEqualTo(second.get().data());
            assertThat(calls).hasValue(1);
        }finally{db.sql("DELETE FROM oalur_pool WHERE cache_id=:id").param("id",q.id()).update();}
    }
}
