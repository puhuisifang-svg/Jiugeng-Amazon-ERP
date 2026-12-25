package com.jiugeng.erp.oalur;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.*;
import com.jiugeng.erp.iam.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest @ActiveProfiles("test") @AutoConfigureMockMvc @Transactional
class OalurSyncTest {
    @Autowired JdbcClient db;
    @Autowired TransactionTemplate tx;
    @Autowired ObjectMapper json;
    @Autowired OalurSnapshots snapshots;
    @Autowired MockMvc mvc;
    @TempDir Path dir;
    private final AuthenticatedActor actor=mock(AuthenticatedActor.class);
    private final OalurChannel.Login login=new OalurChannel.Login("",UUID.randomUUID().toString());
    private final Instant time=Instant.parse("2026-12-23T00:00:00Z");
    private final List<String> calls=new ArrayList<>();
    private boolean fail=true,empty=false,partial=false;
    private OalurChannel.Failure failure=OalurChannel.Failure.AUTH;
    private OalurSync sync;
    private OalurTargets source(int scope,String... ids){
        return new OalurTargets(){
            public int scope(){return scope;}
            public List<Target> targets(){return Arrays.stream(ids).map(i->new Target(i,"Demo")).toList();}
        };
    }
    @BeforeEach void setup()throws Exception{
        Path file=Files.createFile(dir.resolve("key"),PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        byte[] bytes=new byte[32];new java.security.SecureRandom().nextBytes(bytes);Files.write(file,bytes);
        var channel=new OalurChannel(){
            public Quota verify(Access input){
                if(!login.equals(input.current()))throw new Halt(Failure.AUTH);
                return new Quota(4,20);
            }
            public Reading lookup(Access input,String asin,Extras extras){
                if(!login.equals(input.current()))throw new Halt(Failure.AUTH);
                calls.add(asin);
                if(fail&&asin.endsWith(failure==Failure.LAYOUT?"1":"2"))throw new Halt(failure);
                var data=json.createObjectNode().put("site","US").put("asin",asin);
                if(!empty)data.put("purchases","50+");
                if(!partial&&!empty)data.put("sales30",0);
                return new Reading(data,"");
            }
        };
        sync=new OalurSync(db,List.of(source(1,"B0DEMO0001","invalid"),source(2,"B0DEMO0001","B0DEMO0002")),
            snapshots,tx,channel,new OalurVault(file.toString(),json),mock(AuditTrail.class));
    }
    @Test void deduplicatesAndResumesWithoutChangingExistingCollection(){
        String old=db.sql("SELECT * FROM collection_schedule").query().listOfRows().toString();
        sync.bindToken(login.token(),0,actor);
        String stored=db.sql("SELECT access_sealed FROM oalur_api").query(String.class).single();
        assertThat(stored).doesNotContain(login.token());
        db.sql("UPDATE oalur_api SET plan_day=NULL").update();sync.tick(time.minusSeconds(1));assertThat(calls).isEmpty();
        sync.tick(time);sync.tick(time.plusSeconds(100));
        assertThat(sync.status().connection()).isEqualTo("EXPIRED");
        assertThat(sync.status().run().done()).isEqualTo(1);
        assertThat(sync.page(0).total()).isEqualTo(2);
        assertThatThrownBy(()->sync.bindToken(UUID.randomUUID().toString(),2,actor)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(sync.status().run().state()).isEqualTo("PAUSED");
        fail=false;sync.bindToken(login.token(),2,actor);sync.tick(time.plusSeconds(150));
        assertThat(calls).hasSize(2);sync.manual(actor);
        sync.tick(time.plusSeconds(200));
        assertThat(calls).containsExactly("B0DEMO0001","B0DEMO0002","B0DEMO0002");
        assertThat(sync.status().run().state()).isEqualTo("DONE");
        assertThat(sync.status().run().done()).isEqualTo(2);
        assertThat(sync.facts(List.of("B0DEMO0001","B0DEMO0002"),1)).containsOnlyKeys("B0DEMO0001");
        assertThat(db.sql("SELECT * FROM collection_schedule").query().listOfRows().toString()).isEqualTo(old);
        assertThat(snapshots.latest("B0DEMO0001").orElseThrow().path("sales30").asInt(-1)).isZero();
    }
    @Test void validatesScopeAndCalendar()throws Exception{
        assertThatThrownBy(()->sync.settings(new OalurSync.Settings(true,8,false,false,0,false,false,false),actor)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        var raw=json.readTree("""
           {"asin":"B0DEMO0001","site":"US","purchases":"50+","sales30":null,"monthly":{"2026-11":0,"2026-12":200,"2025-09":1},"daily":{"2026-12-21":1,"2026-12-24":99},"other":"drop"}
           """);
        var data=snapshots.normalize("B0DEMO0001",raw,time);
        assertThat(data.has("sales30")).isFalse();
        assertThat(data.has("other")).isFalse();
        assertThat(data.path("monthly").size()).isOne();
        assertThat(data.path("daily").size()).isOne();
        assertThat(data.path("purchases").asText()).isEqualTo("50+");
        assertThatThrownBy(()->snapshots.normalize("B0DEMO0002",raw,time)).isInstanceOf(OalurChannel.Halt.class);
    }
    @Test void verificationIsReadOnlyAndDoesNotReinterpretTheOldBrowserBinding(){
        db.sql("UPDATE oalur_config SET connection='READY',account_hint='legacy' WHERE id=1").update();
        assertThat(sync.status().connection()).isEqualTo("UNBOUND");
        assertThat(sync.status().account()).isNull();
        sync.bindToken(login.token(),0,actor);
        assertThat(sync.status().remaining()).isEqualTo(20);
        assertThat(sync.status().accessKind()).isEqualTo("SHARED");
        assertThatThrownBy(()->sync.bindToken(UUID.randomUUID().toString(),1,actor))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(sync.status().settings().revision()).isEqualTo(1);
        assertThat(sync.status().run()).isNull();
        assertThat(calls).isEmpty();
        assertThat(new OalurVault(dir.resolve("key").toString(),json).open(
            db.sql("SELECT access_sealed FROM oalur_api").query(String.class).single())).isEqualTo(login);
    }
    @Test void noDataAndPartialAreNotSalesSuccessAndManualCoversTodaysSchedule(){
        fail=false;empty=true;
        sync.bindToken(login.token(),0,actor);
        sync.manual(actor);
        var today=LocalDate.now(ZoneId.of("Asia/Shanghai")).atTime(23,45).atZone(ZoneId.of("Asia/Shanghai")).toInstant();
        sync.tick(today);sync.tick(today.plusSeconds(5));
        assertThat(calls).hasSize(2);
        assertThat(sync.status().run().state()).isEqualTo("NO_DATA");
        assertThat(sync.status().run().empty()).isEqualTo(2);
        assertThat(sync.status().completedAt()).isNull();
        empty=false;partial=true;
        sync.tick(today.plusSeconds(86400));
        assertThat(sync.status().run().state()).isEqualTo("PARTIAL");
        assertThat(sync.status().run().partial()).isEqualTo(2);
        assertThat(sync.status().run().sales()).isZero();
        assertThat(sync.status().completedAt()).isNull();
    }
    @Test void storesWholeKeywordPageAndOnlyAuthorizesEligibleCurrentCover(){
        String asin="B0DEMO0001",cover="https://m.media-amazon.com/images/I/demo_A.jpg";
        var data=json.createObjectNode().put("asin",asin).put("site","US").put("imageUrl",cover);
        var words=data.putArray("keywords");
        for(int i=0;i<102;i++)words.addObject().put("term","term "+i);
        var domains=List.of(source(1,asin),source(2,"B0DEMO0002"));
        var images=new OalurImages();
        var monitor=images.monitorOalurImages(db,snapshots,domains);
        var selection=images.candidateOalurImages(db,snapshots,domains);
        var admin=images.syncOalurImages(db,snapshots,domains);
        for(int i=0;i<2;i++){
            String run=UUID.randomUUID().toString();
            db.sql("INSERT INTO oalur_run(id,started_at,trigger_kind,state,detail) VALUES(:id,'test','DAILY','DONE','test')").param("id",run).update();
            if(i==1)data.remove("imageUrl");
            assertThat(snapshots.save(run,asin,data,time.plusSeconds(i))).isEqualTo("PARTIAL");
            assertThat(snapshots.latest(asin).orElseThrow().path("keywords").size()).isEqualTo(100);
            assertThat(monitor.contains(cover)).isEqualTo(i==0);
            assertThat(monitor.contains(cover.replace("_","X"))).isFalse();
            assertThat(selection.contains(cover)).isFalse();
            assertThat(admin.contains(cover)).isEqualTo(i==0);
            if(i==0)assertThat(admin.scan("",10).urls()).contains(cover);
            assertThat(images.monitorOalurImages(db,snapshots,List.of(source(1))).contains(cover)).isFalse();
        }
    }
    @Test void savesOnlyRealRollingObservations(){
        var data=json.createObjectNode().put("site","US").put("asin","B0DEMO0001").put("last1",0);
        for(int i:List.of(0,2)){
            String run=UUID.randomUUID().toString();
            db.sql("INSERT INTO oalur_run(id,started_at,trigger_kind,state,detail) VALUES(:id,'test','DAILY','DONE','test')").param("id",run).update();
            snapshots.save(run,"B0DEMO0001",data.put("last1",i),time.plusSeconds(i*86400L));
        }
        var points=snapshots.latest("B0DEMO0001").orElseThrow().path("daily");
        assertThat(points.size()).isEqualTo(2);
        assertThat(points.path("2026-12-22").asInt(-1)).isZero();
        assertThat(points.has("2026-12-23")).isFalse();
        assertThat(points.path("2026-12-24").asInt()).isEqualTo(2);
    }
    @Test void mismatchedItemDoesNotBlockOthersAndRetrySkipsSuccessfulItems(){
        failure=OalurChannel.Failure.LAYOUT;
        sync.bindToken(login.token(),0,actor);
        sync.manual(actor);
        Instant now=Instant.now();
        sync.tick(now);
        assertThat(sync.status().run().failed()).isOne();
        assertThat(sync.status().run().sales()).isOne();
        assertThat(sync.status().run().state()).isEqualTo("ERROR");
        fail=false;
        sync.manual(actor);sync.tick(now.plusSeconds(2));
        assertThat(calls).containsExactly("B0DEMO0001","B0DEMO0002","B0DEMO0001");
        assertThat(sync.status().run().state()).isEqualTo("DONE");
    }
    @Test void anonymousCannotReadOrConfigure()throws Exception{
        mvc.perform(post("/api/v1/oalur/key/initialize?revision=0")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/oalur/status")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/oalur/access-token?revision=0")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/oalur/application?revision=0")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/oalur/sync")).andExpect(status().isUnauthorized());
    }
    private OalurVault managedVault(){
        return new OalurVault("",json,dir.resolve("development").toString());
    }
    private OalurSync withVault(OalurVault vault){
        return new OalurSync(db,List.of(),snapshots,tx,mock(OalurChannel.class),vault,mock(AuditTrail.class));
    }
    @Test void firstSetupCreatesOnlyOnePrivateKeyAndReloadsIt() throws Exception {
        var vault=managedVault();
        var service=withVault(vault);
        assertThat(service.status().keyState()).isEqualTo("NEW");
        Path key=dir.resolve(".oalur-private/vault.key");
        assertThat(key).doesNotExist();
        service.initializeKey(0,actor);
        assertThat(Files.size(key)).isEqualTo(32);
        assertThat(Files.getPosixFilePermissions(key)).isEqualTo(PosixFilePermissions.fromString("rw-------"));
        assertThat(service.status().settings().revision()).isEqualTo(1);
        assertThat(service.status().keyState()).isEqualTo("MANAGED");
        assertThat(service.status().connection()).isEqualTo("UNBOUND");
        var sealed=vault.seal(login);
        assertThatThrownBy(()->service.initializeKey(1,actor)).hasMessageContaining("不能重新生成");
        assertThat(managedVault().open(sealed)).isEqualTo(login);
    }
    @Test void wrongEnvironmentKeyCannotClaimAConnectionOrReplaceIt()throws Exception{
        sync.bindToken(login.token(),0,actor);
        var other=managedVault();
        other.initialize();
        var service=withVault(other);
        assertThat(service.status().keyState()).isEqualTo("RESTORE");
        assertThat(service.status().installed()).isFalse();
        assertThatThrownBy(()->service.bindToken(login.token(),service.status().settings().revision(),actor))
            .hasMessageContaining("恢复本环境原密钥");
        assertThat(sync.status().keyState()).isEqualTo("EXTERNAL");
    }
    @Test void missingKeyWithStoredCredentialsOrWrongRevisionNeverGenerates() {
        var service=withVault(managedVault());
        assertThatThrownBy(()->service.initializeKey(3,actor)).hasMessageContaining("配置已变化");
        db.sql("UPDATE oalur_api SET sealed='synthetic' WHERE id=1").update();
        assertThat(service.status().keyState()).isEqualTo("RESTORE");
        assertThatThrownBy(()->service.initializeKey(0,actor)).hasMessageContaining("不能重新生成");
        assertThat(dir.resolve(".oalur-private")).doesNotExist();
    }
    @Test void managedKeyRejectsSymlinksAndRacingWriters() throws Exception {
        var first=managedVault();
        var second=managedVault();
        first.initialize();
        assertThatThrownBy(second::initialize).isInstanceOf(FileAlreadyExistsException.class);
        var file=dir.resolve(".oalur-private/vault.key");
        Files.delete(file);
        Files.createSymbolicLink(file,dir.resolve("key"));
        assertThat(managedVault().state(false)).isEqualTo("RESTORE");
        assertThat(managedVault().ready()).isFalse();
    }
    @Test void temporaryFailureDoesNotRequeueOnEachTickOrBlockTheNextDay(){
        failure=OalurChannel.Failure.UNAVAILABLE;
        sync.bindToken(login.token(),0,actor);
        db.sql("UPDATE oalur_api SET plan_day=NULL").update();
        sync.tick(time);sync.tick(time.plusSeconds(100));
        assertThat(sync.status().connection()).isEqualTo("READY");
        assertThat(sync.status().run().state()).isEqualTo("ERROR");
        assertThat(calls).hasSize(2);
        fail=false;
        sync.tick(time.plusSeconds(86400));sync.tick(time.plusSeconds(86500));
        assertThat(sync.runs(10)).extracting(OalurSync.Run::state).containsExactly("DONE","FAILED");
        assertThat(calls).hasSize(4);
    }
    @Test void oldBindingAndUnconfirmedIssuanceCannotSendOrStart(){
        db.sql("UPDATE oalur_api SET connection='TOKEN_REQUIRED',sealed='legacy',plan_day=NULL").update();
        sync.tick(time);
        assertThatThrownBy(()->sync.manual(actor)).hasMessageContaining("请先");
        assertThatThrownBy(sync::refreshQuota).hasMessageContaining("请先验证");
        assertThatThrownBy(()->sync.bindApplication("example-app",UUID.randomUUID().toString(),false,false,0,actor)).hasMessageContaining("明确确认");
        assertThat(sync.status().run()).isNull();
        assertThat(calls).isEmpty();
        sync.bindToken(login.token(),0,actor);
        assertThat(db.sql("SELECT sealed FROM oalur_api").query(String.class).single()).isEqualTo("legacy");
        assertThat(sync.status().connection()).isEqualTo("READY");
        assertThat(sync.status().toString()).doesNotContain(login.token());
    }
    @Test void quotaRejectionDoesNotSilentlyRemainReadyOrExposeCredentials(){
        sync.bindToken(login.token(),0,actor);
        db.sql("UPDATE oalur_api SET access_sealed='invalid'").update();
        assertThatThrownBy(sync::refreshQuota).hasMessageContaining("已保存的授权无法读取");
        assertThat(sync.status().connection()).isEqualTo("EXPIRED");
        assertThat(sync.status().run()).isNull();
    }
    private OalurSync realReader(List<String> paths,Deque<OalurApi.Reply> replies){
        var api=new OalurApi(json,r->{
            paths.add(r.method()+" "+r.uri().getPath());
            return replies.removeFirst();
        },Clock.systemUTC());
        return new OalurSync(db,List.of(source(1,"B0DEMO0001","B0DEMO0002")),snapshots,tx,api,
            new OalurVault(dir.resolve("key").toString(),json),mock(AuditTrail.class));
    }
    @Test void aQueuedRunCanRecoverAfterQuota401AndNoExtraReadOrGrantOccurs(){
        var paths=new ArrayList<String>();
        var replies=new ArrayDeque<OalurApi.Reply>();
        var quota=new OalurApi.Reply(200,"{\"code\":0,\"data\":{\"invokes\":8,\"rest\":40}}");
        replies.add(quota);
        replies.add(new OalurApi.Reply(401,"{\"code\":401,\"message\":\"token expired\"}"));
        replies.add(quota);
        var reader=realReader(paths,replies);
        reader.bindToken(login.token(),0,actor);
        reader.manual(actor);
        assertThatThrownBy(reader::refreshQuota).hasMessageContaining("查询额度 · HTTP 401 · 业务码 401");
        assertThat(reader.status().connection()).isEqualTo("EXPIRED");
        assertThat(reader.status().run().state()).isEqualTo("PAUSED");
        reader.bindToken(UUID.randomUUID().toString(),2,actor);
        reader.tick(Instant.now());
        assertThat(reader.status().run().state()).isEqualTo("ERROR");
        assertThat(reader.status().run().done()).isZero();
        assertThat(paths).containsExactlyElementsOf(Collections.nCopies(3,"GET /v2/flow/access/summary"));
    }
    @Test void appRestartCanReadSavedBearerAndShowSafeProductDiagnosticsWithoutReissuance(){
        var paths=new ArrayList<String>();
        var replies=new ArrayDeque<OalurApi.Reply>();
        var quota=new OalurApi.Reply(200,"{\"code\":0,\"data\":{\"invokes\":8,\"rest\":40}}");
        replies.add(quota);replies.add(quota);
        replies.add(new OalurApi.Reply(200,"{\"code\":50405,\"message\":\""+login.token()+"\"}"));
        replies.add(new OalurApi.Reply(200,"{\"code\":50535,\"message\":\""+login.token()+"\"}"));
        realReader(paths,replies).bindToken(login.token(),0,actor);
        var reader=realReader(paths,replies);
        reader.manual(actor);reader.tick(Instant.now());
        var run=reader.status().run();
        assertThat(run.done()).isOne();
        assertThat(run.empty()).isOne();
        assertThat(run.detail()).contains("商品详情","HTTP 200","业务码 50535","参数错误").doesNotContain(login.token());
        assertThat(reader.page(0).items().getFirst().note()).contains("50405","产品库").doesNotContain(login.token());
        assertThat(paths).hasSize(4).allMatch(v->v.startsWith("GET "));
    }
    @Test void savedApplicationCanBeUsedOnlyAfterExplicitConsent()throws Exception{
        var iv=new byte[12];new java.security.SecureRandom().nextBytes(iv);
        var aes=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(javax.crypto.Cipher.ENCRYPT_MODE,new javax.crypto.spec.SecretKeySpec(Files.readAllBytes(dir.resolve("key")),"AES"),
            new javax.crypto.spec.GCMParameterSpec(128,iv));
        aes.updateAAD("jiugeng/oalur/api/v1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var old=aes.doFinal(json.writeValueAsBytes(Map.of("appId","shared-app","secret",UUID.randomUUID().toString())));
        var sealed=Base64.getEncoder().encodeToString(iv)+"."+Base64.getEncoder().encodeToString(old);
        db.sql("UPDATE oalur_api SET sealed=:sealed,connection='TOKEN_REQUIRED'").param("sealed",sealed).update();
        var paths=new ArrayList<String>();
        var replies=new ArrayDeque<OalurApi.Reply>();
        var reader=realReader(paths,replies);
        assertThatThrownBy(()->reader.bindApplication(null,null,true,false,0,actor)).hasMessageContaining("明确确认");
        assertThat(paths).isEmpty();
        assertThat(reader.status().connection()).isEqualTo("TOKEN_REQUIRED");
        replies.add(grant());replies.add(balance());
        reader.bindApplication(null,null,true,true,0,actor);
        assertThat(paths).containsExactly("POST /v2/token/get","GET /v2/flow/access/summary");
        assertThat(reader.status().accessKind()).isEqualTo("APP");
        assertThat(reader.status().run()).isNull();
        assertThat(db.sql("SELECT sealed FROM oalur_api").query(String.class).single()).isEqualTo(sealed);
    }
    private OalurApi.Reply grant(){
        return new OalurApi.Reply(200,"{\"code\":0,\"data\":{\"access_token\":\""+UUID.randomUUID()+"\",\"expires_in\":7200}}");
    }
    private OalurApi.Reply balance(){
        return new OalurApi.Reply(200,"{\"code\":0,\"data\":{\"invokes\":8,\"rest\":40}}");
    }
    @Test void restartsReuseTokenAndOnlyOneRefreshIsAllowedPerBatch(){
        var paths=new ArrayList<String>();
        var replies=new ArrayDeque<OalurApi.Reply>();
        var denied=new OalurApi.Reply(401,"{\"code\":401}");
        var missing=new OalurApi.Reply(200,"{\"code\":50404}");
        replies.addAll(List.of(grant(),balance(),balance(),denied,grant(),missing,denied));
        var reader=realReader(paths,replies);
        reader.bindApplication("demo-application",UUID.randomUUID().toString(),false,true,0,actor);
        var afterRestart=realReader(paths,replies);
        afterRestart.manual(actor);
        afterRestart.tick(Instant.now());
        assertThat(afterRestart.status().run().empty()).isOne();
        assertThat(afterRestart.status().run().state()).isEqualTo("PAUSED");
        assertThat(afterRestart.status().connection()).isEqualTo("EXPIRED");
        String detail="GET /v2/oalur/v2/product/detail";
        assertThat(paths).containsExactly("POST /v2/token/get","GET /v2/flow/access/summary",
            "GET /v2/flow/access/summary",detail,"POST /v2/token/get",detail,detail);
        assertThat(replies).isEmpty();
    }
    @Test void refreshOnlyWhenNeededAndPersistTheRotatedToken(){
        var paths=new ArrayList<String>();
        var replies=new ArrayDeque<OalurApi.Reply>();
        replies.addAll(List.of(grant(),balance(),new OalurApi.Reply(200,"{\"code\":401}"),grant(),balance(),balance()));
        var reader=realReader(paths,replies);
        reader.bindApplication("demo-application",UUID.randomUUID().toString(),false,true,0,actor);
        var old=db.sql("SELECT access_sealed FROM oalur_api").query(String.class).single();
        reader.refreshQuota();
        assertThat(db.sql("SELECT access_sealed FROM oalur_api").query(String.class).single()).isNotEqualTo(old);
        realReader(paths,replies).refreshQuota();
        assertThat(paths.stream().filter(v->v.startsWith("POST"))).hasSize(2);
        assertThat(reader.status().connection()).isEqualTo("READY");
        assertThat(replies).isEmpty();
    }
}
