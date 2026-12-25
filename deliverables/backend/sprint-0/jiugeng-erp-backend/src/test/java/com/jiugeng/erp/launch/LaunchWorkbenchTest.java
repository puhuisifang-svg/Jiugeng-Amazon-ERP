package com.jiugeng.erp.launch;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import java.util.*;
import java.time.LocalDate;
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class LaunchWorkbenchTest {
 @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired JdbcTemplate jdbc;
 @Test void candidateFiltersCountsAndObservationStayConsistent()throws Exception{
  String admin=user("ADMIN"),prefix="Synthetic-filter-"+UUID.randomUUID(),owner="owner-"+UUID.randomUUID();
  String first=post("/selection/workbench",Map.of("requestId",UUID.randomUUID().toString(),"type","OTHER","title",prefix+"-one","owner",owner,"reason","filter test"),admin,200).path("id").asText();
  String second=post("/selection/workbench",Map.of("requestId",UUID.randomUUID().toString(),"type","OTHER","title",prefix+"-two","owner",owner,"reason","filter test"),admin,200).path("id").asText();
  JsonNode filtered=get("/selection/workbench?q="+prefix+"&source=OTHER&owner="+owner+"&state=TODO",admin);
  assertThat(filtered.path("total").asInt()).isEqualTo(2);
  assertThat(filtered.path("items").findValuesAsText("id")).contains(first,second);
  assertThat(filtered.path("buckets").path("TODO").asInt()).isEqualTo(2);
  assertThat(filtered.path("counts")).isEqualTo(filtered.path("buckets"));
  assertThat(filtered.path("owners").toString()).contains(owner);assertThat(filtered.path("items").get(0).has("observation")).isTrue();
  assertThat(get("/selection/workbench?q="+prefix+"&source=AMAZON",admin).path("total").asInt()).isZero();
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/selection/workbench?state=REVIEW").header("Authorization",admin)).andExpect(status().isBadRequest());
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/selection/workbench?source=invalid").header("Authorization",admin)).andExpect(status().isBadRequest());
 }
 @Test @org.springframework.transaction.annotation.Transactional
 void oalurIsSeparateAndFrozenAtTransfer()throws Exception{
  String admin=user("ADMIN"),writer=user("SELECTION"),root="/selection/workbench";
  String asin="B0"+UUID.randomUUID().toString().substring(0,8).toUpperCase(Locale.ROOT);
  String id=post(root,Map.of("type","AMAZON","asinOrUrl",asin,"title","Synthetic","owner","A","reason","Observation"),admin,200).path("id").asText();
  String run=UUID.randomUUID().toString();
  jdbc.update("INSERT INTO oalur_run(id,started_at,trigger_kind,state,detail) VALUES(?,?,'DAILY','DONE','test')",run,"2026-12-01T00:00:00Z");
  var sample=json.createObjectNode().put("site","US").put("asin",asin).put("source","鸥鹭").put("sales30",141).put("purchases","50+")
      .put("price",23).put("ratingCount",0).put("reviewCount",14).put("observedAt","2026-12-01T00:00:00Z");
  jdbc.update("INSERT INTO oalur_snapshot(asin,observed_at,run_id,payload) VALUES(?,?,?,?)",asin,"2026-12-01T00:00:00Z",run,sample.toString());
  assertThat(post("/oalur/candidates",List.of(asin),writer,200).path(asin).path("sales30").asInt()).isEqualTo(141);
  post("/oalur/sync",Map.of(),writer,403);
  String url=root+"/"+id;
  var item=get(root+"?q="+asin,admin).path("items").get(0);
  assertThat(item.path("observation").path("salesValue").asText()).isEqualTo("50+");
  assertThat(item.path("observation").path("ratingCount").asInt(-1)).isZero();
  assertThat(get(url+"/observation",admin).path("observation")).isEqualTo(item.path("observation"));
  var w=get(url,admin).path("workspace");
  ObjectNode d=w.path("document").deepCopy();
  d.put("salesValue","100+").put("salesSource","Manual").put("simpleRisk","CLEAR")
      .put("rating","4.2").put("oalurDate_rating","2026-11-25");
  w=save(url,w,d,admin,200);
  post(url+"/draft",Map.of("version",w.path("version").asLong(),"followVersion",0,"transfer",Map.of("title","Frozen","market","US")),admin,200);
  String project=get("/development/projects/candidate/"+id,admin).path("id").asText();
  jdbc.update("UPDATE oalur_snapshot SET payload=? WHERE run_id=?",sample.put("sales30",155).toString(),run);
  var doc=get("/development/projects/"+project,admin).path("project").path("document");
  assertThat(json.readTree(doc.path("sourceSnapshot").asText()).path("oalur").path("sales30").asInt()).isEqualTo(141);
  assertThat(doc.path("analysis").path("monthlySales").asText()).isEqualTo("100+");
  assertThat(doc.path("analysis").path("price").asText()).contains("23","USD");
  assertThat(doc.path("analysis").path("reviews").asText()).isEqualTo("14");
  assertThat(doc.path("analysis").path("marketEvidence").asText()).contains("鸥鹭补充","评分数 0","2026-12-01","候选已采纳鸥鹭 评分 2026-11-25").doesNotContain("子体购买");
 }
 @Test void repeatedAsinAndCanonicalUrlReopenWithoutChangingAssessment()throws Exception{
  String admin=user("ADMIN"),root="/selection/workbench",asin="B0"+UUID.randomUUID().toString().substring(0,8).toUpperCase(Locale.ROOT);
  String id=post(root,Map.of("type","AMAZON","asinOrUrl",asin.toLowerCase(Locale.ROOT),"title","First","owner","A","reason","Original"),admin,200).path("id").asText();
  JsonNode before=get(root+"/"+id,admin).path("workspace");
  assertThat(before.path("document").path("assessmentMode").asText()).isEqualTo("SIMPLE");
  var next=post(root,Map.of("type","AMAZON","asinOrUrl","https://www.amazon.com/dp/"+asin+"?ref=example","title","Second","owner","B","reason","Changed"),admin,200);
  assertThat(next.path("reused").asBoolean()).isTrue();
  assertThat(next.path("id").asText()).isEqualTo(id);
  assertThat(get(root+"/"+id,admin).path("workspace")).isEqualTo(before);
  assertThat(get(root+"?q="+asin,admin).path("total").asInt()).isEqualTo(1);
 }
 @Test void savedCandidateIdentityIsSearchable()throws Exception{
  String admin=user("ADMIN");
  for(String root:List.of("/selection/workbench")){
   String request=UUID.randomUUID().toString();String id=post(root,Map.of("requestId",request,"type","OTHER","title","Synthetic original","owner","Before","reason","Synthetic identity regression"),admin,200).path("id").asText();
   JsonNode w=get(root+"/"+id,admin).path("workspace");ObjectNode d=w.path("document").deepCopy();String name="Synthetic-renamed-"+request;d.put("name",name).put("owner","After");save(root+"/"+id,w,d,admin,200);
   JsonNode found=get(root+"?q="+name,admin);assertThat(found.path("total").asInt()).isEqualTo(1);assertThat(found.path("items").get(0).path("owner").asText()).isEqualTo("After");
  }
 }
 @Test void noCandidateReviewOrObservationCanBypassConfirmation()throws Exception{
  String admin=user("ADMIN"),id=UUID.randomUUID().toString(),url="/selection/workbench/"+id;
  post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic","owner","Researcher","reason",""),admin,200);
  var w=get(url,admin).path("workspace");
  for(String op:List.of("SUBMIT","APPROVE","RETURN","REJECT","REVIEW_RISK"))action(url,w,op,"Retired",admin,410);
  post(url+"/development",Map.of(),admin,410);
  post(url+"/follow",Map.of("action","WATCH","version",w.path("version").asLong(),"followVersion",0),admin,400);
  assertThat(get(url,admin).path("workspace")).isEqualTo(w);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_project WHERE candidate_id=?",Integer.class,id)).isZero();
 }
 @Test void legacyCreationCannotBypassNewRiskAndProjectGates()throws Exception{
  String admin=user("ADMIN");String id=post("/selection/candidates",Map.of("asinOrUrl","B0NEWGATE1","title","Synthetic gate"),admin,200).path("id").asText();
  post("/selection/candidates/"+id+"/transition",Map.of("version",0,"status","APPROVED"),admin,410);
  post("/product-development",Map.of("requestId",UUID.randomUUID().toString(),"fields",Map.of("name","Synthetic manual")),admin,410);
 }
 @Test void exactCostAndUnknownValidation(){ObjectNode d=completeDoc();assertThat(LaunchRules.cost(d).get("profit")).isEqualByComparingTo("6");assertThat(LaunchRules.cost(d).get("lowPriceProfit")).isEqualByComparingTo("4.6");assertThat(LaunchRules.cost(d).get("highCostProfit")).isEqualByComparingTo("5.2");((ObjectNode)d.path("costs").get(0)).putNull("amount");assertThatThrownBy(()->LaunchRules.cost(d)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);}
 @Test void confirmedCandidateTransfersToOneDevelopmentProject()throws Exception{
  String admin=user("ADMIN"),writer=user("SELECTION"),reader=user("PRODUCT_MATERIAL"),id=UUID.randomUUID().toString(),url="/selection/workbench/"+id;
  post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic quick opportunity","owner","Researcher","reason","Interview evidence"),writer,200);
  JsonNode w=get(url,writer).path("workspace");assertThat(w.path("document").path("assessmentMode").asText()).isEqualTo("SIMPLE");
  ObjectNode d=w.path("document").deepCopy();d.put("conclusion","Develop folding storage").put("simpleRisk","CLEAR").put("simpleRiskNote","Checked intended design and target market").put("market","CA");
  d.putArray("specs").addObject().put("id","source-spec").put("name","Width").put("target","20").put("unit","cm");
  d.putArray("requirements").addObject().put("id","source-req").put("proposal","Folding structure").put("standard","Fold 100 times without damage").put("priority","MUST");
  save(url,w,d,reader,403);w=save(url,w,d,writer,200);assertThat(w.path("issues")).isEmpty();
  var transfer=Map.of("version",w.path("version").asLong(),"direction","Develop folding storage","transfer",Map.of("title","Folding storage","market","CA"));
  post(url+"/draft",transfer,writer,403);
  post(url+"/draft",transfer,admin,200);
  save(url,w,d,writer,400);
  String project=get("/development/projects/candidate/"+id,admin).path("id").asText();
  JsonNode doc=get("/development/projects/"+project,admin).path("project").path("document");
  assertThat(doc.path("goal").asText()).isEqualTo("Develop folding storage");assertThat(doc.path("market").asText()).isEqualTo("CA");
  assertThat(doc.path("specifications").get(0).path("value").asText()).isEqualTo("20 cm");assertThat(doc.path("requirements").get(0).path("required").asBoolean()).isTrue();
  assertThat(json.readTree(doc.path("sourceSnapshot").asText()).path("workspace")).isEqualTo(d);
  assertThat(post(url+"/draft",transfer,admin,200).path("id").asText()).isEqualTo(project);
  assertThat(get("/development/projects/candidate/"+id,admin).path("id").asText()).isEqualTo(project);
  assertThat(get("/development/projects/"+project,admin).path("project").path("document")).isEqualTo(doc);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_project WHERE candidate_id=?",Integer.class,id)).isEqualTo(1);
 }
 @Test void confirmedTransferStillBlocksExplicitRisksAndStaleEdits()throws Exception{
  String admin=user("ADMIN"),id=UUID.randomUUID().toString(),url="/selection/workbench/"+id;
  post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic","owner","Tester","reason",""),admin,200);
  var w=get(url,admin).path("workspace");ObjectNode d=w.path("document").deepCopy();
  var blocked=save(url,w,d.put("simpleRisk","BLOCKED"),admin,200);
  post(url+"/draft",Map.of("version",blocked.path("version").asLong(),"transfer",Map.of("title","Blocked")),admin,400);
  save(url,w,d,admin,409);
  d.put("simpleRisk","PENDING").putArray("risks").addObject().put("id","risk").put("type","PATENT").put("conclusion","BLOCKED");
  blocked=save(url,blocked,d,admin,200);
  post(url+"/draft",Map.of("version",blocked.path("version").asLong(),"transfer",Map.of("title","Blocked")),admin,400);
  assertThat(get(url,admin).path("hasDevelopment").asBoolean()).isFalse();
 }
 @Test void longCandidateRequirementsRemainVisibleInTheSourceSnapshot()throws Exception{
  String admin=user("ADMIN"),id=UUID.randomUUID().toString(),url="/selection/workbench/"+id;
  post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic long source","owner","Researcher","reason","Evidence"),admin,200);
  JsonNode w=get(url,admin).path("workspace");ObjectNode d=w.path("document").deepCopy();d.put("conclusion","x".repeat(2100)).put("simpleRisk","CLEAR").put("simpleRiskNote","Checked");
  d.putArray("requirements").addObject().put("id","long").put("standard","x".repeat(121));
  w=save(url,w,d,admin,200);post(url+"/draft",Map.of("version",w.path("version").asLong(),"transfer",Map.of("title","Test")),admin,200);
  String project=get("/development/projects/candidate/"+id,admin).path("id").asText();JsonNode doc=get("/development/projects/"+project,admin).path("project").path("document");
  assertThat(doc.path("requirements")).isEmpty();assertThat(doc.path("sourceTransferNote").asText()).contains("验收要求 0/1");
  assertThat(json.readTree(doc.path("sourceSnapshot").asText()).path("workspace")).isEqualTo(d);assertThat(doc.path("goal").asText()).isEmpty();
 }
 @Test void quickDecisionAndDraftAreReversibleWithoutFakingReview()throws Exception{
  String admin=user("ADMIN"),writer=user("SELECTION"),root="/selection/workbench";
  String id=UUID.randomUUID().toString(),ref=UUID.randomUUID().toString(),url=root+"/"+id;
  for(String key:List.of(id,ref))post(root,Map.of("requestId",key,"type","OTHER","title","Test "+key,"owner","Synthetic","reason",""),writer,200);
  long v=get(url,writer).path("workspace").path("version").asLong();
  var park=Map.of("action","PARK","version",v,"followVersion",0);
  post(url+"/follow",park,writer,200);post(url+"/follow",park,writer,409);
  assertThat(get(root+"?state=PARKED&q="+id,writer).path("total").asInt()).isOne();
  assertThat(get(root+"?state=TODO&q="+id,writer).path("total").asInt()).isZero();
  post(url+"/follow",Map.of("action","RESUME","version",v,"followVersion",1),writer,200);
  var input=json.createObjectNode().put("version",v).put("direction","Washable liner");
  input.putObject("transfer").put("title","Test project");
  post(url+"/draft",input,admin,409);
  input.put("followVersion",2);
  post(url+"/draft",input,writer,403);
  post(url+"/draft",input.deepCopy().put("version",v+1),admin,409);
  input.putArray("references").add(id);post(url+"/draft",input,admin,400);
  input.putArray("references").add(ref);
  String project=post(url+"/draft",input,admin,200).path("id").asText();
  assertThat(post(url+"/draft",input,admin,200).path("id").asText()).isEqualTo(project);
  assertThat(get(url,admin).path("workspace").path("state").asText()).isEqualTo("NEW");
  assertThat(get(root+"?state=TODO&q="+id,admin).path("total").asInt()).isZero();
  assertThat(get(root+"?state=DEVELOPMENT&q="+id,admin).path("total").asInt()).isOne();
  assertThat(get(root+"?state=TODO&q="+ref,admin).path("items").get(0).path("referenceProjectId").asText()).isEqualTo(project);
  String pr="/development/projects/"+project;
  var record=get(pr,admin).path("project");var d=record.path("document");
  assertThat(record.path("state").asText()).isEqualTo("DRAFT");
  assertThat(d.path("analysis").path("improvement").asText()).isEqualTo("Washable liner");
  assertThat(d.path("analysis").path("confirmed").asText()).isEqualTo("no");
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM selection_approval_snapshot WHERE candidate_id=?",Integer.class,id)).isZero();
  for(String cmd:List.of("SUBMIT_DESIGN","CONFIRM_DESIGN","ISSUE_SAMPLES","DELETE"))
   post(pr+"/commands",Map.of("requestId",UUID.randomUUID().toString(),"revision",record.path("revision").asLong(),"action",cmd,"data",Map.of()),admin,cmd.equals("DELETE")?200:400);
  assertThat(get(root+"?state=TODO&q="+id,admin).path("total").asInt()).isOne();
  assertThat(get(root+"?q="+ref,admin).path("items").get(0).hasNonNull("referenceProjectId")).isFalse();
 }
 @Test void directHandoverRespectsSelectedOwnerReferencesAndIdentity()throws Exception{
  String admin=user("ADMIN"),writer=user("SELECTION"),root="/selection/workbench";
  String id=UUID.randomUUID().toString(),other=UUID.randomUUID().toString(),url=root+"/"+id;
  for(String key:List.of(id,other))post(root,Map.of("requestId",key,"type","OTHER","title","Synthetic "+key,"owner","Designer","reason",""),writer,200);
  var w=get(url,writer).path("workspace");
  post(url+"/follow",Map.of("action","PARK","version",w.path("version").asLong(),"followVersion",0),writer,200);
  assertThat(get(root+"?state=PARKED&q="+id,writer).path("total").asInt()).isOne();
  ObjectNode d=w.path("document").deepCopy();
  d.put("reason","Evidence").put("simpleRisk","CLEAR").put("simpleRiskNote","Initial review").put("salesValue","50+").put("ratingCount","103").put("referencePrice","24 USD").put("conclusion","New removable cover");
  d.putArray("references").addObject().put("id",other);
  w=save(url,w,d,writer,200);
  String owner=get("/development/projects/employees",admin).get(0).path("id").asText();
  var plan=Map.of("ownerId",owner,"title","Synthetic transfer","market","JP","styles",List.of(Map.of("name","Grey"),Map.of("name","Sand")));
  post(url+"/draft",Map.of("version",w.path("version").asLong(),"followVersion",1,"transfer",plan),admin,200);
  assertThat(get(root+"?state=PARKED&q="+id,writer).path("total").asInt()).isZero();
  assertThat(get(root+"?state=DEVELOPMENT&q="+id,writer).path("total").asInt()).isOne();
  String project=get("/development/projects/candidate/"+id,admin).path("id").asText();
  var p=get("/development/projects/"+project,admin).path("project");var doc=p.path("document");var a=doc.path("analysis");
  assertThat(p.path("ownerId").asText()).isEqualTo(owner);
  assertThat(doc.path("market").asText()).isEqualTo("JP");assertThat(doc.path("styles").size()).isEqualTo(2);
  assertThat(a.path("price").asText()).isEqualTo("24 USD");assertThat(a.path("monthlySales").asText()).isEqualTo("50+");
  assertThat(a.path("reviews").asText()).isEmpty();assertThat(a.path("proof").asText()).isEmpty();
  assertThat(a.path("confirmed").asText()).isEqualTo("no");assertThat(a.path("risk").asText()).contains("Initial review");
  assertThat(get(root+"?q="+other,admin).path("items").get(0).path("referenceProjectId").asText()).isEqualTo(project);
  assertThat(get("/development/projects/candidate/"+other,admin).path("id").asText()).isEmpty();
  var progress=post("/development/projects/candidate-progress",List.of(project),admin,200);
  assertThat(progress.get(0).path("total").asInt()).isEqualTo(2);
  post("/development/projects/candidate-progress",List.of(project),writer,200);
  post(url+"/follow",Map.of("action","RECAP","note","must not be accepted"),user("PRODUCT_MATERIAL"),403);
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/development/projects/candidate-progress").contentType(MediaType.APPLICATION_JSON).content("[]")).andExpect(status().isUnauthorized());
 }
 private ObjectNode completeDoc(){ObjectNode d=json.createObjectNode();d.put("name","Synthetic concept").put("owner","Developer").put("reason","Opportunity").put("customer","Customer").put("scenario","Scenario").put("conclusion","Proceed").put("market","US").put("salesMissingReason","Prototype: customer interview").put("price",20).put("commission",.15).put("advertising",.1).put("loss",.05).put("rateDate",LocalDate.now().toString()).put("costBasis","Synthetic").put("specVersion","1").put("riskVersion","1").put("startDate",LocalDate.now().toString()).put("endDate",LocalDate.now().plusDays(30).toString());
 d.putArray("needs").addObject().put("id","need-1").put("pain","Storage").put("evidence","Synthetic interview").put("validation","Test compactness");d.putArray("specs").addObject().put("id","spec-1").put("name","size").put("target","20cm");d.putArray("requirements").addObject().put("id","requirement-1").put("needId","need-1").put("priority","MUST").put("owner","Developer").put("proposal","Folding").put("standard","Fold test");
 ArrayNode risks=d.putArray("risks");for(String t:LaunchRules.RISK_TYPES)risks.addObject().put("id",t).put("type",t).put("market","US").put("scope","Synthetic scope").put("method","Synthetic search").put("evidence","https://example.com/test").put("reason","Test only").put("investigator","Reviewer").put("date",LocalDate.now().toString()).put("conclusion","CLEAR");
 ArrayNode costs=d.putArray("costs");for(String c:List.of("采购","包装","头程","履约","其他"))costs.addObject().put("id",c).put("category",c).put("currency","USD").put("rate",1).put("amount",c.equals("采购")?8:0).put("basis","Synthetic explicit amount");ArrayNode scores=d.putArray("criteria");for(int i=0;i<5;i++)scores.addObject().put("id","score-"+i).put("score",3).put("reason","Synthetic evidence");return d;}
 private JsonNode action(String url,JsonNode w,String a,String reason,String token,int expected)throws Exception{return post(url+"/action",Map.of("version",w.path("version").asLong(),"action",a,"reason",reason,"selfConfirmed",true),token,expected);}
 private JsonNode save(String url,JsonNode w,JsonNode d,String token,int expected)throws Exception{String response=mvc.perform(put("/api/v1"+url).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",w.path("version").asLong(),"document",d)))).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();return json.readTree(response);}
 private JsonNode post(String url,Object body,String token,int expected)throws Exception{String response=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1"+url).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();return json.readTree(response);}
 private JsonNode get(String url,String token)throws Exception{return json.readTree(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1"+url).header("Authorization",token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
 private String user(String role)throws Exception{String id=UUID.randomUUID().toString(),password=UUID.randomUUID().toString();jdbc.update("INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password) VALUES(?,?,?,?,?,'ENABLED',FALSE)",id,id,"Synthetic evaluator",new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(password),role);jdbc.update("INSERT INTO iam_user_role(user_id,role_id) SELECT id,role FROM iam_user WHERE id=?",id);return "Bearer "+post("/auth/login",Map.of("loginName",id,"password",password),"",200).path("token").asText();}
}
