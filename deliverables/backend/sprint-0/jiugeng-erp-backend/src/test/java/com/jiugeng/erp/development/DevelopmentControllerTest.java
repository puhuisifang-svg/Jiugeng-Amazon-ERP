package com.jiugeng.erp.development;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class DevelopmentControllerTest {
    @Autowired DevelopmentWorklist worklist; @Autowired MockMvc mvc; @Autowired ObjectMapper json; @Autowired JdbcTemplate jdbc;
    String admin, selector, productUser;
    @BeforeEach void setup() throws Exception {
        jdbc.update("DELETE FROM product_development");
        jdbc.update("DELETE FROM watch_new_product_event");
        jdbc.update("DELETE FROM selection_candidate_evidence"); jdbc.update("DELETE FROM selection_candidate_note");
        jdbc.update("DELETE FROM selection_candidate_tag"); jdbc.update("DELETE FROM selection_candidate");
        admin=user("ADMIN"); selector=user("SELECTION"); productUser=user("PRODUCT_MATERIAL");
    }

    @Test void retiredRoutesCannotCreateOrModifyLegacyRows() throws Exception {
        for(String root:java.util.List.of("/api/v1/product-development","/api/v1/development/workbench")){
            mvc.perform(get(root).header("Authorization",admin)).andExpect(status().isGone());
            mvc.perform(post(root).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isGone());
            mvc.perform(put(root+"/old").header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isGone());
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product_development",Long.class)).isZero();
    }
    @Test void confirmedTransferCreatesOneDraftAndDeletionAllowsAnotherTransfer() throws Exception {
        String candidate=candidate();transfer(candidate);
        String id=jdbc.queryForObject("SELECT development_project_id FROM selection_candidate WHERE id=?",String.class,candidate);
        assertThat(id).isNotEqualTo(candidate);
        mvc.perform(get("/api/v1/development/projects/"+id).header("Authorization",productUser)).andExpect(status().isOk()).andExpect(jsonPath("$.project.state").value("DRAFT"));
        assertThat(worklist.pending().items()).extracting(DevelopmentWorklist.Item::id).contains(id);
        mvc.perform(post("/api/v1/development/projects/"+id+"/commands").header("Authorization",selector).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("requestId",UUID.randomUUID().toString(),"revision",1,"action","DELETE","data",Map.of())))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/development/projects/"+id+"/commands").header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("requestId",UUID.randomUUID().toString(),"revision",1,"action","START","data",Map.of())))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/development/projects/"+id+"/commands").header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("requestId",UUID.randomUUID().toString(),"revision",2,"action","DELETE","data",Map.of())))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT development_project_id FROM selection_candidate WHERE id=?",String.class,candidate)).isNull();
        assertThat(jdbc.queryForObject("SELECT status FROM selection_candidate WHERE id=?",String.class,candidate)).isEqualTo("NEW");
        assertThat(worklist.pending().items()).extracting(DevelopmentWorklist.Item::id).doesNotContain(id);
        String next=null;for(int i=0;i<2;i++){
            String current=transfer(candidate);
            if(next!=null)assertThat(current).isEqualTo(next);next=current;
        }
        assertThat(next).isNotBlank().isNotEqualTo(id);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM development_project WHERE candidate_id=? AND deleted_at IS NULL",Long.class,candidate)).isEqualTo(1);
    }

    private String candidate()throws Exception {
        String body=mvc.perform(post("/api/v1/selection/candidates").header("Authorization",selector).contentType(MediaType.APPLICATION_JSON)
            .content("{\"asinOrUrl\":\"B0DEV33001\",\"title\":\"开发测试\",\"score\":82}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id=json.readTree(body).path("id").asText();
        return id;
    }
    private String transfer(String id)throws Exception {
        var url="/api/v1/selection/workbench/"+id;
        var version=jdbc.queryForObject("SELECT version FROM launch_workspace WHERE kind='CANDIDATE' AND entity_id=?",Long.class,id);
        var data=Map.of("version",version,"transfer",Map.of("title","Synthetic development"));
        return json.readTree(mvc.perform(post(url+"/draft").header("Authorization",admin).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(data))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("id").asText();
    }
    private String user(String role)throws Exception {
        String id=UUID.randomUUID().toString(),name="dev-"+id.substring(0,8),password="Development-Test-42";
        jdbc.update("INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password) VALUES (?,?,?,?,?,'ENABLED',FALSE)",id,name,name,new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(password),role);jdbc.update("INSERT INTO iam_user_role(user_id,role_id) SELECT id,role FROM iam_user WHERE id=?",id);
        String body=mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("loginName",name,"password",password)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer "+json.readTree(body).path("token").asText();
    }
}
