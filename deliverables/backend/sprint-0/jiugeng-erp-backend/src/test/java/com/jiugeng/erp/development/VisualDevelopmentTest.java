package com.jiugeng.erp.development;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"app.development.storage-dir=${java.io.tmpdir}/jiugeng-erp117-tests","spring.datasource.url=jdbc:h2:mem:visual-development-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"}) @AutoConfigureMockMvc @ActiveProfiles("test")
class VisualDevelopmentTest {
 @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired JdbcTemplate jdbc;@Autowired VisualDevelopment work;
 String token,userId;static final String BASE="/api/v1/development/projects";
 @BeforeEach void setup()throws Exception{userId=UUID.randomUUID().toString();String login="visual-"+userId.substring(0,8),password="Synthetic-Visual-2026";jdbc.update("INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password) VALUES(?,?,?,?,'ADMIN','ENABLED',FALSE)",userId,login,login,new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(password));jdbc.update("INSERT INTO iam_user_role(user_id,role_id) VALUES(?,'ADMIN')",userId);token="Bearer "+json.readTree(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("loginName",login,"password",password)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("token").asText();}
 ObjectNode object(){return json.createObjectNode();}
 String create()throws Exception{return json.readTree(mvc.perform(post(BASE).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(object().put("title","合成开发项目").put("ownerId",userId).put("market","US").put("requestId",UUID.randomUUID().toString()).toString())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("id").asText();}
 JsonNode getProject(String id)throws Exception{return json.readTree(mvc.perform(get(BASE+"/"+id).header("Authorization",token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
 ObjectNode command(String id,String action,ObjectNode data)throws Exception{return object().put("requestId",UUID.randomUUID().toString()).put("revision",getProject(id).path("project").path("revision").asLong()).put("action",action).set("data",data);}
 JsonNode send(String id,ObjectNode command,int status)throws Exception {var response=mvc.perform(post(BASE+"/"+id+"/commands").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(command.toString())).andExpect(status().is(status)).andReturn().getResponse();return json.readTree(response.getContentAsString());}
 @Test void candidateMarketEvidenceFollowsTheChosenSalesValue(){
  var snapshot=object();
  var draft=snapshot.putObject("workspace").put("salesValue","0").put("salesSource","候选池 · 人工录入近月购买")
      .put("salesMissingReason","暂无记录").put("ratingCount","0").put("rating","4.3").put("referencePrice","27.99 USD").put("rank","#60 in Example");
  snapshot.putObject("observation").put("salesValue","100+").put("salesSource","监控来源").put("salesPeriod","采集周期")
      .put("ratingCount",20).put("rating",5).put("price",33).put("rank","#20");
  var doc=object();
  CandidateIntake.draft(doc,snapshot);
  var analysis=doc.path("analysis");
  assertThat(analysis.path("monthlySales").asText()).isEqualTo("0");
  assertThat(analysis.path("price").asText()).isEqualTo("27.99 USD");
  assertThat(analysis.path("rating").asText()).isEqualTo("4.3");
  assertThat(analysis.path("marketEvidence").asText()).contains("候选池 · 人工录入近月购买","评分数 0","#60 in Example")
      .doesNotContain("监控来源","采集周期","暂无记录");
  draft.remove("salesValue");
  CandidateIntake.draft(doc,snapshot);
  assertThat(doc.at("/analysis/monthlySales").asText()).isEqualTo("100+");
  assertThat(doc.at("/analysis/marketEvidence").asText()).contains("监控来源","采集周期").doesNotContain("人工录入","暂无记录");
 }
 @Test void pausingAssessmentPersistsEvidenceAndResumesTheSameDraft()throws Exception{
  String id=create();
  var body=object().put("marketEvidence","有待核查的合成依据").put("pause",true);
  var paused=send(id,command(id,"SAVE_ANALYSIS",body),200);
  assertThat(paused.at("/project/state").asText()).isEqualTo("PAUSED");
  assertThat(paused.at("/project/document/analysis/marketEvidence").asText()).isEqualTo("有待核查的合成依据");
  assertThat(send(id,command(id,"RESUME",object()),200).at("/project/state").asText()).isEqualTo("DRAFT");
 }
 @Test void createAndCommandsAreIdempotentAndNoopDoesNotAudit()throws Exception{
  String id=create();for(String sort:List.of("updated","due"))mvc.perform(get(BASE).param("sort",sort).header("Authorization",token)).andExpect(status().isOk());mvc.perform(get(BASE).param("state","PENDING").header("Authorization",token)).andExpect(status().isOk());var start=command(id,"START",object());send(id,start,200);send(id,start,200);assertThat(getProject(id).path("project").path("revision").asLong()).isEqualTo(2);
  var reused=start.deepCopy();reused.put("action","PAUSE");send(id,reused,400);
  var stale=command(id,"SAVE_PROJECT",object());stale.put("revision",1);send(id,stale,409);
  var details=getProject(id);ObjectNode d=(ObjectNode)details.path("project").path("document").deepCopy();d.put("title","合成开发项目").put("ownerId",userId);send(id,command(id,"SAVE_PROJECT",d),200);assertThat(getProject(id).path("project").path("revision").asLong()).isEqualTo(2);
  send(id,command(id,"COMPLETE",object()),400);
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"DRAFT","ACTIVE","PAUSED","TERMINATED"})
 void deletesAcrossStatesAndRetriesOnlyTheOriginalRequest(String state)throws Exception{
  String id=create();if(!state.equals("DRAFT"))send(id,command(id,"START",object()),200);
  if(state.equals("PAUSED"))send(id,command(id,"PAUSE",object().put("reason","合成暂停")),200);
  if(state.equals("TERMINATED"))send(id,command(id,"TERMINATE",object().put("reason","合成终止")),200);
  ObjectNode deletion=command(id,"DELETE",object());long revision=deletion.path("revision").asLong();
  assertThat(send(id,deletion,200).path("deleted").asBoolean()).isTrue();
  assertThat(send(id,deletion,200).path("deleted").asBoolean()).isTrue();
  assertThat(jdbc.queryForObject("SELECT revision FROM development_project WHERE id=?",Long.class,id)).isEqualTo(revision+1);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_record WHERE project_id=? AND kind='HISTORY' AND document_json LIKE '%删除项目%'",Long.class,id)).isEqualTo(1);
  mvc.perform(get(BASE+"/"+id).header("Authorization",token)).andExpect(status().isGone());
  mvc.perform(get(BASE).param("owner",userId).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
  send(id,deletion.deepCopy().put("requestId",UUID.randomUUID().toString()),410);
  send(id,deletion.deepCopy().put("revision",revision+1),400);
  String other=create();send(other,deletion,400);
  setup();send(id,deletion,400); // Another authorized actor cannot reuse this receipt.
 }
 @Test void rejectsStaleDeletionWithoutRemovingUpdatedProject()throws Exception{
  String id=create();ObjectNode stale=command(id,"DELETE",object());send(id,command(id,"START",object()),200);
  send(id,stale,409);assertThat(getProject(id).path("project").path("state").asText()).isEqualTo("ACTIVE");
  mvc.perform(post(BASE+"/"+id+"/commands").contentType(MediaType.APPLICATION_JSON).content(stale.toString())).andExpect(status().isUnauthorized());
 }
 @Test void fileUploadResumeIsolationAndImmutableDesign()throws Exception{
  String id=create(),other=create(),fid=UUID.randomUUID().toString();var image=new java.awt.image.BufferedImage(32,24,java.awt.image.BufferedImage.TYPE_INT_RGB);var bytes=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(image,"png",bytes);byte[] data=bytes.toByteArray();
  var upload=object().put("id",fid).put("name","synthetic.png").put("size",data.length).put("category","DESIGN").put("styleId","");
  mvc.perform(post(BASE+"/"+id+"/uploads").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(upload.toString())).andExpect(status().isOk());
  for(int i=0;i<2;i++)mvc.perform(put(BASE+"/"+id+"/uploads/"+fid).param("offset","0").header("Authorization",token).contentType(MediaType.APPLICATION_OCTET_STREAM).content(data)).andExpect(status().isOk());
  mvc.perform(post(BASE+"/"+id+"/uploads/"+fid+"/complete").header("Authorization",token)).andExpect(status().isOk());
  mvc.perform(get(BASE+"/"+other+"/files/"+fid+"/thumbnail").header("Authorization",token)).andExpect(status().isNotFound());
  mvc.perform(get(BASE+"/"+id+"/files/"+fid+"/thumbnail")).andExpect(status().isUnauthorized());
  String thumbUrl=BASE+"/"+id+"/files/"+fid+"/thumbnail";
  var response=mvc.perform(get(thumbUrl).header("Authorization",token)).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg")).andReturn().getResponse();
  String etag=response.getHeader("ETag");
  assertThat(etag).isNotBlank();
  assertThat(response.getHeader("Cache-Control")).contains("private","no-cache");
  mvc.perform(get(thumbUrl).header("Authorization",token).header("If-None-Match",etag)).andExpect(status().isNotModified());
  mvc.perform(get(thumbUrl.replace(id,other)).header("Authorization",token).header("If-None-Match",etag)).andExpect(status().isNotFound());
  ObjectNode d=object().put("name","测试方案").put("noSourceReason","标准现货结构");d.putArray("previewIds").add(fid);d.putArray("sourceIds");d.putArray("requirements").addObject().put("id","requirement-1").put("name","外观符合方案");
  var saved=send(id,command(id,"SAVE_DESIGN",d),200);String designId=records(saved,"DESIGN").get(0).path("id").asText();
  send(id,command(id,"SUBMIT_DESIGN",object().put("id",designId)),200);send(id,command(id,"CONFIRM_DESIGN",object().put("id",designId)),200);
  send(id,command(id,"WITHDRAW_DESIGN",object().put("id",designId)),400);
  mvc.perform(put(BASE+"/"+id+"/files/"+fid).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(object().put("requestId",UUID.randomUUID().toString()).put("revision",getProject(id).path("project").path("revision").asLong()).put("remove",true).toString())).andExpect(status().isBadRequest());
  var second=send(id,command(id,"SAVE_DESIGN",d),200);assertThat(records(second,"DESIGN")).hasSize(2);assertThat(second.path("readiness").toString()).contains("未完成的设计版本");
  send(id,command(id,"DELETE",object()),200);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_record WHERE project_id=? AND kind='DESIGN'",Long.class,id)).isEqualTo(2);
  assertThat(jdbc.queryForObject("SELECT state FROM development_file WHERE id=?",String.class,fid)).isEqualTo("READY");
  mvc.perform(get(BASE+"/"+id+"/files/"+fid+"/download").header("Authorization",token)).andExpect(status().isGone());
 }
 @Test void blocksForeignReferencesAndMissingSampleEvidence()throws Exception{
  String id=create();ObjectNode design=object().put("name","草稿");design.putArray("previewIds").add(UUID.randomUUID().toString());send(id,command(id,"SAVE_DESIGN",design),400);
  ObjectNode invalid=object().put("title","无负责人").put("ownerId",UUID.randomUUID().toString());send(id,command(id,"SAVE_PROJECT",invalid),400);
  send(id,command(id,"SAVE_SAMPLE",object().put("supplier","供应商")),400);
  send(id,command(id,"PAUSE",object().put("reason","暂缓")),200);send(id,command(id,"SAVE_PROJECT",invalid),400);send(id,command(id,"RESUME",object()),200);
  mvc.perform(post("/api/v1/development/workbench").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isGone());
 }
 @Test void acceptsEachStyleThenFreezesHandoverAndExports()throws Exception{
  String id=create(),fid=UUID.randomUUID().toString();var image=new java.awt.image.BufferedImage(24,24,java.awt.image.BufferedImage.TYPE_INT_RGB);var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(image,"png",out);byte[] bytes=out.toByteArray();
  mvc.perform(post(BASE+"/"+id+"/uploads").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(object().put("id",fid).put("name","evidence.png").put("size",bytes.length).put("category","SAMPLE").put("styleId","").toString())).andExpect(status().isOk());
  mvc.perform(put(BASE+"/"+id+"/uploads/"+fid).param("offset","0").header("Authorization",token).contentType(MediaType.APPLICATION_OCTET_STREAM).content(bytes)).andExpect(status().isOk());
  mvc.perform(post(BASE+"/"+id+"/uploads/"+fid+"/complete").header("Authorization",token)).andExpect(status().isOk());
  String style=getProject(id).path("project").path("document").path("styles").get(0).path("id").asText();
  ObjectNode design=object().put("name","已验证设计").put("noSourceReason","标准现货规格");design.putArray("previewIds").add(fid);design.putArray("sourceIds");design.putArray("requirements").addObject().put("id","requirement-1").put("name","外观符合方案");
  var saved=send(id,command(id,"SAVE_DESIGN",design),200);String version=records(saved,"DESIGN").get(0).path("id").asText();send(id,command(id,"SUBMIT_DESIGN",object().put("id",version)),200);send(id,command(id,"CONFIRM_DESIGN",object().put("id",version)),200);
  ObjectNode result=object().put("styleId",style).put("conclusion","PASS").put("evidence","规格、外观与功能均符合要求").put("final",true);result.putArray("photoIds").add(fid);result.putArray("checks").addObject().put("requirementId","requirement-1").put("result","PASS").put("note","实物核验");
  ObjectNode sample=object().put("supplier","合成供应商").put("status","RECEIVED").put("receivedDate","2026-11-29");sample.putArray("results").add(result);
  var sampled=send(id,command(id,"SAVE_SAMPLE",sample),200);String round=records(sampled,"SAMPLE").get(0).path("id").asText();ObjectNode review=object().put("id",round);review.putArray("results").add(result);var missing=review.deepCopy();((ObjectNode)missing.path("results").get(0)).remove("checks");send(id,command(id,"REVIEW_SAMPLE",missing),400);var failed=review.deepCopy();((ObjectNode)failed.path("results").get(0).path("checks").get(0)).put("result","FAIL");send(id,command(id,"REVIEW_SAMPLE",failed),400);var accepted=send(id,command(id,"REVIEW_SAMPLE",review),200);assertThat(accepted.path("readiness").size()).isZero();assertThat(accepted.path("project").path("stage").asText()).isEqualTo("HANDOVER");
  send(id,command(id,"REVIEW_SAMPLE",review),400);
  String product=UUID.randomUUID().toString(),sku=UUID.randomUUID().toString();jdbc.update("INSERT INTO product(id,product_code,product_code_normalized,name_zh,product_name,status,created_by,updated_by) VALUES(?,?,?,?,?,'ACTIVE','test','test')",product,product,product,"合成产品","合成产品");jdbc.update("INSERT INTO product_variant(id,product_id,sku_code,sku_code_normalized,variant_name,status,attribute_signature) VALUES(?,?,?,?,?,'ACTIVE',?)",sku,product,sku,sku,"合成款式",sku);
  ObjectNode handover=object().put("receiverId",userId).put("productId",product);handover.putArray("mappings").addObject().put("styleId",style).put("skuId",sku);var complete=command(id,"COMPLETE",handover);var completed=send(id,complete,200);send(id,complete,200);assertThat(records(completed,"HANDOVER")).hasSize(1);send(id,command(id,"SAVE_DESIGN",design),400);
  String job=json.readTree(mvc.perform(post(BASE+"/"+id+"/exports").header("Authorization",token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("id").asText();
  for(int i=0;i<40;i++){Thread.sleep(250);var state=json.readTree(mvc.perform(get(BASE+"/"+id+"/exports/"+job).header("Authorization",token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("state").asText();if(!state.equals("QUEUED")){assertThat(state).isEqualTo("READY");break;}}
  byte[] zip=mvc.perform(get(BASE+"/"+id+"/exports/"+job+"/download").header("Authorization",token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();try(var input=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))){List<String> names=new ArrayList<>();java.util.zip.ZipEntry entry;while((entry=input.getNextEntry())!=null)names.add(entry.getName());assertThat(names).contains("交接摘要.pdf","交接资料.json");assertThat(names.stream().anyMatch(n->n.endsWith("evidence.png"))).isTrue();}
  String snapshot=jdbc.queryForObject("SELECT document_json FROM development_record WHERE project_id=? AND kind='HANDOVER'",String.class,id);
  var deletion=command(id,"DELETE",object());send(id,deletion,200);send(id,deletion,200);
  assertThat(jdbc.queryForObject("SELECT document_json FROM development_record WHERE project_id=? AND kind='HANDOVER'",String.class,id)).isEqualTo(snapshot);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_record WHERE project_id=? AND kind='SAMPLE'",Long.class,id)).isEqualTo(1);
  assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product_variant WHERE id=? AND product_id=?",Long.class,sku,product)).isEqualTo(1);
  assertThat(jdbc.queryForObject("SELECT state FROM development_file WHERE id=?",String.class,fid)).isEqualTo("READY");
  mvc.perform(get(BASE+"/"+id+"/exports/"+job+"/download").header("Authorization",token)).andExpect(status().isGone());
 }
 List<JsonNode> records(JsonNode detail,String kind){List<JsonNode> result=new ArrayList<>();detail.path("records").forEach(e->{if(e.path("kind").asText().equals(kind))result.add(e);});return result;}

 @Test void projectCreationStoresInitialSourceAndStylesTogetherAndRejectsDuplicateIds()throws Exception{
  var d=object().put("title","测试创意").put("ownerId",userId).put("requestId",UUID.randomUUID().toString())
          .put("sourceKind","IDEA").put("sourceUrl","https://example.com/product")
          .put("idea","改进收纳结构").put("target","方便折叠");
  var styles=d.putArray("styles");
  styles.addObject().put("id","a").put("name","黑色").put("width",120);
  styles.addObject().put("id","b").put("name","灰色").put("width",150);
  var response=mvc.perform(post(BASE).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
          .content(d.toString())).andExpect(status().isOk()).andReturn().getResponse();
  String id=json.readTree(response.getContentAsByteArray()).path("id").asText();
  var doc=getProject(id).at("/project/document");
  for(String key:List.of("sourceKind","sourceUrl","idea","target","styles"))assertThat(doc.path(key)).isEqualTo(d.path(key));
  d.put("requestId",UUID.randomUUID().toString());
  styles.addObject().put("id","b").put("name","重复款式");
  mvc.perform(post(BASE).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
          .content(d.toString())).andExpect(status().isBadRequest());
 }
}
