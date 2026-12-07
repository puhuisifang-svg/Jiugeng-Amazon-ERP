package com.jiugeng.erp.customer;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class ReplenishmentControllerTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper mapper;@Autowired JdbcTemplate jdbc;
    static final String BASE="/api/v1/fba/replenishment-plans";
    @Test void savesComputesRetainsSnapshotAndIdempotencyWithoutDuplicateAudits()throws Exception{
        String token=login("ADMIN"),cp=fixture();var input=input(cp);var plan=body(save(token,input,"once").andExpect(status().isOk()));String id=plan.path("id").asText();
        assertThat(plan.at("/details/items/0/quantity").asLong()).isEqualTo(400);
        mvc.perform(get(BASE+"/"+id+"/history?page=1&size=1").header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].afterValue.备货月数").value(6));
        save(token,input,"once").andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        input.put("version",0);update(token,id,input).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE resource_id=?",Integer.class,id)).isEqualTo(1);
        jdbc.update("UPDATE customer_product SET product_name='改名',status='DISABLED' WHERE id=?",cp);
        mvc.perform(get(BASE+"/"+id).header("Authorization",token)).andExpect(jsonPath("$.details.items[0].product.name").value("合成商品"));
        input.put("name","新批次");update(token,id,input).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        save(token,input,"copy").andExpect(status().isBadRequest());
        input.put("name","过时修改");update(token,id,input).andExpect(status().isConflict());
        mvc.perform(delete(BASE+"/"+id+"?version=0").header("Authorization",token)).andExpect(status().isConflict());
        mvc.perform(delete(BASE+"/"+id+"?version=1").header("Authorization",token)).andExpect(status().isNoContent());
        mvc.perform(get(BASE+"/"+id).header("Authorization",token)).andExpect(status().isNotFound());
    }
    @Test void rejectsMissingNegativeDuplicateMixedCustomerAndFractionalValues()throws Exception{
        String token=login("ADMIN"),cp=fixture();var input=input(cp);var line=line(cp);
        line.remove("fbaStock");input.put("items",List.of(line));save(token,input,"missing").andExpect(status().isBadRequest());
        line.put("fbaStock",-1);save(token,input,"negative").andExpect(status().isBadRequest());
        line.put("fbaStock",0.5);save(token,input,"fraction").andExpect(status().isBadRequest());
        line.put("fbaStock",0);input.put("months",1.5);save(token,input,"fraction-month").andExpect(status().isBadRequest());input.put("months",6);
        input.put("items",List.of(line,line));save(token,input,"duplicate").andExpect(status().isBadRequest());
        input.put("items",List.of(line(fixture())));save(token,input,"mixed").andExpect(status().isBadRequest());
    }
    @Test void permissionsAreEnforcedAndExportUsesSavedAmountsAsNumericCells()throws Exception{
        String reader=login("SELECTION"),admin=login("ADMIN"),cp=fixture();
        mvc.perform(get(BASE).header("Authorization",reader)).andExpect(status().isForbidden());
        save(reader,input(cp),"denied").andExpect(status().isForbidden());
        var input=input(cp);input.put("name","=SUM(A1)");var plan=body(save(admin,input,"export").andExpect(status().isOk()));String id=plan.path("id").asText();
        mvc.perform(get(BASE+"/"+id+"/export").header("Authorization",reader)).andExpect(status().isForbidden());
        var bytes=mvc.perform(get(BASE+"/"+id+"/export").header("Authorization",admin)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))){var sheet=book.getSheetAt(0);assertThat(sheet.getRow(0).getCell(0).getCellType()).isEqualTo(org.apache.poi.ss.usermodel.CellType.STRING);assertThat(sheet.getRow(4).getCell(8).getNumericCellValue()).isEqualTo(400);}
        mvc.perform(get(BASE+"/products?customerId="+cp).header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(cp));
        mvc.perform(get(BASE+"/related?customerId="+cp+"&ids="+cp).header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$[0].matchingItems").value(1));
        mvc.perform(get(BASE+"?q=合成商品&customerId="+cp).header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$.totalCount").value(1)).andExpect(jsonPath("$.items[0].itemCount").value(1)).andExpect(jsonPath("$.items[0].details").doesNotExist());
    }
    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void concurrentCreateRetriesProduceOnePlanAndOneBusinessEvent()throws Exception {
        String token=login("ADMIN"),cp=fixture();var input=input(cp);
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var start=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<String> submit=()->{start.await();return body(save(token,input,"concurrent").andExpect(status().isOk())).path("id").asText();};
            var first=executor.submit(submit);var second=executor.submit(submit);start.countDown();
            String id=first.get(15,java.util.concurrent.TimeUnit.SECONDS);assertThat(second.get(15,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(id);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM fba_replenishment_plan WHERE customer_id=?",Integer.class,cp)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE resource_id=?",Integer.class,id)).isEqualTo(1);
        }
    }
    @Test void keepsManualQuantityAndCartonsSeparateFromSuggestionAndExportsSavedValues()throws Exception {
        String token=login("ADMIN"),cp=fixture();jdbc.update("UPDATE customer_product SET customer_product_code='TEST-LABEL' WHERE id=?",cp);
        var input=input(cp);var line=line(cp);line.put("quantity",450);line.put("cartons",15);input.put("items",List.of(line));
        var saved=body(save(token,input,"manual").andExpect(status().isOk()));String id=saved.path("id").asText();
        assertThat(saved.at("/details/items/0/suggestedQuantity").asLong()).isEqualTo(400);
        assertThat(saved.at("/details/items/0/quantity").asLong()).isEqualTo(450);
        assertThat(saved.at("/details/items/0/cartons").asLong()).isEqualTo(15);
        assertThat(saved.at("/details/items/0/product/labelCode").asText()).isEqualTo("TEST-LABEL");
        input.put("version",0);update(token,id,input).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        input.put("months",3);update(token,id,input).andExpect(status().isOk()).andExpect(jsonPath("$.details.items[0].suggestedQuantity").value(100)).andExpect(jsonPath("$.details.items[0].quantity").value(450));
        mvc.perform(get(BASE+"/"+id+"/image-data").header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.details.items[0].cartons").value(15));
        mvc.perform(get(BASE+"/"+id+"/image-data").header("Authorization",login("SELECTION"))).andExpect(status().isForbidden());
        mvc.perform(get(BASE+"?customerId="+cp).header("Authorization",token)).andExpect(jsonPath("$.items[0].totals.套").value(450));
        byte[] bytes=mvc.perform(get(BASE+"/"+id+"/export").header("Authorization",token)).andReturn().getResponse().getContentAsByteArray();
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))){var row=book.getSheetAt(0).getRow(4);assertThat(row.getCell(8).getNumericCellValue()).isEqualTo(100);assertThat(row.getCell(9).getNumericCellValue()).isEqualTo(450);assertThat(row.getCell(10).getNumericCellValue()).isEqualTo(15);assertThat(row.getCell(11).getStringCellValue()).isEqualTo("TEST-LABEL");}
        input.put("version",1);line.put("quantity",0);line.put("cartons",0);update(token,id,input).andExpect(status().isOk()).andExpect(jsonPath("$.details.items[0].quantity").value(0));
    }
    @Test void rejectsInvalidManualNumbersAndPreservesLegacyPlans()throws Exception {
        String token=login("ADMIN"),cp=fixture();var input=input(cp);var line=line(cp);input.put("items",List.of(line));
        for(String field:List.of("quantity","cartons")) {
            for(Object value:List.of(-1,1.5,"",120000000000L)) {line.put(field,value);save(token,input,UUID.randomUUID().toString()).andExpect(status().isBadRequest());}line.remove(field);
        }
        var saved=body(save(token,input,"legacy").andExpect(status().isOk()));String id=saved.path("id").asText();
        var payload=(com.fasterxml.jackson.databind.node.ObjectNode)saved.path("details").deepCopy();var item=(com.fasterxml.jackson.databind.node.ObjectNode)payload.at("/items/0");item.remove(List.of("suggestedQuantity","cartons"));((com.fasterxml.jackson.databind.node.ObjectNode)item.path("product")).remove("labelCode");
        jdbc.update("UPDATE fba_replenishment_plan SET payload=? WHERE id=?",mapper.writeValueAsString(payload),id);
        mvc.perform(get(BASE+"/"+id).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.details.items[0].quantity").value(400)).andExpect(jsonPath("$.details.items[0].suggestedQuantity").value(400));
    }
    @Test void formulaBoundaries(){assertThat(ReplenishmentTypes.quantity(999999999,120,0,0)).isEqualTo(119999999880L);assertThat(ReplenishmentTypes.quantity(1,6,100,0)).isZero();assertThat(ReplenishmentTypes.quantity(0,6,0,0)).isZero();assertThatThrownBy(()->ReplenishmentTypes.quantity(-1,6,0,0)).isInstanceOf(CustomerException.class);}
    Map<String,Object> input(String cp){var m=new HashMap<String,Object>();m.put("name","合成备货计划");m.put("customerId",cp);m.put("market","合成站点");m.put("planDate","2026-12-07");m.put("months",6);m.put("remark","");m.put("items",List.of(line(cp)));return m;}
    Map<String,Object> line(String cp){var m=new HashMap<String,Object>();m.put("customerProductId",cp);m.put("monthlySales",100);m.put("fbaStock",120);m.put("awdStock",80);m.put("remark","合成备注");return m;}
    String fixture(){String id=UUID.randomUUID().toString();jdbc.update("INSERT INTO customer(id,name,status,created_by,updated_by) VALUES(?,'合成客户','ACTIVE','test','test')",id);jdbc.update("INSERT INTO product(id,product_code,product_code_normalized,name_zh,status,created_by,updated_by) VALUES(?,?,?,'合成父体','ACTIVE','test','test')",id,id,id);jdbc.update("INSERT INTO product_variant(id,product_id,sku_code,sku_code_normalized,variant_name,status,attribute_signature) VALUES(?,?,?,?,'合成商品','ACTIVE',?)",id,id,id,id,id);jdbc.update("INSERT INTO customer_product(id,customer_id,product_id,variant_id,sku_code,product_name,price_unit,status,created_by,updated_by) VALUES(?,?,?,?,?,'合成商品','套','ACTIVE','test','test')",id,id,id,id,id);return id;}
    String login(String role)throws Exception{String id=UUID.randomUUID().toString(),password="Synthetic-Plan-42";jdbc.update("INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password) VALUES(?,?,?,?,?,'ENABLED',FALSE)",id,id,"Synthetic",new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(password),role);jdbc.update("INSERT INTO iam_user_role(user_id,role_id) SELECT id,role FROM iam_user WHERE id=?",id);return "Bearer "+body(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("loginName",id,"password",password)))).andExpect(status().isOk())).path("token").asText();}
    ResultActions save(String token,Object input,String key)throws Exception{return mvc.perform(post(BASE).header("Authorization",token).header("Idempotency-Key",key).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(input)));}
    ResultActions update(String token,String id,Object input)throws Exception{return mvc.perform(put(BASE+"/"+id).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(input)));}
    JsonNode body(ResultActions result)throws Exception{return mapper.readTree(result.andReturn().getResponse().getContentAsString());}
}
