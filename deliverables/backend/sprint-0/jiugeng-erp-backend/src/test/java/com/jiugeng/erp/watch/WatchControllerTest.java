package com.jiugeng.erp.watch;
import static org.assertj.core.api.Assertions.assertThat;import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;import com.fasterxml.jackson.databind.*;import java.util.*;import org.junit.jupiter.api.*;import org.springframework.beans.factory.annotation.Autowired;import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;import org.springframework.boot.test.context.SpringBootTest;import org.springframework.http.MediaType;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.test.context.ActiveProfiles;import org.springframework.test.web.servlet.MockMvc;
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") class WatchControllerTest{
 static final String PASSWORD="Watch-Test-42";@Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired JdbcTemplate jdbc;
 @BeforeEach void reset(){scanCatalog.invalidate();jdbc.update("DELETE FROM watch_scan_task");jdbc.update("DELETE FROM watch_scan_state");jdbc.update("DELETE FROM watch_presence");jdbc.update("DELETE FROM product_development");jdbc.update("DELETE FROM watch_new_product_event");jdbc.update("UPDATE watch_store SET baseline_run_id=NULL");jdbc.update("DELETE FROM watch_baseline_asin");jdbc.update("DELETE FROM watch_snapshot_asin");jdbc.update("DELETE FROM watch_run");jdbc.update("DELETE FROM watch_store");jdbc.update("DELETE FROM selection_candidate_evidence");jdbc.update("DELETE FROM selection_candidate_note");jdbc.update("DELETE FROM selection_candidate_tag");jdbc.update("DELETE FROM selection_candidate");jdbc.update("DELETE FROM iam_password_reset_challenge");jdbc.update("DELETE FROM audit_event");jdbc.update("DELETE FROM iam_session");jdbc.update("DELETE FROM iam_user");}
 @Autowired WatchScanCatalog scanCatalog;
 private static final String SCAN="/api/v1/watch/discovery";
 private String addScan(String token,String seller)throws Exception{
  String shop=createStore(token,seller);
  for(String asin:List.of("B0TEST0001","B0TEST0002","B0TEST0003")){
   jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id,discovery,parent_asin) VALUES(?,'oalur-us',?,'Synthetic playpen',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'test',?,?)",
       shop,asin,asin.endsWith("3")?"BASELINE":"RECENT",asin.endsWith("3")?null:"B0PARENT01");
  }
  scanCatalog.invalidate();
  return shop;
 }
 @Test void scanGroupsBeforePagingKeepsReadersIsolatedAndRollsBackStalePage()throws Exception{
  String token=user("discovery-one","SELECTION"),other=user("discovery-two","SELECTION");
  String first=addScan(token,"SYNTHETIC-INBOX");addScan(token,"SYNTHETIC-TWO");
  mvc.perform(get(SCAN).header("Authorization",bearer(token))).andExpect(status().isOk())
   .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.counts.all.all").value(2))
   .andExpect(jsonPath("$.items[0].variants.length()").value(2))
   .andExpect(jsonPath("$.items[0].variants[0].product.shops.length()").value(2));
  var change=Map.of("asin","B0TEST0002","version",0,"choice","SEEN");
  mvc.perform(put(SCAN+"/decisions").header("Authorization",bearer(token)).contentType("application/json").content(json.writeValueAsBytes(List.of(change)))).andExpect(status().isOk());
  mvc.perform(put(SCAN+"/decisions").header("Authorization",bearer(token)).contentType("application/json").content(json.writeValueAsBytes(List.of(
   Map.of("asin","B0TEST0001","version",0,"choice","SEEN"),change)))).andExpect(status().isConflict());
  mvc.perform(get(SCAN).param("store",first).header("Authorization",bearer(token))).andExpect(jsonPath("$.total").value(1))
   .andExpect(jsonPath("$.items[0].variants.length()").value(1));
  mvc.perform(get(SCAN).param("store",first).header("Authorization",bearer(other))).andExpect(jsonPath("$.items[0].variants.length()").value(2));
  mvc.perform(get(SCAN).param("size","1000").header("Authorization",bearer(token))).andExpect(status().isBadRequest());
  mvc.perform(get(SCAN).param("muted","围栏").header("Authorization",bearer(token))).andExpect(jsonPath("$.total").value(0));
 }
 private JsonNode scanPost(String path,String auth,Object value,int code)throws Exception{
  var response=mvc.perform(post(path).header("Authorization",auth).contentType("application/json").content(json.writeValueAsBytes(value)))
   .andExpect(status().is(code)).andReturn().getResponse().getContentAsByteArray();
  return response.length==0?json.createObjectNode():json.readTree(response);
 }
 @Test void scanBridgeUsesRealPairingAndExplicitIdsAndDoesNotMarkSeen()throws Exception{
  String token=user("scan-editor","SELECTION"),auth=bearer(token),read=bearer(user("scan-reader","PRODUCT_MATERIAL"));
  addScan(token,"SYNTHETIC-CLAIM");
  var a=Map.of("key","B0PARENT01","asin","B0TEST0001");
  var b=Map.of("key","B0TEST0003","asin","B0TEST0003");
  String ai=SCAN+"/ai",root="/api/v1/development/codex",bridge=root+"/bridge";
  scanPost(ai,read,List.of(a),403);
  scanPost(ai,auth,List.of(a,a),400);
  scanPost(ai,auth,List.of(Map.of("key","B0PARENT01","asin","B0TEST0003")),400);
  String id=scanPost(ai,auth,List.of(a),200).get(0).path("id").asText();
  var batch=scanPost(ai,auth,List.of(a,b),200);
  assertThat(batch.size()).isEqualTo(2);assertThat(batch.toString()).contains(id);
  String credential=(UUID.randomUUID().toString()+UUID.randomUUID()).replace("-","");
  var hash=java.security.MessageDigest.getInstance("SHA-256").digest(credential.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  scanPost(root+"/pair",auth,Map.of("challenge","JG-"+HexFormat.of().formatHex(hash)),200);
  var device="Codex "+credential;
  assertThat(scanPost(bridge,device,Map.of("operation","list"),200).size()).isEqualTo(2);
  var answer=Map.of("decision","建议关注","summary","有观察价值","feature","可折叠","idea","尝试改色","risk","信息不足","next","核对尺寸");
  var ret=Map.of("operation","return","id",id,"suggestions",answer);
  scanPost(bridge,device,ret,409);
  var claim=scanPost(bridge,device,Map.of("operation","claim","id",id),200);
  assertThat(claim.at("/source/asin").asText()).isEqualTo("B0TEST0001");
  assertThat(claim.path("source").has("cachedImage")).isFalse();
  scanPost(bridge,device,Map.of("operation","return","id",id,"suggestions",Map.of("other","bad")),400);
  scanPost(bridge,device,ret,200);scanPost(bridge,device,ret,200);
  assertThat(scanPost(ai,auth,List.of(a),200).at("/0/answer/decision").asText()).isEqualTo("建议关注");
  mvc.perform(get(SCAN).header("Authorization",auth)).andExpect(jsonPath("$.total").value(1));
  mvc.perform(get(ai).header("Authorization",bearer(user("scan-other","SELECTION")))).andExpect(jsonPath("$.total").value(0));
  mvc.perform(delete(ai+"/"+id).header("Authorization",auth)).andExpect(status().isConflict());
 }
 @Test void lateScanThumbnailIsAttachedOnceOnClaimAndRemovedShopsDoNotCount()throws Exception{
  String token=user("scan-late-image","SELECTION");
  String shop=addScan(token,"SYNTHETIC-LATE");
  jdbc.update("UPDATE watch_presence SET image_url=? WHERE asin='B0TEST0001'","https://example.invalid/late.jpg");
  var cache=new java.util.concurrent.atomic.AtomicBoolean();
  com.jiugeng.erp.catalogmedia.CatalogExportImages thumbnails=(imageId,url)->
      cache.get()?Optional.of(new byte[]{1}):Optional.empty();
  var tasks=new WatchScanTasks(org.springframework.jdbc.core.simple.JdbcClient.create(jdbc),json,thumbnails,scanCatalog);
  var device=new com.jiugeng.erp.iam.CodexDelegation.Delegate("test-reader","a".repeat(64),false,false,false,false,true);
  var submit=tasks.submit(device.userId(),List.of(new WatchScanTasks.Request("B0PARENT01","B0TEST0001")));
  String id=submit.getFirst().id();
  assertThat(submit.getFirst().hasImage()).isFalse();
  cache.set(true);
  JsonNode claim=json.valueToTree(tasks.handle(device,id,"claim",json.createObjectNode()).orElseThrow());
  assertThat(claim.at("/source/files/0/id").asText()).isNotEmpty();
  assertThat(claim.path("source").has("cachedImage")).isFalse();
  assertThat(tasks.get(device.userId(),Set.of("B0PARENT01")).getFirst().hasImage()).isTrue();
  assertThat(json.<JsonNode>valueToTree(tasks.handle(device,id,"claim",json.createObjectNode()).orElseThrow())).isEqualTo(claim);
  assertThat(tasks.pending(device)).hasSize(1);
  jdbc.update("UPDATE watch_store SET removed=TRUE WHERE id=?",shop);
  scanCatalog.invalidate();
  var history=tasks.history(device.userId(),1,Set.of());
  assertThat(history.total()).isZero();
  assertThat(history.pending()).isZero();
  assertThat(history.families()).isEmpty();
  assertThat(tasks.pending(device)).isEmpty();
  assertThat(tasks.history(device.userId(),1,Set.of("B0PARENT01")).tasks()).isEmpty();
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM watch_scan_task",Integer.class)).isEqualTo(1);
 }
 @Test void todayUsesBeijingDayAndManualJudgementWithoutLosingHistory()throws Exception{
  String token=user("watch-today","SELECTION"),store=createStore(token,"SYNTHETIC-TODAY");
  run(token,store,"today-base","SUCCEEDED",1,1,true,List.of("B0BASE0001"));
  run(token,store,"today-next","SUCCEEDED",6,1,true,List.of("B0BASE0001","B0NEW00001","B0NEW00002","B0NEW00003","B0NEW00004","B0NEW00005"));
  var zone=java.time.ZoneId.of("Asia/Shanghai");
  var start=java.time.LocalDate.now(zone).atStartOfDay(zone).toInstant();
  int[] offsets={-1,0,300,86399,86400};
  for(int i=0;i<offsets.length;i++)jdbc.update("UPDATE watch_new_product_event SET first_detected_at=?,novelty_status='SUSPECTED' WHERE asin=?",
    java.sql.Timestamp.from(start.plusSeconds(offsets[i])),"B0NEW0000"+(i+1));
  jdbc.update("UPDATE watch_new_product_event SET novelty_override='EXCLUDED' WHERE asin='B0NEW00002'");
  jdbc.update("UPDATE watch_new_product_event SET novelty_override='CONFIRMED',novelty_status='PENDING' WHERE asin='B0NEW00003'");
  mvc.perform(get("/api/v1/watch/today")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/v1/watch/today").header("Authorization",bearer(token))).andExpect(status().isOk())
     .andExpect(jsonPath("$[0].storeId").value(store)).andExpect(jsonPath("$[0].listed").value(3)).andExpect(jsonPath("$[0].novel").value(2));
  mvc.perform(get("/api/v1/watch/stores").header("Authorization",bearer(token))).andExpect(jsonPath("$[0].baselineAsinCount").value(6))
     .andExpect(jsonPath("$[0].lastRunStatus").value("SUCCEEDED"));
  mvc.perform(get("/api/v1/watch/stores/"+store+"/events").header("Authorization",bearer(token))).andExpect(jsonPath("$.length()").value(5));
  jdbc.update("UPDATE watch_store SET removed=TRUE WHERE id=?",store);
  mvc.perform(get("/api/v1/watch/today").header("Authorization",bearer(token))).andExpect(jsonPath("$.length()").value(0));
 }
 @Test void emptyAndOversizeTargetFiltersCannotReadTheWholeList()throws Exception{
  String token=user("target-check","SELECTION");
  String path="/api/v1/collection/targets";
  mvc.perform(get(path).param("kind","STORE").param("ids","")).andExpect(status().isUnauthorized());
  mvc.perform(get(path).param("kind","STORE").param("ids","").header("Authorization",bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
  mvc.perform(get(path).param("kind","STORE").param("ids","x,".repeat(60)+"x").header("Authorization",bearer(token))).andExpect(status().isBadRequest());
  mvc.perform(get(path).param("kind","OTHER").param("ids","x").header("Authorization",bearer(token))).andExpect(status().isForbidden());
 }
 @Test void safeBaselineDiffAndCandidateTraceSurviveFormalWorkflow()throws Exception{String token=user("watcher","SELECTION");String store=createStore(token,"STORE-A");run(token,store,"run-1","SUCCEEDED",2,1,true,List.of("B0BASE0001","B0BASE0002")).andExpect(jsonPath("$.baselineChanged").value(true)).andExpect(jsonPath("$.events.length()").value(0));String baseline=jdbc.queryForObject("SELECT baseline_run_id FROM watch_store WHERE id=?",String.class,store);
  run(token,store,"run-empty","SUCCEEDED",0,1,true,List.of()).andExpect(jsonPath("$.baselineChanged").value(false)).andExpect(jsonPath("$.run.integrityStatus").value("INCOMPLETE"));assertThat(jdbc.queryForObject("SELECT baseline_run_id FROM watch_store WHERE id=?",String.class,store)).isEqualTo(baseline);
  run(token,store,"run-bad","SUCCEEDED",1,2,false,List.of("B0BASE0001")).andExpect(jsonPath("$.baselineChanged").value(false));assertThat(jdbc.queryForObject("SELECT baseline_run_id FROM watch_store WHERE id=?",String.class,store)).isEqualTo(baseline);
  String response=run(token,store,"run-2","SUCCEEDED",3,1,true,List.of("B0BASE0001","B0BASE0002","B0NEW00001")).andExpect(jsonPath("$.events.length()").value(1)).andReturn().getResponse().getContentAsString();String eventId=json.readTree(response).at("/events/0/id").asText();
  run(token,store,"run-3","SUCCEEDED",3,1,true,List.of("B0BASE0001","B0BASE0002","B0NEW00001")).andExpect(jsonPath("$.events.length()").value(0));assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM watch_new_product_event",Integer.class)).isEqualTo(1);
  String confirmed=mvc.perform(post("/api/v1/watch/events/{id}/confirm",eventId).header("Authorization",bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.item.status").value("CONFIRMED")).andReturn().getResponse().getContentAsString();String candidate=json.readTree(confirmed).at("/candidate/id").asText();mvc.perform(post("/api/v1/watch/events/{id}/confirm",eventId).header("Authorization",bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true)).andExpect(jsonPath("$.candidate.id").value(candidate));
  mvc.perform(get("/api/v1/selection/workbench/"+candidate).header("Authorization",bearer(token)))
      .andExpect(status().isOk()).andExpect(jsonPath("$.workspace.document.assessmentMode").value("SIMPLE"));
  assertThat(jdbc.queryForMap("SELECT source,source_store,source_run_id,source_event_id FROM selection_candidate WHERE id=?",candidate)).containsEntry("SOURCE","WATCH").containsEntry("SOURCE_STORE","监控店铺").containsEntry("SOURCE_EVENT_ID",eventId);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE resource_type='WATCH'",Integer.class)).isGreaterThanOrEqualTo(6);
 }
 @Test void requestIdAndPermissionsAreEnforced()throws Exception{String writer=user("watcher","SELECTION");String store=createStore(writer,"STORE-B");run(writer,store,"same-key","SUCCEEDED",1,1,true,List.of("B0IDEMP0001")).andExpect(jsonPath("$.replayed").value(false));run(writer,store,"same-key","SUCCEEDED",1,1,true,List.of("B0IDEMP0001")).andExpect(jsonPath("$.replayed").value(true));run(writer,store,"same-key","SUCCEEDED",1,1,true,List.of("B0DIFFER001")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("WATCH_REQUEST_CONFLICT"));String read=user("product","PRODUCT_MATERIAL");mvc.perform(get("/api/v1/watch/stores").header("Authorization",bearer(read))).andExpect(status().isOk());mvc.perform(post("/api/v1/watch/stores").header("Authorization",bearer(read)).contentType(MediaType.APPLICATION_JSON).content("{\"storeKey\":\"DENIED\",\"storeName\":\"Denied\",\"sourceUrl\":\"https://example.com\"}")).andExpect(status().isForbidden());}
 @Test void remarksAndRemovalAreVersionedAuthorizedAndRecoverable() throws Exception {
  String writer=user("editor","SELECTION"),reader=user("reader","PRODUCT_MATERIAL"),id=createStore(writer,"TESTSELLER");
  run(writer,id,"baseline","SUCCEEDED",1,1,true,List.of("B0TEST0001"));
  long v=jdbc.queryForObject("SELECT version FROM watch_store WHERE id=?",Long.class,id);
  String body=json.writeValueAsString(Map.of("version",v,"remark","Updated note"));
  mvc.perform(patch("/api/v1/watch/stores/{id}/remark",id).header("Authorization",bearer(reader)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
  mvc.perform(patch("/api/v1/watch/stores/{id}/remark",id).header("Authorization",bearer(writer)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.remark").value("Updated note"));
  mvc.perform(patch("/api/v1/watch/stores/{id}/remark",id).header("Authorization",bearer(writer)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
  mvc.perform(delete("/api/v1/watch/stores/{id}",id).param("version",""+(v+1)).header("Authorization",bearer(reader))).andExpect(status().isForbidden());
  mvc.perform(delete("/api/v1/watch/stores/{id}",id).param("version",""+v).header("Authorization",bearer(writer))).andExpect(status().isConflict());
  mvc.perform(delete("/api/v1/watch/stores/{id}",id).param("version",""+(v+1)).header("Authorization",bearer(writer))).andExpect(status().isOk());
  mvc.perform(get("/api/v1/watch/stores").header("Authorization",bearer(writer))).andExpect(jsonPath("$.length()").value(0));
  assertThat(jdbc.queryForObject("SELECT status FROM watch_store WHERE id=?",String.class,id)).isEqualTo("DISABLED");
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM watch_run WHERE store_id=?",Integer.class,id)).isEqualTo(1);
  mvc.perform(post("/api/v1/watch/stores/from-url").header("Authorization",bearer(writer)).contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"https://www.amazon.com/sp?seller=TESTSELLER\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.remark").value("Updated note"));
 }

 @Test void timingRequiresWatchPermissionAndEventsAreStoreScoped()throws Exception{
  String token=user("timing-watcher","SELECTION"),denied=user("timing-denied","PRODUCT_MATERIAL");String id=createStore(token,"TIMING-SYNTHETIC"),other=createStore(token,"OTHER-SYNTHETIC");
  jdbc.update("INSERT INTO collection_schedule(id,kind,target_id,provider,enabled,next_at) VALUES(?,'STORE',?,'synthetic',TRUE,CURRENT_TIMESTAMP)",UUID.randomUUID().toString(),id);
  String path="/api/v1/collection/stores/"+id+"/timing";
  mvc.perform(get(path)).andExpect(status().isUnauthorized());
  mvc.perform(put(path).header("Authorization",bearer(denied)).contentType(MediaType.APPLICATION_JSON).content("{\"intervalDays\":2,\"localTime\":\"08:00\",\"timeZone\":\"Asia/Shanghai\",\"version\":0}")).andExpect(status().isForbidden());
  mvc.perform(put(path).header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content("{\"intervalDays\":2,\"localTime\":\"08:00\",\"timeZone\":\"Asia/Shanghai\",\"version\":0}")).andExpect(status().isOk()).andExpect(jsonPath("$.intervalDays").value(2)).andExpect(jsonPath("$.version").value(1));
  run(token,id,"timing-baseline","SUCCEEDED",1,1,true,List.of("B0BASE0001"));run(token,id,"timing-new","SUCCEEDED",2,1,true,List.of("B0BASE0001","B0NEW00001"));
  mvc.perform(get("/api/v1/watch/stores/{id}/events",id).header("Authorization",bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
  mvc.perform(get("/api/v1/watch/stores/{id}/events",other).header("Authorization",bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
 }
 @Autowired WatchNoveltyTarget novelty;
 @Test void noveltyIsIndependentVersionedAndKeepsDiscoveryDate()throws Exception{
  String writer=user("novelty-writer","SELECTION"),reader=user("novelty-reader","PRODUCT_MATERIAL"),store=createStore(writer,"NOVELTY-SYNTHETIC");
  run(writer,store,"novelty-base","SUCCEEDED",1,1,true,List.of("B0BASE0001"));
  run(writer,store,"novelty-new","SUCCEEDED",2,1,true,List.of("B0BASE0001","B0NEW00001"));
  String id=jdbc.queryForObject("SELECT id FROM watch_new_product_event WHERE store_id=?",String.class,store);
  jdbc.update("UPDATE watch_new_product_event SET first_detected_at=? WHERE id=?",java.sql.Timestamp.from(java.time.Instant.parse("2026-10-27T08:00:00Z")),id);
  jdbc.update("UPDATE watch_run SET adapter_name='amazon-public-us' WHERE id=(SELECT detected_run_id FROM watch_new_product_event WHERE id=?)",id);
  String path="/api/v1/watch/events/"+id+"/novelty";
  mvc.perform(put(path).header("Authorization",bearer(reader)).contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"action\":\"CONFIRMED\"}")).andExpect(status().isForbidden());
  mvc.perform(post(path+"/collect").header("Authorization",bearer(reader))).andExpect(status().isNotFound());
  mvc.perform(put(path).header("Authorization",bearer(writer)).contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"action\":\"BAD\"}")).andExpect(status().isBadRequest());
  mvc.perform(put(path).header("Authorization",bearer(writer)).contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"action\":\"EXCLUDED\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.noveltyOverride").value("EXCLUDED"));
  novelty.apply(new com.jiugeng.erp.collection.CollectionAdapter.Target("WATCH_NOVELTY",id,"B0NEW00001",0),"amazon-public-us","test-job",new com.jiugeng.erp.collection.CollectionAdapter.Observation(java.time.Instant.parse("2026-11-15T12:00:00Z"),"PARTIAL",true,json.createObjectNode().put("listedAt","August 28, 2026")));
  mvc.perform(get("/api/v1/watch/stores/{id}/events",store).header("Authorization",bearer(writer))).andExpect(jsonPath("$[0].noveltyStatus").value("CANDIDATE")).andExpect(jsonPath("$[0].availableDate").value("2026-08-28")).andExpect(jsonPath("$[0].noveltyOverride").value("EXCLUDED")).andExpect(jsonPath("$[0].detectedAt").value("2026-10-27T08:00:00Z"));
  mvc.perform(put(path).header("Authorization",bearer(writer)).contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"action\":\"RESET\"}")).andExpect(status().isConflict());
  mvc.perform(put(path).header("Authorization",bearer(writer)).contentType(MediaType.APPLICATION_JSON).content("{\"version\":1,\"action\":\"RESET\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.noveltyOverride").isEmpty());
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM watch_new_product_event WHERE store_id=?",Integer.class,store)).isEqualTo(1);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='WATCH_NOVELTY_MARK'",Integer.class)).isEqualTo(2);
 }
 @Test void storeProductEntersCandidatePoolWithImageAndDeduplicates()throws Exception{
  String token=user("candidate-writer","SELECTION"),reader=user("candidate-reader","PRODUCT_MATERIAL"),store=createStore(token,"CANDIDATE-SYNTHETIC");
  jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id,image_url) VALUES(?, 'test','B0TEST1234','Synthetic candidate',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'synthetic-run','https://example.com/product.jpg')",store);
  String endpoint="/api/v1/watch/stores/"+store+"/candidates",body="{\"asin\":\"B0TEST1234\"}";
  mvc.perform(post(endpoint).header("Authorization",bearer(reader)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
  mvc.perform(post(endpoint).header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content("{\"asin\":\"B0MISSING1\"}")).andExpect(status().isNotFound());
  mvc.perform(post(endpoint).header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.reused").value(false));
  mvc.perform(post(endpoint).header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.reused").value(true));
  mvc.perform(get("/api/v1/selection/workbench?q=B0TEST1234&source=WATCH").header("Authorization",bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].document.assessmentMode").value("SIMPLE")).andExpect(jsonPath("$.items[0].document.imageUrl").value("https://example.com/product.jpg")).andExpect(jsonPath("$.items[0].owner").value("candidate-writer"));
  String monitor=UUID.randomUUID().toString();
  try{
   jdbc.update("INSERT INTO monitor_target(id,marketplace,asin,tags_json,remark,baseline_json) VALUES(?,'US','B0TEST1234','[]','',?)",monitor,"{\"imageUrl\":\"https://example.com/observed.jpg\"}");
   mvc.perform(get("/api/v1/selection/workbench?q=B0TEST1234").header("Authorization",bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].observation.imageUrl").value("https://example.com/observed.jpg")).andExpect(jsonPath("$.items[0].document.imageUrl").value("https://example.com/product.jpg"));
  }finally{jdbc.update("DELETE FROM monitor_target WHERE id=?",monitor);}

 }
 @Autowired WatchMarketImages marketImages;
 @Test void localPoolCompletesOnlyMissingFieldsAndRestrictsImageAccess()throws Exception{
  String token=user("supplement-writer","SELECTION"),store=createStore(token,"SYNTHETIC-FILL");
  String image="https://m.media-amazon.com/images/I/syntheticwatch.jpg";
  jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id,price,price_type) VALUES(?,'apify-amazon-us','B0TEST0033','Primary',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'test',0,'OFFER_FROM')",store);
  var now=java.time.Instant.now().getEpochSecond();
  try{
   jdbc.update("INSERT INTO oalur_pool(cache_id,kind,subject,asin,payload,received,image_url) VALUES('watch-test-profile','PROFILE','test','B0TEST0033',?,?,?)",
       json.writeValueAsString(Map.of("title","Market","imageUrl",image,"listedAt","2026-11-01")),now,image);
   jdbc.update("INSERT INTO oalur_pool(cache_id,kind,subject,asin,payload,received) VALUES('watch-test-market','MARKET','test','B0TEST0033',?,?)",
       "{\"price\":99,\"rating\":4.8}",now);
   mvc.perform(get("/api/v1/watch/stores/{id}",store)).andExpect(status().isUnauthorized());
   mvc.perform(get("/api/v1/watch/stores/{id}",store).header("Authorization",bearer(token))).andExpect(status().isOk())
     .andExpect(jsonPath("$.automaticProducts[0].title").value("Primary"))
     .andExpect(jsonPath("$.automaticProducts[0].price").value(0))
     .andExpect(jsonPath("$.automaticProducts[0].rating").value("4.8"))
     .andExpect(jsonPath("$.automaticProducts[0].oalurFields[0]").value("imageUrl"))
     .andExpect(jsonPath("$.automaticProducts[0].oalurFields[1]").value("rating"))
     .andExpect(jsonPath("$.automaticProducts[0].oalurListedAt").value("2026-11-01"));
   assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM watch_presence WHERE store_id=? AND rating IS NULL AND image_url IS NULL",Integer.class,store)).isEqualTo(1);
   assertThat(marketImages.permission()).isEqualTo("watch.read");
   assertThat(marketImages.contains(image)).isTrue();
   assertThat(marketImages.contains(image+"?other")).isFalse();
   jdbc.update("UPDATE watch_store SET removed=TRUE WHERE id=?",store);
   assertThat(marketImages.contains(image)).isFalse();
  }finally{jdbc.update("DELETE FROM oalur_pool WHERE cache_id IN ('watch-test-profile','watch-test-market')");}
 }
 @Test void providerSwitchShowsOneLatestProductAndKeepsFirstDiscovery() throws Exception {
  String token=user("provider-switch","SELECTION"),store=createStore(token,"SYNTHETIC-SWITCH");
  var first=java.sql.Timestamp.from(java.time.Instant.parse("2026-11-01T00:00:00Z"));
  var latest=java.sql.Timestamp.from(java.time.Instant.parse("2026-12-01T00:00:00Z"));
  jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id) VALUES(?,'amazon-public-us','B0TEST0001','Old title',?,?,'old-run')",store,first,first);
  jdbc.update("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id) VALUES(?,'apify-amazon-us','B0TEST0001','Latest title',?,?,'new-run')",store,latest,latest);
  String body=mvc.perform(get("/api/v1/watch/stores/{id}",store).header("Authorization",bearer(token))).andExpect(status().isOk())
   .andExpect(jsonPath("$.automaticProducts.length()").value(1))
   .andExpect(jsonPath("$.automaticProducts[0].title").value("Latest title")).andReturn().getResponse().getContentAsString();
  assertThat(json.readTree(body).at("/automaticProducts/0/firstat").asText()).contains("2026-11-01");
 }
 private String createStore(String token,String key)throws Exception{String body=mvc.perform(post("/api/v1/watch/stores").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("storeKey",key,"storeName","监控店铺","sourceUrl","https://example.com/store")))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();return json.readTree(body).get("id").asText();}
 private org.springframework.test.web.servlet.ResultActions run(String token,String store,String request,String status,int count,int pages,boolean complete,List<String> asins)throws Exception{return mvc.perform(post("/api/v1/watch/stores/{id}/runs",store).header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("requestId",request,"status",status,"itemCount",count,"pageCount",pages,"pagesComplete",complete,"asins",asins))));}
 private String user(String name,String role)throws Exception{String id=UUID.randomUUID().toString();var encoder=new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();jdbc.update("INSERT INTO iam_user (id,login_name,display_name,password_hash,role,status,must_change_password) VALUES (?,?,?,?,?,'ENABLED',FALSE)",id,name,name,encoder.encode(PASSWORD),role);jdbc.update("INSERT INTO iam_user_role(user_id,role_id) SELECT id,role FROM iam_user WHERE id=?",id);String body=mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("loginName",name,"password",PASSWORD)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();return json.readTree(body).get("token").asText();}private String bearer(String token){return "Bearer "+token;}
}
