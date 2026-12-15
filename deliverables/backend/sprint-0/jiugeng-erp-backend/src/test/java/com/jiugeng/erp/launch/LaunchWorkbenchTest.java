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
  JsonNode w=get("/selection/workbench/"+first,admin).path("workspace");action("/selection/workbench/"+first,w,"START","",admin,200);
  JsonNode filtered=get("/selection/workbench?q="+prefix+"&source=OTHER&owner="+owner+"&state=EVALUATING",admin);
  assertThat(filtered.path("total").asInt()).isEqualTo(1);assertThat(filtered.path("items").get(0).path("id").asText()).isEqualTo(first);
  assertThat(filtered.path("counts").path("NEW").asInt()).isEqualTo(1);assertThat(filtered.path("counts").path("EVALUATING").asInt()).isEqualTo(1);
  assertThat(filtered.path("owners").toString()).contains(owner);assertThat(filtered.path("items").get(0).has("observation")).isTrue();
  assertThat(get("/selection/workbench?q="+prefix+"&source=AMAZON",admin).path("total").asInt()).isZero();
  jdbc.update("DELETE FROM launch_workspace WHERE kind='CANDIDATE' AND entity_id=?",second);jdbc.update("UPDATE selection_candidate SET status='REVIEWING' WHERE id=?",second);
  assertThat(get("/selection/workbench?q="+prefix+"&state=EVALUATING",admin).path("total").asInt()).isEqualTo(2);
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/selection/workbench?source=invalid").header("Authorization",admin)).andExpect(status().isBadRequest());
 }
 @Test void savedCandidateIdentityIsSearchable()throws Exception{
  String admin=user("ADMIN");
  for(String root:List.of("/selection/workbench")){
   String request=UUID.randomUUID().toString();String id=post(root,Map.of("requestId",request,"type","OTHER","title","Synthetic original","owner","Before","reason","Synthetic identity regression"),admin,200).path("id").asText();
   JsonNode w=get(root+"/"+id,admin).path("workspace");ObjectNode d=w.path("document").deepCopy();String name="Synthetic-renamed-"+request;d.put("name",name).put("owner","After");save(root+"/"+id,w,d,admin,200);
   JsonNode found=get(root+"?q="+name,admin);assertThat(found.path("total").asInt()).isEqualTo(1);assertThat(found.path("items").get(0).path("owner").asText()).isEqualTo("After");
  }
 }
 @Test void nonAmazonCandidateRiskGatesAndAtomicDevelopmentHandoff()throws Exception{
  String admin=user("ADMIN"),writer=user("SELECTION"),reader=user("PRODUCT_MATERIAL"),id=UUID.randomUUID().toString();
  post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic folding concept","owner","Researcher","reason","Synthetic customer evidence"),writer,200);
  JsonNode w=get("/selection/workbench/"+id,writer).path("workspace");
  w=action("/selection/workbench/"+id,w,"START","",writer,200);
  ObjectNode d=completeDoc();
  w=save("/selection/workbench/"+id,w,d,writer,200);
  action("/selection/workbench/"+id,w,"SUBMIT","",writer,400);
  action("/selection/workbench/"+id,w,"REVIEW_RISK","Synthetic review",writer,403);
  w=action("/selection/workbench/"+id,w,"REVIEW_RISK","Synthetic scope reviewed",admin,200);
  w=action("/selection/workbench/"+id,w,"SUBMIT","Ready",writer,200);
  save("/selection/workbench/"+id,w,d,writer,400);
  action("/selection/workbench/"+id,w,"APPROVE","Approved",writer,403);
  w=action("/selection/workbench/"+id,w,"APPROVE","Approved synthetic opportunity",admin,200);
  assertThat(w.path("state").asText()).isEqualTo("APPROVED");
  String project=jdbc.queryForObject("SELECT development_project_id FROM selection_candidate WHERE id=?",String.class,id);
  assertThat(project).isNotEqualTo(id);
  assertThat(get("/dashboard/production-products?keyword=Synthetic",admin).path("items").findValuesAsText("developmentId")).contains(project);
  JsonNode dev=get("/development/projects/"+project,reader).path("project");
  assertThat(dev.path("state").asText()).isEqualTo("DRAFT");
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_project WHERE candidate_id=?",Integer.class,id)).isEqualTo(1);
  action("/selection/workbench/"+id,w,"APPROVE","again",admin,400);
  mvc.perform(put("/api/v1/selection/candidates/"+id+"/research").header("Authorization",writer).contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isConflict());
 }
 @Test void riskDoubtsAndExpiredAuthorizationBlockReview()throws Exception{
  String admin=user("ADMIN"),id=UUID.randomUUID().toString();post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic risk","owner","Reviewer","reason","test"),admin,200);
  JsonNode w=get("/selection/workbench/"+id,admin).path("workspace");ObjectNode d=completeDoc();((ObjectNode)d.path("risks").get(0)).put("conclusion","DOUBT");w=save("/selection/workbench/"+id,w,d,admin,200);
  action("/selection/workbench/"+id,w,"REVIEW_RISK","cannot waive",admin,400);
  ((ObjectNode)d.path("risks").get(0)).put("conclusion","LICENSED").put("licenseScope","US").put("expires","2020-01-01");w=save("/selection/workbench/"+id,w,d,admin,200);action("/selection/workbench/"+id,w,"REVIEW_RISK","cannot waive expired license",admin,400);
  ObjectNode stale=json.createObjectNode().put("version",0);stale.set("document",d);mvc.perform(put("/api/v1/selection/workbench/"+id).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(stale.toString())).andExpect(status().isConflict());
 }
 @Test void legacyCreationCannotBypassNewRiskAndProjectGates()throws Exception{
  String admin=user("ADMIN");String id=post("/selection/candidates",Map.of("asinOrUrl","B0NEWGATE1","title","Synthetic gate"),admin,200).path("id").asText();
  post("/selection/candidates/"+id+"/transition",Map.of("version",0,"status","APPROVED"),admin,409);
  post("/product-development",Map.of("requestId",UUID.randomUUID().toString(),"fields",Map.of("name","Synthetic manual")),admin,410);
 }
 @Test void exactCostAndUnknownValidation(){ObjectNode d=completeDoc();assertThat(LaunchRules.cost(d).get("profit")).isEqualByComparingTo("6");assertThat(LaunchRules.cost(d).get("lowPriceProfit")).isEqualByComparingTo("4.6");assertThat(LaunchRules.cost(d).get("highCostProfit")).isEqualByComparingTo("5.2");((ObjectNode)d.path("costs").get(0)).putNull("amount");assertThatThrownBy(()->LaunchRules.cost(d)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);}
 @Test void simpleAssessmentSubmitsDirectlyAndTransfersToOneDevelopmentProject()throws Exception{
  String admin=user("ADMIN"),writer=user("SELECTION"),reader=user("PRODUCT_MATERIAL"),id=UUID.randomUUID().toString(),url="/selection/workbench/"+id;
  post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic quick opportunity","owner","Researcher","reason","Interview evidence"),writer,200);
  JsonNode w=get(url,writer).path("workspace");assertThat(w.path("document").path("assessmentMode").asText()).isEqualTo("SIMPLE");
  action(url,w,"SUBMIT","",writer,400);
  ObjectNode d=w.path("document").deepCopy();d.put("conclusion","Develop folding storage").put("simpleRisk","CLEAR").put("simpleRiskNote","Checked intended design and target market").put("market","CA");
  d.putArray("specs").addObject().put("id","source-spec").put("name","Width").put("target","20").put("unit","cm");
  d.putArray("requirements").addObject().put("id","source-req").put("proposal","Folding structure").put("standard","Fold 100 times without damage").put("priority","MUST");
  save(url,w,d,reader,403);w=save(url,w,d,writer,200);assertThat(w.path("issues")).isEmpty();
  assertThat(w.path("state").asText()).isEqualTo("NEW");w=action(url,w,"SUBMIT","",writer,200);
  action(url,w,"APPROVE","Approved",writer,403);save(url,w,d,writer,400);
  JsonNode review=w;w=action(url,w,"APPROVE","Proceed",admin,200);assertThat(w.path("state").asText()).isEqualTo("APPROVED");
  String project=get("/development/projects/candidate/"+id,admin).path("id").asText();
  JsonNode doc=get("/development/projects/"+project,admin).path("project").path("document");
  assertThat(doc.path("goal").asText()).isEqualTo("Develop folding storage");assertThat(doc.path("market").asText()).isEqualTo("CA");
  assertThat(doc.path("specifications").get(0).path("value").asText()).isEqualTo("20 cm");assertThat(doc.path("requirements").get(0).path("required").asBoolean()).isTrue();
  assertThat(json.readTree(doc.path("sourceSnapshot").asText()).path("workspace")).isEqualTo(d);
  post(url+"/development",Map.of(),admin,200);post(url+"/development",Map.of(),admin,200);
  assertThat(get("/development/projects/candidate/"+id,admin).path("id").asText()).isEqualTo(project);
  assertThat(get("/development/projects/"+project,admin).path("project").path("document")).isEqualTo(doc);
  action(url,review,"APPROVE","lost response retry",admin,409);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_project WHERE candidate_id=?",Integer.class,id)).isEqualTo(1);
  // Deleting and rebuilding uses the approved snapshot, not an empty legacy event.
  JsonNode development=get("/development/projects/"+project,admin).path("project");
  post("/development/projects/"+project+"/commands",Map.of("requestId",UUID.randomUUID().toString(),"revision",development.path("revision").asLong(),"action","DELETE","data",Map.of()),admin,200);
  post(url+"/development",Map.of(),admin,200);String replacement=get("/development/projects/candidate/"+id,admin).path("id").asText();
  assertThat(replacement).isNotEqualTo(project);assertThat(get("/development/projects/"+replacement,admin).path("project").path("document").path("sourceSnapshot")).isEqualTo(doc.path("sourceSnapshot"));
 }
 @Test void simpleAssessmentRetainsRiskBlocksAndSelfReviewConfirmation()throws Exception{
  String admin=user("ADMIN"),id=UUID.randomUUID().toString(),url="/selection/workbench/"+id;
  post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic quick risk","owner","Researcher","reason","Evidence"),admin,200);
  JsonNode w=get(url,admin).path("workspace");ObjectNode d=w.path("document").deepCopy();d.put("conclusion","Develop").put("simpleRiskNote","Checked scope");
  for(String risk:List.of("PENDING","BLOCKED","invalid")){d.put("simpleRisk",risk);w=save(url,w,d,admin,200);action(url,w,"SUBMIT","",admin,400);}
  d.put("simpleRisk","CLEAR");d.putArray("risks").addObject().put("id","risk1").put("type","PATENT").put("conclusion","DOUBT");
  w=save(url,w,d,admin,200);action(url,w,"SUBMIT","",admin,400);
  ((ObjectNode)d.path("risks").get(0)).put("conclusion","LICENSED").put("licenseScope","US").put("expires","2020-01-01");
  w=save(url,w,d,admin,200);action(url,w,"SUBMIT","",admin,400);
  d.putArray("risks");w=save(url,w,d,admin,200);w=action(url,w,"SUBMIT","",admin,200);
  post(url+"/action",Map.of("version",w.path("version").asLong(),"action","APPROVE","reason","Checked","selfConfirmed",false),admin,400);
  action(url,w,"APPROVE","",admin,400);w=action(url,w,"APPROVE","Confirmed self review",admin,200);
  assertThat(w.path("history").findValuesAsText("action")).contains("SUBMIT","APPROVE");
  assertThat(LaunchRules.evaluationIssues(d,false)).isNotEmpty();
 }
 @Test void longCandidateRequirementsRemainVisibleInTheSourceSnapshot()throws Exception{
  String admin=user("ADMIN"),id=UUID.randomUUID().toString(),url="/selection/workbench/"+id;
  post("/selection/workbench",Map.of("requestId",id,"type","OTHER","title","Synthetic long source","owner","Researcher","reason","Evidence"),admin,200);
  JsonNode w=get(url,admin).path("workspace");ObjectNode d=w.path("document").deepCopy();d.put("conclusion","x".repeat(2100)).put("simpleRisk","CLEAR").put("simpleRiskNote","Checked");
  d.putArray("requirements").addObject().put("id","long").put("standard","x".repeat(121));
  w=save(url,w,d,admin,200);w=action(url,w,"SUBMIT","",admin,200);action(url,w,"APPROVE","Proceed",admin,200);
  String project=get("/development/projects/candidate/"+id,admin).path("id").asText();JsonNode doc=get("/development/projects/"+project,admin).path("project").path("document");
  assertThat(doc.path("requirements")).isEmpty();assertThat(doc.path("sourceTransferNote").asText()).contains("验收要求 0/1");
  assertThat(json.readTree(doc.path("sourceSnapshot").asText()).path("workspace")).isEqualTo(d);assertThat(doc.path("goal").asText()).isEmpty();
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
