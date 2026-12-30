package com.jiugeng.erp.collection;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.jiugeng.erp.oalur.OalurStorefront;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest @ActiveProfiles("test")
class CollectionServiceTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean OalurStorefront market;
    @Autowired ApifyRuns apifyRuns;@Autowired CollectionService service;@Autowired JdbcTemplate jdbc;@Autowired SyntheticAdapter adapter;@Autowired ObjectMapper json;
    String store; boolean inventoryComplete=true;
    @TestConfiguration static class Config {@Bean SyntheticAdapter syntheticAdapter(){return new SyntheticAdapter();}}
    static class SyntheticAdapter implements CollectionAdapter {
        String source="synthetic-contract-test";Observation result;Runnable during=()->{};RuntimeException failure;boolean authorized=true;
        public String provider(){return source;}public Set<String> kinds(){return Set.of("PRODUCT","STORE","WATCH_NOVELTY");}public boolean approved(){return authorized;}
        public Observation collect(Target target){during.run();if(failure!=null)throw failure;return result;}
    }
    @BeforeEach void setup(){
        jdbc.update("DELETE FROM collection_notice");jdbc.update("DELETE FROM collection_job");jdbc.update("DELETE FROM collection_schedule");
        inventoryComplete=true;adapter.source="oalur-us";adapter.authorized=true;adapter.failure=null;adapter.during=()->{};
        store=UUID.randomUUID().toString();jdbc.update("INSERT INTO watch_store(id,store_key,store_key_normalized,store_name,source_url,created_by) VALUES(?,?,?,'Synthetic store','https://example.com/store','test')",store,store,store);
    }
    @Test void scopedChangesIncludeActiveAndLateCompletionEvenAfterScheduleStops() {
        jdbc.update("INSERT INTO collection_schedule(id,kind,target_id,provider,next_at) VALUES('schedule','STORE',?,'synthetic',CURRENT_TIMESTAMP)",store);
        jdbc.update("INSERT INTO collection_job(id,schedule_id,schedule_version,target_version,status,available_at) VALUES('job','schedule',0,0,'RUNNING',CURRENT_TIMESTAMP)");
        assertThat(service.targetChanges("PRODUCT",Set.of(store),Set.of())).isEmpty();
        assertThat(service.targetChanges("STORE",Set.of("other"),Set.of())).isEmpty();
        assertThat(service.targetChanges("STORE",Set.of(store),Set.of("job:RUNNING"))).singleElement().satisfies(row->assertThat(row.targetId()).isEqualTo(store));
        jdbc.update("UPDATE collection_job SET status='SUCCEEDED' WHERE id='job'");
        assertThat(service.targetChanges("STORE",Set.of(store),Set.of("job:RUNNING"))).singleElement().satisfies(row->assertThat(row.status()).isEqualTo("SUCCEEDED"));
        assertThat(service.targetChanges("STORE",Set.of(store),Set.of("job:SUCCEEDED"))).isEmpty();
    }

    @Test void pendingPollDoesNotSpendAnAttemptOrCreateAnotherJob() throws Exception {
        adapter.source="oalur-us";service.enqueue("STORE",store);
        adapter.failure=new CollectionAdapter.CollectionPending();
        service.tick();var job=service.jobs().get(0);
        assertThat(job.status()).isEqualTo("RETRY");assertThat(job.attempts()).isZero();
        service.enqueue("STORE",store);assertThat(service.jobs()).hasSize(1);
        assertThat(service.schedules().get(0).provider()).isEqualTo("oalur-us");
    }
    @Test void productJobsAreClaimedBeforeStoreBacklogAndReusePendingRun() {
        String product=UUID.randomUUID().toString(),asin="T"+UUID.randomUUID().toString().replace("-", "").substring(0,9).toUpperCase();
        jdbc.update("INSERT INTO monitor_target(id,marketplace,asin,tags_json,remark) VALUES(?,'US',?,'[]','')",product,asin);
        service.configure("STORE",store,adapter.source,true,null);
        service.configure("PRODUCT",product,adapter.source,true,null);
        var seen=new ArrayList<String>();
        adapter.failure=new CollectionAdapter.CollectionPending();
        adapter.during=()->seen.add(jdbc.queryForObject("SELECT s.kind FROM collection_job j JOIN collection_schedule s ON s.id=j.schedule_id WHERE j.status='RUNNING'",String.class));
        service.tick();assertThat(seen).containsExactly("PRODUCT");
        var job=service.jobs().stream().filter(j->j.status().equals("RETRY")).findFirst().orElseThrow();
        assertThat(job.attempts()).isZero();
        jdbc.update("UPDATE collection_job SET available_at=TIMESTAMP '2000-01-01 00:00:00' WHERE id=?",job.id());
        service.tick();assertThat(seen).containsExactly("PRODUCT","PRODUCT");assertThat(service.jobs()).hasSize(2);
    }
    @Test void enabledSchedulesPreferApifyAtDueTimeAndProductsHavePriority() {
        String product=UUID.randomUUID().toString(),asin="T"+UUID.randomUUID().toString().replace("-", "").substring(0,9).toUpperCase();
        jdbc.update("INSERT INTO monitor_target(id,marketplace,asin,tags_json,remark) VALUES(?,'US',?,'[]','')",product,asin);
        when(market.ready()).thenReturn(true);adapter.source="amazon-public-us";service.enqueue("PRODUCT",product);service.enqueue("STORE",store);
        adapter.source="apify-amazon-us";adapter.failure=new CollectionAdapter.CollectionPending();service.tick();
        assertThat(service.schedules().stream().filter(s->s.kind().equals("PRODUCT")).findFirst().orElseThrow().provider()).isEqualTo("apify-amazon-us");
        assertThat(service.schedules().stream().filter(s->s.kind().equals("STORE")).findFirst().orElseThrow().provider()).isEqualTo("oalur-us");
        assertThat(service.jobs()).hasSize(2);assertThat(service.jobs().get(0).attempts()).isZero();
        service.enqueue("PRODUCT",product);service.tick();assertThat(service.jobs()).hasSize(2);
    }
    @Test void pausedSchedulesStayPausedAndUnapprovedApifyCannotBeSelected() {
        adapter.source="oalur-us";service.configure("STORE",store,adapter.source,false,null);
        jdbc.update("UPDATE collection_schedule SET provider='apify-amazon-us'");service.tick();
        assertThat(service.schedules().get(0).enabled()).isFalse();assertThat(service.jobs()).isEmpty();
        assertThatThrownBy(()->service.configure("STORE",store,"apify-amazon-us",true,null)).isInstanceOf(ResponseStatusException.class);
    }
    @Test void onlyOalurIsAcceptedAndHistoryIsImmutable(){
        for(String old:List.of("amazon-public-us","apify-amazon-us"))
            assertThatThrownBy(()->service.configure("STORE",store,old,true,null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.configure("WATCH_NOVELTY",store,"amazon-public-us",true,null)).isInstanceOf(ResponseStatusException.class);
        jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id) VALUES(?,'apify-amazon-us','B0AUTO0001','Original',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'test')",store);
        adapter.authorized=false;when(market.ready()).thenReturn(true);
        // OalurPool returns the seller window's epoch second, including on cache hits.
        // A nanosecond mock can become a different instant after a SQL TIMESTAMP round trip.
        var time=Instant.ofEpochSecond(Instant.now().getEpochSecond());
        var day=time.atZone(java.time.ZoneId.of("America/Los_Angeles")).toLocalDate();
        var rows=List.<com.fasterxml.jackson.databind.JsonNode>of(
            json.createObjectNode().put("asin","B0AUTO0001").put("title","Update"),
            json.createObjectNode().put("asin","B0AUTO0002").put("listedAt",day.toString()).put("sales30",21).put("parent","B0PARENT01"),
            json.createObjectNode().put("asin","B0AUTO0003").put("listedAt",day.minusDays(30).toString()));
        when(market.sellerPage(anyString(),eq(1))).thenReturn(new OalurStorefront.SellerPage(time,rows,3,3,0,0,""));
        service.enqueue("STORE",store);service.tick();
        assertThat(service.jobs().getFirst().status()).isEqualTo("SUCCEEDED");
        assertThat(count("watch_presence")).isEqualTo(3);
        assertThat(count("watch_new_product_event")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT title FROM watch_presence WHERE store_id=? AND asin='B0AUTO0001'",String.class,store)).isEqualTo("Original");
        assertThat(jdbc.queryForObject("SELECT discovery FROM watch_presence WHERE store_id=? AND asin='B0AUTO0003'",String.class,store)).isEqualTo("BACKFILL");
        service.enqueue("STORE",store);service.tick();
        verify(market,times(2)).sellerPage(anyString(),eq(1));
        assertThat(service.jobs()).extracting(CollectionService.Job::status).containsExactly("SUCCEEDED","SUCCEEDED");
        assertThat(count("watch_run")).isOne();
        assertThat(count("watch_new_product_event")).isOne();
        verify(market,never()).detail(anyString(),anyBoolean());
        verify(market,never()).archive(anyString());
    }
    @Test void emptyWindowIsNotSuccessAndWaitingForCredentialsNeverFallsBack(){
        adapter.source="amazon-public-us";
        service.enqueue("STORE",store);service.tick();
        assertThat(service.jobs()).isEmpty();
        assertThat(service.schedules().getFirst().sourceStatus()).isEqualTo("WAITING_SOURCE");
        when(market.ready()).thenReturn(true);
        when(market.sellerPage(anyString(),eq(1))).thenReturn(new OalurStorefront.SellerPage(null,List.of(),0,0,0,0,"本次无数据"));
        service.tick();
        assertThat(service.jobs().getFirst().status()).isEqualTo("FAILED");
        assertThat(count("watch_auto_baseline")).isZero();
    }
    @Test void boundedSellerPagesRetainVerifiedRowsAndReportIncompleteCoverage(){
        adapter.authorized=false;when(market.ready()).thenReturn(true);
        jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id) VALUES(?,'legacy','B0AUTO0001','Archive',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'test')",store);
        when(market.sellerPage(anyString(),anyInt())).thenAnswer(call->{
            int page=call.getArgument(1);
            return new OalurStorefront.SellerPage(Instant.now(),List.of(json.createObjectNode().put("asin","B0PAGE000"+page)),1,10,0,0,"");
        });
        service.enqueue("STORE",store);service.tick();
        assertThat(service.jobs().getFirst().status()).isEqualTo("PARTIAL");
        verify(market,times(3)).sellerPage(anyString(),anyInt());
        assertThat(count("watch_presence")).isEqualTo(4);
    }
    private void enableExistingShop(){
        adapter.authorized=false;
        when(market.ready()).thenReturn(true);
        jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id) VALUES(?,'legacy','B0AUTO0001','Archive',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'test')",store);
    }
    private OalurStorefront.SellerPage sellerRows(int start,int size,int total){
        var rows=java.util.stream.IntStream.range(start,start+size)
            .<com.fasterxml.jackson.databind.JsonNode>mapToObj(i->json.createObjectNode().put("asin","B0P"+(1000000+i))).toList();
        return new OalurStorefront.SellerPage(Instant.now(),rows,size,total,0,0,"");
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints={100,132,200,216,300})
    void finalSellerPageStopsAtActualTotalWithoutFalseWarningOrPaidExtraPage(int total){
        enableExistingShop();
        when(market.sellerPage(anyString(),anyInt())).thenAnswer(call->{
            int offset=((int)call.getArgument(1)-1)*100;
            return sellerRows(offset,Math.min(100,total-offset),total);
        });
        service.enqueue("STORE",store);service.tick();
        assertThat(service.jobs().getFirst().status()).isEqualTo("SUCCEEDED");
        verify(market,times((total+99)/100)).sellerPage(anyString(),anyInt());
        assertThat(count("watch_presence")).isEqualTo(total+1);
        assertThat(count("watch_new_product_event")).isEqualTo(total);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void pagesWithFewOrNoVerifiedRowsDoNotHideSubsequentDiscoveries(boolean repeatedMatch)throws Exception{
        enableExistingShop();
        var now=Instant.now();
        var one=List.<com.fasterxml.jackson.databind.JsonNode>of(json.createObjectNode().put("asin","B0AUTO0001"));
        when(market.sellerPage(anyString(),eq(1))).thenReturn(
            new OalurStorefront.SellerPage(now,repeatedMatch?one:List.of(),100,201,repeatedMatch?98:99,1,""));
        when(market.sellerPage(anyString(),eq(2))).thenReturn(
            new OalurStorefront.SellerPage(now,one,100,201,98,0,""));
        when(market.sellerPage(anyString(),eq(3))).thenReturn(sellerRows(1,1,201));
        service.enqueue("STORE",store);service.tick();
        assertThat(service.jobs().getFirst().status()).isEqualTo("PARTIAL");
        assertThat(count("watch_new_product_event")).isOne();
        var result=json.readTree(jdbc.queryForObject("SELECT coverage_json FROM watch_run WHERE store_id=?",String.class,store));
        assertThat(result.path("received").asInt()).isEqualTo(201);
        assertThat(result.path("unverified").asInt()).isEqualTo(repeatedMatch?196:197);
        assertThat(result.path("duplicates").asInt()).isEqualTo(repeatedMatch?2:1);
        assertThat(result.path("discarded").asInt()).isOne();
        assertThat(result.path("known").asInt()).isOne();
        assertThat(result.path("unknownDate").asInt()).isOne();
    }
    @Test void fiveKnownAtTheEndOfACompletePageStillSaveTheNextQuery(){
        enableExistingShop();
        var first=sellerRows(0,100,180);
        for(var product:first.products().subList(95,100))
            jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id) VALUES(?,'legacy',?,'Archive',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'test')",store,product.path("asin").asText());
        when(market.sellerPage(anyString(),eq(1))).thenReturn(first);
        service.enqueue("STORE",store);service.tick();
        assertThat(service.jobs().getFirst().status()).isEqualTo("SUCCEEDED");
        verify(market,times(1)).sellerPage(anyString(),anyInt());
        assertThat(count("watch_new_product_event")).isEqualTo(95);
    }
    @Test void repeatedPageIsIncompleteEvenWhenItFillsTheRemainingCount(){
        enableExistingShop();
        when(market.sellerPage(anyString(),anyInt())).thenReturn(sellerRows(0,100,200));
        service.enqueue("STORE",store);service.tick();
        assertThat(service.jobs().getFirst().status()).isEqualTo("PARTIAL");
        assertThat(service.jobs().getFirst().reason()).contains("多页内容重复").doesNotContain("未核实店铺归属");
        verify(market,times(2)).sellerPage(anyString(),anyInt());
        assertThat(count("watch_new_product_event")).isEqualTo(100);
    }
    @Test void apifyRunReservationSurvivesRetryAndLimitsDailyExposure() {
        jdbc.update("DELETE FROM collection_external_run");
        String job=UUID.randomUUID().toString();var limit=new java.math.BigDecimal("0.50");
        assertThat(apifyRuns.reserve(job,"synthetic-actor",limit,limit).fresh()).isTrue();
        assertThat(apifyRuns.reserve(job,"synthetic-actor",limit,limit).fresh()).isFalse();
        apifyRuns.started(job,"SyntheticRun");assertThat(apifyRuns.reserve(job,"synthetic-actor",limit,limit).id()).isEqualTo("SyntheticRun");
        assertThatThrownBy(()->apifyRuns.reserve(UUID.randomUUID().toString(),"synthetic-actor",limit,limit)).hasMessageContaining("保护上限");
        jdbc.update("DELETE FROM collection_external_run");
    }
    private void observe(String date,boolean complete,String... asins)throws Exception{
        var fields=json.createObjectNode();var products=fields.putArray("products");for(String asin:asins)products.addObject().put("asin",asin).put("title","Synthetic "+asin);
        fields.put("pageCount",1).put("itemCount",asins.length).put("inventoryComplete",inventoryComplete);
        adapter.result=new CollectionAdapter.Observation(Instant.parse(date),complete?"COMPLETE":"PARTIAL",complete,fields);
        jdbc.update("UPDATE collection_schedule SET next_at=TIMESTAMP '2000-01-01 00:00:00'");service.tick();
    }
    @Test void firstBaselineRepeatedAppearanceAndTwoDayAbsence()throws Exception{
        service.configure("STORE",store,adapter.provider(),true,null);
        observe("2026-10-20T12:00:00Z",true,"B0AUTO0001","B0AUTO0002");
        assertThat(count("watch_new_product_event")).isZero();
        observe("2026-10-21T12:00:00Z",true,"B0AUTO0002","B0AUTO0003");
        assertThat(count("watch_new_product_event")).isEqualTo(1);
        observe("2026-10-21T14:00:00Z",true,"B0AUTO0002","B0AUTO0003");
        assertThat(jdbc.queryForObject("SELECT missing_count FROM watch_presence WHERE store_id=? AND asin='B0AUTO0001'",Integer.class,store)).isZero();
        observe("2026-10-22T12:00:00Z",false,"B0AUTO0002");
        assertThat(jdbc.queryForObject("SELECT missing_count FROM watch_presence WHERE store_id=? AND asin='B0AUTO0001'",Integer.class,store)).isZero();
        observe("2026-10-23T12:00:00Z",true,"B0AUTO0002","B0AUTO0003");
        assertThat(jdbc.queryForObject("SELECT missing_count FROM watch_presence WHERE store_id=? AND asin='B0AUTO0001'",Integer.class,store)).isZero();
        observe("2026-10-24T12:00:00Z",true,"B0AUTO0001","B0AUTO0002","B0AUTO0003");
        assertThat(count("watch_new_product_event")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT missing_count FROM watch_presence WHERE store_id=? AND asin='B0AUTO0001'",Integer.class,store)).isZero();
        observe("2026-10-19T12:00:00Z",true,"B0AUTO0002");
        assertThat(jdbc.queryForObject("SELECT missing_count FROM watch_presence WHERE store_id=? AND asin='B0AUTO0001'",Integer.class,store)).isZero();
    }
    @Test void noApprovedSourceAndPauseDuringCollectionCannotAdvanceBaseline()throws Exception{
        adapter.authorized=false;
        assertThatThrownBy(()->service.requireWatchSource()).isInstanceOf(ResponseStatusException.class);
        adapter.authorized=true;service.configure("STORE",store,adapter.provider(),true,null);
        adapter.during=()->jdbc.update("UPDATE watch_store SET status='DISABLED',version=version+1 WHERE id=?",store);
        observe("2026-10-20T12:00:00Z",true,"B0AUTO0001");
        assertThat(count("watch_auto_baseline")).isZero();assertThat(service.jobs()).extracting(CollectionService.Job::status).containsExactly("CANCELLED");
    }
    @Test void retryAfterAndExpiredLeaseRecoverWithoutParallelJobs()throws Exception{
        service.configure("STORE",store,adapter.provider(),true,null);adapter.failure=new CollectionAdapter.CollectionFailure(true,600);
        observe("2026-10-20T12:00:00Z",true,"B0AUTO0001");
        assertThat(service.jobs()).extracting(CollectionService.Job::status).containsExactly("RETRY");
        service.tick();assertThat(service.jobs()).hasSize(1);assertThat(service.jobs().get(0).attempts()).isEqualTo(1);
        jdbc.update("UPDATE collection_job SET status='RUNNING',lease_until=TIMESTAMP '2000-01-01 00:00:00',lease_token='old'");adapter.failure=null;
        service.tick();assertThat(service.jobs().get(0).status()).isEqualTo("SUCCEEDED");assertThat(count("watch_auto_baseline")).isEqualTo(1);
    }
    @Test void searchCoverageNeverTurnsMissingSearchResultsIntoDelistings() throws Exception {
        inventoryComplete=false;service.configure("STORE",store,adapter.provider(),true,null);
        observe("2026-10-20T12:00:00Z",true,"B0AUTO0001","B0AUTO0002");
        observe("2026-10-21T12:00:00Z",true,"B0AUTO0002");
        observe("2026-10-22T12:00:00Z",true,"B0AUTO0002");
        assertThat(jdbc.queryForObject("SELECT missing_count FROM watch_presence WHERE store_id=? AND asin='B0AUTO0001'",Integer.class,store)).isZero();
    }
    @Test void explicitCollectAfterOwnerEditReplacesStaleInFlightJob() throws Exception {
        adapter.source="oalur-us";service.enqueue("STORE",store);
        observe("2026-10-20T12:00:00Z",true,"B0AUTO0001");
        jdbc.update("UPDATE collection_job SET status='RUNNING',lease_token='old'");
        jdbc.update("UPDATE watch_store SET version=version+1 WHERE id=?",store);
        service.enqueue("STORE",store);
        assertThat(service.jobs().get(0).status()).isEqualTo("CANCELLED");
        observe("2026-10-21T12:00:00Z",true,"B0AUTO0001");
        assertThat(service.jobs()).extracting(CollectionService.Job::status).contains("SUCCEEDED","CANCELLED");
    }
    long count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE store_id=?",Long.class,store);}
    @Test void storeTimingValidatesAndPreservesActiveJobFence()throws Exception{
        var schedule=service.configure("STORE",store,adapter.provider(),true,null);
        var saved=service.saveStoreTiming(store,new CollectionService.Timing(3,"09:30","Asia/Shanghai",0,null,true));
        assertThat(saved.intervalDays()).isEqualTo(3);assertThat(saved.localTime()).isEqualTo("09:30");assertThat(saved.version()).isEqualTo(1);
        assertThat(Instant.parse(saved.nextAt()).isAfter(Instant.now())).isTrue();
        assertThat(service.schedules().getFirst().version()).isEqualTo(schedule.version());
        assertThatThrownBy(()->service.saveStoreTiming(store,new CollectionService.Timing(1,"08:00","Asia/Shanghai",0,null,true))).hasMessageContaining("409");
        for(var input:List.of(new CollectionService.Timing(0,"08:00","Asia/Shanghai",1,null,true),new CollectionService.Timing(31,"08:00","Asia/Shanghai",1,null,true),new CollectionService.Timing(1,"24:00","Asia/Shanghai",1,null,true),new CollectionService.Timing(1,"08:00","invalid",1,null,true)))
            assertThatThrownBy(()->service.saveStoreTiming(store,input)).hasMessageContaining("400");
        adapter.during=()->service.saveStoreTiming(store,new CollectionService.Timing(7,"10:00","America/Los_Angeles",1,null,true));
        observe("2026-10-20T12:00:00Z",true,"B0AUTO0001");
        assertThat(service.jobs().getFirst().status()).isEqualTo("SUCCEEDED");
    }
    @Test void manualCollectionDoesNotMoveTheScheduledStart()throws Exception{
        service.configure("STORE",store,adapter.provider(),true,null);
        var saved=service.saveStoreTiming(store,new CollectionService.Timing(7,"09:30","Asia/Shanghai",0,null,true));
        jdbc.update("UPDATE collection_schedule SET manual_requested=TRUE");
        var fields=json.createObjectNode().put("pageCount",1).put("itemCount",1).put("inventoryComplete",false);fields.putArray("products").addObject().put("asin","B0AUTO0001").put("title","Synthetic");
        adapter.result=new CollectionAdapter.Observation(Instant.now(),"COMPLETE",true,fields);service.tick();
        assertThat(service.jobs().getFirst().status()).isEqualTo("SUCCEEDED");
        assertThat(service.storeTiming(store).nextAt()).isEqualTo(saved.nextAt());assertThat(service.schedules().getFirst().manualRequested()).isFalse();
        service.tick();assertThat(service.jobs()).hasSize(1);
    }
    @Test void timingUsesWallClockAcrossDstAndKeepsMultiDayCadence(){
        assertThat(CollectionService.nextOccurrence(Instant.parse("2026-03-07T11:00:00Z"),Instant.parse("2026-03-07T11:00:00Z"),1,"03:00","America/Los_Angeles")).isEqualTo(Instant.parse("2026-03-08T10:00:00Z"));
        assertThat(CollectionService.nextOccurrence(Instant.parse("2026-10-27T05:00:00Z"),Instant.parse("2026-10-20T01:30:00Z"),3,"09:30","Asia/Shanghai")).isEqualTo(Instant.parse("2026-10-29T01:30:00Z"));
    }

}
