package com.jiugeng.erp.development;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={
    "app.development.storage-dir=${java.io.tmpdir}/jiugeng-erp117-tests",
    "spring.datasource.url=jdbc:h2:mem:visual-development-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CodexTaskControllerTest {
    private static final String ROOT="/api/v1/development/codex";
    private static final String PROJECTS="/api/v1/development/projects";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    private String userId, token, device, projectId;

    private static String id(){return UUID.randomUUID().toString();}
    private ObjectNode object(){return mapper.createObjectNode();}
    private JsonNode send(String path,String auth,Object payload,int expected)throws Exception {
        var request=post(path).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(payload));
        if(auth!=null)request.header("Authorization",auth);
        String body=mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse()
            .getContentAsString(StandardCharsets.UTF_8);
        return body.isBlank()?object():mapper.readTree(body);
    }
    private JsonNode bridge(Object payload,int expected)throws Exception {
        return send(ROOT+"/bridge",device,payload,expected);
    }
    private String login() throws Exception {
        String uid=id(), login="draft-"+uid.substring(0,10), password=id()+"Az9!";
        jdbc.update("""
            INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password)
            VALUES(?,?,?,?,'ADMIN','ENABLED',FALSE)
            """,uid,login,login,new BCryptPasswordEncoder().encode(password));
        jdbc.update("INSERT INTO iam_user_role(user_id,role_id) VALUES(?,'ADMIN')",uid);
        userId=uid;
        return "Bearer "+send("/api/v1/auth/login",null,Map.of("loginName",login,"password",password),200).path("token").asText();
    }
    private void pair()throws Exception {
        String challenge="JG-"+VisualDevelopment.hash(device.substring(6));
        var paired=send(ROOT+"/pair",token,Map.of("challenge",challenge),200);
        assertThat(paired.path("fingerprint").asText()).isEqualTo(challenge.substring(3,13));
    }
    private ObjectNode submission(){
        var request=object().put("projectId",projectId).put("styleId","").put("kind","analysis").put("prompt","评估改款方向");
        request.putObject("labels").put("goal","目标").put("risk","风险点");
        request.putObject("values").put("goal","保留原文").put("risk","").put("source","仅供参考");
        request.putArray("fileIds");
        return request;
    }
    @BeforeEach void prepare()throws Exception {
        token=login();
        device="Codex "+(id()+id()).replace("-","");
        projectId=send(PROJECTS,token,Map.of("title","合成开发项目","ownerId",userId,
            "market","US","requestId",id()),200).path("id").asText();
    }

    private JsonNode origins(String candidate) throws Exception {
        String body=mvc.perform(get(ROOT+"/candidate-origins/"+candidate).header("Authorization",token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return mapper.readTree(body);
    }

    @Test void opportunityAnalysisUsesOnlySelectionFieldsAndChecksThePoolVersion()throws Exception{
        String item=id().replace("-","")+"1234";
        long rev=java.time.Instant.now().getEpochSecond();
        jdbc.update("INSERT INTO oalur_pool(cache_id,kind,subject,received,payload) VALUES(?,?,?,?,?)",item+"0".repeat(28),"EXACT_WEEK","word",rev,"{\"rows\":[{\"term\":\"demo\",\"period\":\"2026-10-10\",\"searches\":9.0}]}");
        var body=submission().put("projectId","opportunity:"+item).put("revision",rev);
        send(ROOT+"/submit",token,body,400);
        body.putObject("labels").put("risk","风险");
        var values=body.putObject("values").put("risk","").put("evidence","synthetic evidence");
        send(ROOT+"/submit",token,body,409);
        var evidence=mapper.createObjectNode();
        var term=evidence.putObject("资料").putObject("term").put("term","demo").put("period","2026-10-17").put("searches",9);
        values.put("evidence",evidence.toString());
        send(ROOT+"/submit",token,body,409);
        term.put("period","2026-10-10");values.put("evidence",evidence.toString());
        String task=send(ROOT+"/submit",token,body,200).path("id").asText();
        pair();
        bridge(Map.of("operation","claim","id",task),200);
        bridge(Map.of("operation","return","id",task,"suggestions",Map.of("risk","check assumptions")),200);
        jdbc.update("UPDATE oalur_pool SET received=received+1 WHERE cache_id=?",item+"0".repeat(28));
        send(ROOT+"/resolve",token,Map.of("id",task,"apply",true,"revision",rev,"current",body.path("values"),
            "selected",Map.of("risk","check assumptions")),409);
    }
    @Test void candidateOriginRequiresAnAppliedFieldAndTheCorrespondingSave() throws Exception {
        String candidate=id(), path="/api/v1/selection/workbench";
        send(path,token,Map.of("requestId",candidate,"type","OTHER","title","Synthetic attribution","reason","Existing","owner","Synthetic"),200);
        long version=jdbc.queryForObject("SELECT version FROM launch_workspace WHERE entity_id=?",Long.class,candidate);
        var body=submission().put("projectId","candidate:"+candidate).put("styleId","").put("kind","analysis").put("revision",version);
        body.putObject("values").put("reason","Existing").put("conclusion","").put("comparison","").put("simpleRiskNote","");
        body.putObject("labels").put("reason","依据").put("conclusion","方向").put("comparison","对比").put("simpleRiskNote","风险");
        String task=send(ROOT+"/submit",token,body,200).path("id").asText();
        pair();
        bridge(Map.of("operation","claim","id",task),200);
        bridge(Map.of("operation","return","id",task,"suggestions",Map.of("reason","AI opportunity","conclusion","AI concept","comparison","Unselected","simpleRiskNote","AI risk")),200);
        send(ROOT+"/resolve",token,Map.of("id",task,"apply",true,"revision",version,"current",body.path("values"),
            "selected",Map.of("reason","AI opportunity","conclusion","Amended","simpleRiskNote","AI risk")),200);
        assertThat(origins(candidate).path("fields").isEmpty()).isTrue();
        var doc=object().put("name","Synthetic attribution").put("market","US").put("owner","Synthetic")
            .put("reason","AI opportunity").put("conclusion","Amended").put("comparison","Unselected")
            .put("simpleRiskNote","Reviewed after applying").put("codexAdopted_simpleRiskNote",task);
        mvc.perform(put(path+"/"+candidate).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsBytes(Map.of("version",version,"document",doc)))).andExpect(status().isOk());
        var source=origins(candidate);
        assertThat(source.path("version").asLong()).isEqualTo(version+1);
        assertThat(source.path("fields")).isEqualTo(object().put("reason","AI").put("conclusion","AI_EDITED").put("simpleRiskNote","AI_EDITED"));
        assertThat(source.toString()).doesNotContain(task,"Unselected","opportunity");
        doc.put("reason","New analysis").put("simpleRiskNote","");
        mvc.perform(put(path+"/"+candidate).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsBytes(Map.of("version",version+1,"document",doc)))).andExpect(status().isOk());
        assertThat(origins(candidate).path("fields")).isEqualTo(object().put("reason","REVISED").put("conclusion","AI_EDITED"));
        mvc.perform(get(ROOT+"/candidate-origins/"+candidate)).andExpect(status().isUnauthorized());
        var draft=send(path+"/"+candidate+"/draft",token,Map.of("version",version+2,"direction","Amended","transfer",Map.of("title","Synthetic transfer")),200);
        var project=mapper.readTree(mvc.perform(get(PROJECTS+"/"+draft.path("id").asText()).header("Authorization",token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        assertThat(project.at("/project/document/analysisOrigins")).isEqualTo(object().put("decision","REVISED").put("improvement","AI_EDITED"));
    }

    @Test void projectBadgesRequireActualAdoptionAndTrackManualChanges()throws Exception{
        var body=submission();
        body.withObject("/values").put("decision","").put("improvement","");
        body.withObject("/labels").put("decision","依据").put("improvement","改款");
        var job=send(ROOT+"/submit",token,body,200);
        String task=job.path("id").asText();
        long revision=job.path("revision").asLong();
        pair();
        bridge(Map.of("operation","claim","id",task),200);
        bridge(Map.of("operation","return","id",task,"suggestions",Map.of("decision","proposal","risk","original","improvement","unselected")),200);
        send(ROOT+"/resolve",token,Map.of("id",task,"apply",true,"revision",revision,"current",body.path("values"),
            "selected",Map.of("decision","proposal","risk","adjusted")),200);
        String commands=PROJECTS+"/"+projectId+"/commands";
        var data=object().put("decision","proposal").put("risk","adjusted").put("improvement","unselected")
            .put("codexAdopted_decision",task).put("codexAdopted_risk",task).put("codexAdopted_improvement",task).put("proof","human");
        var saved=send(commands,token,Map.of("requestId",id(),"revision",revision,"action","SAVE_ANALYSIS","data",data),200);
        assertThat(saved.at("/project/document/analysisOrigins")).isEqualTo(object().put("decision","AI").put("risk","AI_EDITED"));
        data.put("decision","edited").put("risk","");
        var edited=send(commands,token,Map.of("requestId",id(),"revision",revision+1,"action","SAVE_ANALYSIS","data",data),200);
        assertThat(edited.at("/project/document/analysisOrigins")).isEqualTo(object().put("decision","REVISED"));
    }

    @Test void optionalAdAdviceSurvivesFinalizationAndAnUnmarkedSketchIsNotADimensionedPlan(){
        var data=object().put("mainId","main").put("checked",true);
        data.putArray("fileIds").add("main");
        var fields=data.putObject("fields");
        for(String key:java.util.List.of("title","bullets","description","keywords","intro","ad","aplus"))fields.put(key,"text");
        assertThat(ProductLibrary.listing(data,true).path("complete").asBoolean()).isTrue();
        fields.put("adAdvice","segment").put("ad","video");
        var output=ProductLibrary.listing(data,true).path("fields");
        assertThat(output.path("adAdvice").asText()).isEqualTo("segment");
        assertThat(output.path("ad").asText()).isEqualTo("video");
        var design=object();design.putArray("previewIds").add("sketch");
        design.putArray("dimensionIds");
        assertThat(StyleDesigns.dimensions(design,"style")).isEmpty();
    }

    @Test void candidateTaskLeavesApprovalAndCandidateDataUntouched()throws Exception {
        String candidate=id();
        send("/api/v1/selection/workbench",token,Map.of("requestId",candidate,"type","OTHER","title","Synthetic opportunity","reason","","owner","Synthetic"),200);
        long version=jdbc.queryForObject("SELECT version FROM launch_workspace WHERE entity_id=?",Long.class,candidate);
        var body=submission().put("projectId","candidate:"+candidate).put("styleId","").put("kind","analysis");
        send(ROOT+"/submit",token,body,409);
        body.put("revision",version);
        body.putObject("values").put("reason","").put("simpleRisk","PENDING");
        body.putObject("labels").put("simpleRisk","审核结论");
        send(ROOT+"/submit",token,body,400);
        body.putObject("labels").put("reason","机会依据");
        String photo=id();
        var original=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(1000,500,java.awt.image.BufferedImage.TYPE_INT_ARGB),"png",original);
        jdbc.update("INSERT INTO launch_attachment(id,kind,entity_id,file_name,media_type,file_data,byte_size,actor_id) VALUES(?,'CANDIDATE',?,'example.png','image/png',?,?,?)",
            photo,candidate,original.toByteArray(),original.size(),userId);
        String path="/api/v1/selection/workbench/"+candidate+"/pictures/"+photo;
        var response=mvc.perform(get(path).header("Authorization",token)).andExpect(status().isOk()).andReturn().getResponse();
        String tag=response.getHeader("ETag");
        assertThat(tag).isNotBlank();
        assertThat(response.getHeader("Cache-Control")).contains("private","no-cache");
        assertThat(response.getHeaders("Vary")).contains("Authorization");
        assertThat(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(response.getContentAsByteArray())).getWidth()).isEqualTo(800);
        mvc.perform(get(path).header("Authorization",token).header("If-None-Match",tag)).andExpect(status().isNotModified());
        mvc.perform(get(path).header("If-None-Match",tag)).andExpect(status().isUnauthorized());
        mvc.perform(get(path.replace(candidate,id())).header("Authorization",token).header("If-None-Match",tag))
            .andExpect(status().isNotFound());
        body.withArray("fileIds").add(photo);
        String task=send(ROOT+"/submit",token,body,200).path("id").asText();
        pair();
        bridge(Map.of("operation","claim","id",task),200);
        bridge(Map.of("operation","preview","id",task,"fileId",id()),400);
        var image=bridge(Map.of("operation","preview","id",task,"fileId",photo),200);
        assertThat(image.path("mimeType").asText()).isEqualTo("image/jpeg");
        var decoded=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(java.util.Base64.getDecoder().decode(image.path("data").asText())));
        assertThat(decoded.getWidth()).isEqualTo(800);
        assertThat(decoded.getHeight()).isEqualTo(400);
        bridge(Map.of("operation","return","id",task,"suggestions",Map.of("simpleRisk","CLEAR")),400);
        bridge(Map.of("operation","return","id",task,"suggestions",Map.of("reason","Synthetic draft")),200);
        assertThat(jdbc.queryForObject("SELECT version FROM launch_workspace WHERE entity_id=?",Long.class,candidate)).isEqualTo(version);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_project WHERE candidate_id=?",Integer.class,candidate)).isZero();
    }

    @Test void onlyOwnManuallyClaimedTasksReturnToEditableDraft()throws Exception {
        var list=Map.of("operation","list");
        bridge(list,401);
        send(ROOT+"/bridge",token,list,401);
        send(ROOT+"/pair",token,Map.of("challenge","invalid"),400);
        pair();
        mvc.perform(get(PROJECTS).header("Authorization",device)).andExpect(status().isUnauthorized());
        var body=submission();
        String task=send(ROOT+"/submit",token,body,200).path("id").asText();
        assertThat(send(ROOT+"/submit",token,body,200).path("id").asText()).isEqualTo(task);
        send(ROOT+"/submit",token,body.deepCopy().put("prompt","另一个要求"),409);
        var summary=mvc.perform(get(ROOT+"/tasks").param("projectId",projectId).header("Authorization",token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(summary).contains("QUEUED","analysis").doesNotContain("source","answer","prompt",task);
        mvc.perform(get(ROOT+"/tasks").param("projectId",projectId).header("Authorization",device)).andExpect(status().isUnauthorized());
        var queue=bridge(list,200);
        assertThat(queue).hasSize(1);
        assertThat(queue.get(0).has("source")).isFalse();
        var claim=Map.of("operation","claim","id",task);
        var answer=Map.of("operation","return","id",task,"suggestions",Map.of("goal","新版","risk","待核实"));
        bridge(answer,409);
        assertThat(bridge(claim,200).path("source").path("values")).isEqualTo(body.path("values"));
        bridge(claim,200);
        bridge(Map.of("operation","preview","id",task,"fileId",id()),400);
        bridge(Map.of("operation","return","id",task,"suggestions",Map.of("source","不能覆盖参考信息")),400);
        bridge(answer,200);
        bridge(answer,200);
        bridge(Map.of("operation","return","id",task,"suggestions",Map.of("goal","不能覆盖")),409);
        var selected=Map.of("goal","人工编辑后的新版");
        send(ROOT+"/resolve",token,Map.of("id",task,"apply",true,"current",object(),"selected",selected),409);
        send(ROOT+"/resolve",token,Map.of("id",task,"apply",true,"current",body.path("values"),"selected",Map.of("source","无效")),400);
        var approved=send(ROOT+"/resolve",token,Map.of("id",task,"apply",true,
            "current",body.path("values"),"selected",selected),200);
        assertThat(approved).isEqualTo(mapper.<JsonNode>valueToTree(selected));
        assertThat(jdbc.queryForObject("SELECT state FROM development_codex_task WHERE id=?",String.class,task)).isEqualTo("APPLIED");
        assertThat(jdbc.queryForObject("SELECT revision FROM development_project WHERE id=?",Long.class,projectId)).isEqualTo(1L);
        assertThat(bridge(list,200).isEmpty()).isTrue();
        send(ROOT+"/resolve",token,Map.of("id",task,"apply",false),409);
        mvc.perform(post("/api/v1/auth/logout").header("Authorization",token)).andExpect(status().is2xxSuccessful());
        bridge(list,401);
    }

    @Test void scopeAndDeviceIsolationSurviveRevocationAndRePairing()throws Exception {
        pair();
        send(ROOT+"/submit",token,submission().put("styleId","missing-style").put("kind","design"),400);
        var invalidFile=submission();
        invalidFile.withArray("fileIds").add("invalid");
        send(ROOT+"/submit",token,invalidFile,400);
        String task=send(ROOT+"/submit",token,submission(),200).path("id").asText();
        var claim=Map.of("operation","claim","id",task);
        bridge(claim,200);
        var oldToken=token;
        var oldDevice=device;
        token=login();
        send(ROOT+"/resolve",token,Map.of("id",task,"apply",false),404);
        device="Codex "+(id()+id()).replace("-","");
        pair();
        assertThat(bridge(Map.of("operation","list"),200).isEmpty()).isTrue();
        bridge(claim,404);
        mvc.perform(delete(ROOT+"/pair").header("Authorization",token)).andExpect(status().isOk());
        bridge(claim,401);
        token=oldToken;
        pair();
        bridge(claim,409);
        send(ROOT+"/bridge",oldDevice,claim,401);
        send(ROOT+"/resolve",token,Map.of("id",task,"apply",false),200);
        assertThat(send(ROOT+"/submit",token,submission(),200).path("id").asText()).isNotEqualTo(task);
    }

    @Test void oldSkuSupportsOnlyItsOwnListingAndNoProjectAttachments()throws Exception {
        String product=id(),sku=id();
        jdbc.update("""
            INSERT INTO product(id,product_code,product_code_normalized,name_zh,product_name,status,created_by,updated_by)
            VALUES(?,?,?,?,?,'ACTIVE','test','test')
            """,product,product,product,"合成产品","合成产品");
        jdbc.update("""
            INSERT INTO product_variant(id,product_id,sku_code,sku_code_normalized,variant_name,status,attribute_signature)
            VALUES(?,?,?,?,?,'ACTIVE',?)
            """,sku,product,sku,sku,"合成款式",sku);
        var input=submission().put("projectId","sku:"+product).put("styleId",sku);
        send(ROOT+"/submit",token,input,400);
        input.put("kind","listing");
        send(ROOT+"/submit",token,input,409);
        input.put("revision",0);
        send(ROOT+"/submit",token,input.deepCopy().put("styleId",id()),404);
        var attached=input.deepCopy();
        attached.withArray("fileIds").add(id());
        send(ROOT+"/submit",token,attached,400);
        pair();
        var task=send(ROOT+"/submit",token,input,200);
        assertThat(task.path("revision").asLong(-1)).isZero();
        String first=task.path("id").asText();
        jdbc.update("INSERT INTO product_library(product_id,revision,document_json) VALUES(?,1,'{}')",product);
        bridge(Map.of("operation","claim","id",first),409);
        send(ROOT+"/resolve",token,Map.of("id",first,"apply",false),200);
        send(ROOT+"/submit",token,input,409);
        String second=send(ROOT+"/submit",token,input.put("revision",1),200).path("id").asText();
        bridge(Map.of("operation","claim","id",second),200);
        jdbc.update("UPDATE product_library SET revision=2 WHERE product_id=?",product);
        bridge(Map.of("operation","return","id",second,"suggestions",Map.of("goal","旧建议")),409);
        send(ROOT+"/resolve",token,Map.of("id",second,"apply",false),200);
        String third=send(ROOT+"/submit",token,input.put("revision",2),200).path("id").asText();
        bridge(Map.of("operation","claim","id",third),200);
        var result=Map.of("goal","建议文案");
        bridge(Map.of("operation","return","id",third,"suggestions",result),200);
        var apply=object().put("id",third).put("apply",true).put("revision",1);
        apply.set("current",input.path("values"));
        apply.set("selected",mapper.valueToTree(result));
        send(ROOT+"/resolve",token,apply,409);
        jdbc.update("UPDATE product_library SET revision=3 WHERE product_id=?",product);
        String state=mvc.perform(get(ROOT+"/current").header("Authorization",token)
            .param("projectId","sku:"+product).param("styleId",sku).param("kind","listing"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(mapper.readTree(state).path("stale").asBoolean()).isTrue();
        send(ROOT+"/resolve",token,apply.put("revision",3),409);
        send(ROOT+"/resolve",token,Map.of("id",third,"apply",false),200);
        String last=send(ROOT+"/submit",token,input.put("revision",3),200).path("id").asText();
        bridge(Map.of("operation","claim","id",last),200);
        bridge(Map.of("operation","return","id",last,"suggestions",result),200);
        send(ROOT+"/resolve",token,apply.put("id",last),200);
        assertThat(jdbc.queryForObject("SELECT revision FROM product_library WHERE product_id=?",Long.class,product)).isEqualTo(3L);
    }
}
