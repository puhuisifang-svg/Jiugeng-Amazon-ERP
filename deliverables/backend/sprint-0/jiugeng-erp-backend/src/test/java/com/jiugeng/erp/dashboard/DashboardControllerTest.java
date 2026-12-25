package com.jiugeng.erp.dashboard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardControllerTest {
    @Test
    void homeShipmentsKeepAllRowsAndStableCreationOrder() throws Exception {
        String product = createProduct("SYN-HOME-SORT", "Synthetic home shipment sort");
        String token = bearer(user("home-sort", "PRODUCT_MATERIAL"));
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        for (String kind : new String[]{"today-shipments", "pending-shipments"}) {
            String table = kind.equals("today-shipments") ? "dashboard_today_shipment" : "dashboard_pending_shipment";
            String[] ids = new String[11];
            for (int i = 0; i < ids.length; i++) {
                LocalDate date = kind.equals("today-shipments") ? today : today.plusDays(i + 1);
                String body = mvc.perform(post("/api/v1/dashboard-maintenance/" + kind)
                        .header("Authorization", token).header("Idempotency-Key", "home-sort-" + kind + i)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                                shipment(date, product, 5, 2, date.atTime(i + 1, 0)))))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                ids[i] = json.readTree(body).path("id").asText();
                jdbc.update("UPDATE " + table + " SET created_at=?,updated_at=? WHERE id=?",
                        java.sql.Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 12, i)),
                        java.sql.Timestamp.valueOf(LocalDateTime.of(2026, 2, 1, 12, 10 - i)), ids[i]);
            }
            String home = mvc.perform(get("/api/v1/dashboard/" + kind).header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalCount").value(11))
                    .andExpect(jsonPath("$.truncated").value(false)).andExpect(jsonPath("$.items.length()").value(11))
                    .andReturn().getResponse().getContentAsString();
            JsonNode items = json.readTree(home).path("items");
            for (int i = 0; i < 11; i++) assertThat(items.get(i).path("id").asText()).isEqualTo(ids[10 - i]);

            jdbc.update("UPDATE " + table + " SET created_at=? WHERE id=?",
                    java.sql.Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 12, 9)), ids[10]);
            var tiedIds = java.util.stream.Stream.of(ids[9], ids[10]).sorted().toList();
            mvc.perform(get("/api/v1/dashboard/" + kind).header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(tiedIds.get(0)))
                    .andExpect(jsonPath("$.items[1].id").value(tiedIds.get(1)));
        }
    }

    @Test
    void foreignFamiliesStayTogetherBeforePagingAndAcrossBatches() throws Exception {
        String token=bearer(user("family-sort","PRODUCT_MATERIAL"));
        String a=createProduct("SYN-A","Synthetic family"), b=createProduct("SYN-B","Synthetic family");
        String alternate=createSku(a,"SYN-A-Z","Synthetic second variant");
        LocalDate day=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        for(String kind:java.util.List.of("today-shipments","pending-shipments")){
            String table=kind.equals("today-shipments")?"dashboard_today_shipment":"dashboard_pending_shipment";
            // Newest first would alternate A1, B1, A2, A1. The two A1 rows must stay distinct.
            for(int i=0;i<4;i++){
                var date=kind.equals("today-shipments")?day:day.plusDays(i);
                var line=new LinkedHashMap<>(shipment(date,i==1?b:a,10+i,1,date.atTime(12+i,0)));
                if(i==2){line.put("variantId",alternate);line.put("customerProductId",alternate);}
                line.put("fba",Map.of("labelCode","SYN-L"+i,"unitsPerBox",10+i));
                var body=Map.of("details",fbaDetails("Synthetic group "+i),"scope",kind,"items",java.util.List.of(line));
                mvc.perform(post("/api/v1/dashboard-maintenance/fba-batches").header("Authorization",token)
                        .header("Idempotency-Key","family-"+kind+i).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body))).andExpect(status().isOk());
                jdbc.update("UPDATE "+table+" SET created_at=? WHERE quantity=?",
                        java.sql.Timestamp.valueOf(day.atTime(10,10-i)),10+i);
            }
            mvc.perform(get("/api/v1/dashboard/"+kind).header("Authorization",token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(4))
                    .andExpect(jsonPath("$.items[0].quantity").value(10)).andExpect(jsonPath("$.items[1].quantity").value(13))
                    .andExpect(jsonPath("$.items[2].quantity").value(12)).andExpect(jsonPath("$.items[3].quantity").value(11));
            for(int page=0;page<2;page++){
                mvc.perform(get("/api/v1/dashboard-maintenance/"+kind).header("Authorization",token)
                        .param("shipmentType","FBA").param("size","2").param("page",Integer.toString(page)))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4))
                        .andExpect(jsonPath("$.items[0].quantity").value(page==0?10:12))
                        .andExpect(jsonPath("$.items[1].quantity").value(page==0?13:11));
            }
        }
    }

    @Test
    void pendingManagementPagesUseCreationTimeDescendingRatherThanPlannedDateOrUpdateTime() throws Exception {
        String product = createProduct("SYN-SORT", "Synthetic shipment sort"), token = bearer(user("pending-sort", "PRODUCT_MATERIAL"));
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        String[] ids = new String[3];
        for (int i = 0; i < 3; i++) {
            String body = mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments")
                    .header("Authorization", token).header("Idempotency-Key", "sort-pending-" + i)
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                            shipment(today.plusDays(i+1), product, 5, 2, today.plusDays(5).atTime(23,59)))))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            ids[i] = json.readTree(body).path("id").asText();
            jdbc.update("UPDATE dashboard_pending_shipment SET created_at=?,updated_at=? WHERE id=?",
                    java.sql.Timestamp.valueOf("2026-01-0" + (i+1) + " 12:00:00"),
                    java.sql.Timestamp.valueOf("2026-02-0" + (3-i) + " 12:00:00"), ids[i]);
        }
        for (int page = 0; page < 3; page++) {
            mvc.perform(get("/api/v1/dashboard-maintenance/pending-shipments").header("Authorization", token)
                    .param("keyword", "Synthetic shipment sort").param("page", String.valueOf(page)).param("size", "1"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                    .andExpect(jsonPath("$.items[0].id").value(ids[2-page]));
        }
    }

    @Test void productionRetainsProjectsButHomeRequiresAnIssuedSamplingOrder() throws Exception {
        String token=bearer(user("home-development-admin","ADMIN"));
        String owner=jdbc.queryForObject("SELECT id FROM iam_user WHERE login_name='home-development-admin'",String.class);
        String response=mvc.perform(post("/api/v1/development/projects").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("requestId",UUID.randomUUID().toString(),"title","Synthetic linked development","ownerId",owner,"endDate","2099-01-01")))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id=json.readTree(response).path("id").asText();
        for(String state:new String[]{"DRAFT","ACTIVE"}){
            jdbc.update("UPDATE development_project SET state=? WHERE id=?",state,id);
            mvc.perform(get("/api/v1/dashboard/pending-products").header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.developmentId == '"+id+"')]").isEmpty());
            mvc.perform(get("/api/v1/dashboard/production-products").header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.developmentId == '"+id+"')].developmentState").value(org.hamcrest.Matchers.hasItem(state)));
        }
        for(String state:new String[]{"PAUSED","COMPLETED","TERMINATED"}){
            jdbc.update("UPDATE development_project SET state=? WHERE id=?",state,id);
            mvc.perform(get("/api/v1/dashboard/pending-products").header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.developmentId == '"+id+"')]").isEmpty());
        }
        mvc.perform(get("/api/v1/dashboard/production-products").param("page","-1").header("Authorization",token)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/dashboard/production-products")).andExpect(status().isUnauthorized());
    }

    @Test
    void shipmentPreflightAllowsIdempotencyHeader() throws Exception {
        var response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .options("/api/v1/dashboard-maintenance/today-shipments")
                .header("Origin", "http://127.0.0.1:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type,idempotency-key"))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(response.getHeader("Access-Control-Allow-Headers")).containsIgnoringCase("idempotency-key");
    }
    private static final String PASSWORD="Dashboard-42";
    private static Path imageDirectory;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired DashboardService dashboardService;

    @BeforeAll static void directory() throws Exception { imageDirectory=Files.createTempDirectory("dashboard-images-"); }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry){registry.add("app.dashboard.image-dir",()->imageDirectory.toString());}
    @AfterAll static void removeDirectory() throws Exception {if(imageDirectory!=null)try(var paths=Files.walk(imageDirectory)){paths.sorted(java.util.Comparator.reverseOrder()).forEach(path->{try{Files.deleteIfExists(path);}catch(Exception ignored){}});}}

    @BeforeEach void reset(){clean();}
    @AfterEach void after(){clean();}

    @Test
    void customerBindingIsRequiredAndSnapshotSurvivesRoundTrip() throws Exception {
        String product=createProduct("CP-SKU","合成客户SKU"),token=user("customer-shipping","PRODUCT_MATERIAL");
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=new LinkedHashMap<>(shipment(today,product,2,1,today.atTime(23,59)));
        String cp=(String)input.remove("customerProductId");
        String path="/api/v1/dashboard-maintenance/today-shipments";
        mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","no-cp").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input))).andExpect(status().isBadRequest());
        input.put("customerProductId",cp);
        jdbc.update("UPDATE customer_product SET customer_product_code='SYN-CODE',requirements='合成原需求' WHERE id=?",cp);
        String body=mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","with-cp").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.customerProduct.customerProductCode").value("SYN-CODE")).andReturn().getResponse().getContentAsString();
        String id=json.readTree(body).path("id").asText();
        jdbc.update("UPDATE customer_product SET customer_product_code='SYN-NEW',requirements='合成新需求' WHERE id=?",cp);
        String pending=mvc.perform(post(path+"/"+id+"/transfer-to-pending").header("Authorization",bearer(token)).header("Idempotency-Key","cp-return")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"合成测试\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.customerProduct.customerProductCode").value("SYN-CODE")).andReturn().getResponse().getContentAsString();
        String pendingId=json.readTree(pending).path("id").asText();
        var transfer=Map.of("quantity",2,"boxCount",1,"version",0,"latestShipTime",today.atTime(23,59).toString());
        mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/"+pendingId+"/transfer-to-today")
            .header("Authorization",bearer(token)).header("Idempotency-Key","cp-today").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.customerProduct.requirements").value("合成原需求"));
        long version=jdbc.queryForObject("SELECT version FROM dashboard_today_shipment WHERE id=?",Long.class,id);
        jdbc.update("UPDATE customer_product SET status='DISABLED' WHERE id=?",cp);
        mvc.perform(post("/api/v1/shipping/today-shipments/"+id+"/dispatch").header("Authorization",bearer(token)).header("Idempotency-Key","cp-disabled")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",version)))).andExpect(status().isConflict());
    }
    @Test
    void shipmentPresentationFollowsMatchingSkuWithoutRenamingSnapshots() throws Exception {
        String parent=createProduct("FORMAT-P", "名称\n规格");
        String sku=jdbc.queryForObject("SELECT id FROM product_variant WHERE product_id=?",String.class,parent);
        String format="{\"text\":\"名称\\n规格\",\"spans\":[{\"start\":3,\"end\":5,\"color\":\"RED\",\"bold\":true}]}";
        jdbc.update("UPDATE product_variant SET name_styles=? WHERE id=?",format,sku);
        String token=user("format-shipper","PRODUCT_MATERIAL");
        LocalDate date=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=shipment(date,parent,3,1,date.atTime(23,59));
        String path="/api/v1/dashboard-maintenance/today-shipments";
        String created=mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","format-create")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.namePresentation.styles[0].color").value("RED"))
            .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/dashboard/today-shipments").header("Authorization",bearer(token)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].namePresentation.styles[0].start").value(3));
        String id=json.readTree(created).path("id").asText();
        mvc.perform(post(path+"/"+id+"/transfer-to-pending").header("Authorization",bearer(token)).header("Idempotency-Key","format-pending")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"合成测试\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.namePresentation.styles[0].color").value("RED"));
        jdbc.update("UPDATE product_variant SET variant_name='改名后的商品' WHERE id=?",sku);
        mvc.perform(get("/api/v1/dashboard/pending-shipments").header("Authorization",bearer(token)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].productName").value("名称\n规格"))
            .andExpect(jsonPath("$.items[0].namePresentation").isEmpty());
    }

    @Test
    void bindsExactSkuRejectsInvalidSelectionsAndKeepsLegacyUnbound() throws Exception {
        String parent=createProduct("SKU-PARENT","父体不应当作 SKU 名称");
        String sku=createSku(parent,"SKU-SECOND","第二款".repeat(50));
        String foreign=createProduct("OTHER-PARENT","另一父体");
        String foreignSku=jdbc.queryForObject("SELECT id FROM product_variant WHERE product_id=?",String.class,foreign);
        String token=user("sku-manager","PRODUCT_MATERIAL");
        LocalDate date=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=new LinkedHashMap<>(shipment(date,parent,3,1,date.atTime(23,59)));
        String path="/api/v1/dashboard-maintenance/today-shipments";
        input.remove("variantId");
        mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","missing-sku")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input))).andExpect(status().isBadRequest());
        input.put("variantId",foreignSku);
        mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","foreign-sku")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input))).andExpect(status().isBadRequest());
        input.put("variantId",sku); input.put("customerProductId",sku);
        jdbc.update("UPDATE product_variant SET lifecycle_status='DISABLED' WHERE id=?",sku);
        mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","disabled-sku")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input))).andExpect(status().isBadRequest());
        jdbc.update("UPDATE product_variant SET lifecycle_status='ACTIVE' WHERE id=?",sku);
        String body=mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","exact-sku")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.variantId").value(sku))
            .andExpect(jsonPath("$.productCode").value("SKU-SECOND"))
            .andExpect(jsonPath("$.productName").value("第二款".repeat(50))).andReturn().getResponse().getContentAsString();
        String id=json.readTree(body).get("id").asText();
        // Simulate a pre-migration parent record; no automatic inference is permitted.
        jdbc.update("UPDATE dashboard_today_shipment SET variant_id=NULL WHERE id=?",id);
        mvc.perform(post("/api/v1/shipping/today-shipments/"+id+"/dispatch").header("Authorization",bearer(token))
            .header("Idempotency-Key","legacy-dispatch").contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
            .andExpect(status().isConflict());
        mvc.perform(patch(path+"/"+id).header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("shipment",input,"version",0))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.variantId").value(sku));
        String pending=mvc.perform(post(path+"/"+id+"/transfer-to-pending").header("Authorization",bearer(token))
            .header("Idempotency-Key","sku-return").contentType(MediaType.APPLICATION_JSON).content("{\"version\":1,\"reason\":\"调整\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.variantId").value(sku)).andReturn().getResponse().getContentAsString();
        String pendingId=json.readTree(pending).get("id").asText();
        var transfer=Map.of("version",0,"quantity",3,"boxCount",1,"latestShipTime",date.atTime(23,59).toString());
        String restored=mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/"+pendingId+"/transfer-to-today")
            .header("Authorization",bearer(token)).header("Idempotency-Key","sku-restore").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(transfer))).andExpect(status().isOk()).andExpect(jsonPath("$.variantId").value(sku))
            .andExpect(jsonPath("$.id").value(id)).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/shipping/today-shipments/"+id+"/dispatch").header("Authorization",bearer(token))
            .header("Idempotency-Key","bound-dispatch").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("version",json.readTree(restored).get("version").asLong()))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.variantId").value(sku)).andExpect(jsonPath("$.skuCodes").value("SKU-SECOND"));
        var firstInput=shipment(date,parent,2,1,date.atTime(23,59));
        String first=mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","first-sku")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(firstInput)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/shipping/today-shipments/"+json.readTree(first).get("id").asText()+"/dispatch")
            .header("Authorization",bearer(token)).header("Idempotency-Key","first-dispatch").contentType(MediaType.APPLICATION_JSON)
            .content("{\"version\":0}")).andExpect(status().isOk());
        jdbc.update("UPDATE product_variant SET variant_name='后来更名' WHERE id=?",sku);
        mvc.perform(get("/api/v1/shipping/statistics").param("from",date.toString()).param("to",date.toString())
            .header("Authorization",bearer(token))).andExpect(status().isOk())
            .andExpect(jsonPath("$.summary.products").value(2)).andExpect(jsonPath("$.summary.quantity").value(5))
            .andExpect(jsonPath("$.products.length()").value(2)).andExpect(jsonPath("$.products[0].productName").value("第二款".repeat(50)));
    }

    @Test
    void deletedCustomerProductRetainsSnapshotAndExistingShipmentCanContinue() throws Exception {
        String product=createProduct("DELETE-SNAPSHOT","原名称"), token=user("delete-snapshot","ADMIN");
        LocalDate date=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=shipment(date,product,3,1,date.atTime(23,59));
        String cp=input.get("customerProductId").toString();
        String created=mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments")
            .header("Authorization",bearer(token)).header("Idempotency-Key","snapshot-pending")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String pendingId=json.readTree(created).get("id").asText();
        mvc.perform(delete("/api/v1/customers/products/"+cp).param("version","0").header("Authorization",bearer(token)))
            .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/dashboard-maintenance/today-shipments")
            .header("Authorization",bearer(token)).header("Idempotency-Key","deleted-new")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
            .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/products/"+product+"/skus/"+input.get("variantId"))
            .param("productVersion","0").param("version","0").header("Authorization",bearer(token)))
            .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/products/"+product).param("version","1").header("Authorization",bearer(token)))
            .andExpect(status().isNoContent());
        jdbc.update("UPDATE product_variant SET variant_name='新名称' WHERE id=?",input.get("variantId"));
        mvc.perform(patch("/api/v1/dashboard-maintenance/pending-shipments/"+pendingId)
            .header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("shipment",input,"version",0))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.productName").value("原名称"));
        var transfer=Map.of("quantity",3,"boxCount",1,"remark","保留历史","latestShipTime",date.atTime(23,59).toString(),"version",1);
        String today=mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/"+pendingId+"/transfer-to-today")
            .header("Authorization",bearer(token)).header("Idempotency-Key","deleted-transfer")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.productName").value("原名称"))
            .andReturn().getResponse().getContentAsString();
        String todayId=json.readTree(today).get("id").asText();
        mvc.perform(patch("/api/v1/dashboard-maintenance/today-shipments/"+todayId)
            .header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("shipment",input,"version",0))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.productName").value("原名称"));
        mvc.perform(post("/api/v1/shipping/today-shipments/"+todayId+"/dispatch")
            .header("Authorization",bearer(token)).header("Idempotency-Key","deleted-dispatch")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.productName").value("原名称"));
    }

    @Test
    void overdueDispatchIsAuthorizedIdempotentImmutableAndCountedOnConfirmationDate() throws Exception {
        String product=createProduct("SHIP-001","发货统计产品");
        String manager=user("ship-manager","PRODUCT_MATERIAL"), reader=user("ship-reader","SELECTION");
        LocalDate date=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var planned=date.minusDays(1);
        var input=shipment(planned,product,5,2,planned.atTime(23,59));
        String created=mvc.perform(post("/api/v1/dashboard-maintenance/today-shipments")
            .header("Authorization",bearer(manager)).header("Idempotency-Key","create-dispatch")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id=json.readTree(created).get("id").asText();
        String endpoint="/api/v1/shipping/today-shipments/"+id+"/dispatch";
        jdbc.update("UPDATE dashboard_today_shipment SET ship_date=? WHERE id=?",date.plusDays(1),id);
        mvc.perform(post(endpoint).header("Authorization",bearer(manager)).header("Idempotency-Key","future-dispatch")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isConflict());
        jdbc.update("UPDATE dashboard_today_shipment SET ship_date=? WHERE id=?",planned,id);
        mvc.perform(post(endpoint).header("Authorization",bearer(reader)).header("Idempotency-Key","dispatch-1")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isForbidden());
        mvc.perform(post(endpoint).header("Authorization",bearer(manager)).header("Idempotency-Key","stale-dispatch")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":99}")).andExpect(status().isConflict());
        String dispatched=mvc.perform(post(endpoint).header("Authorization",bearer(manager)).header("Idempotency-Key","dispatch-1")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(5)).andExpect(jsonPath("$.businessDate").value(date.toString()))
            .andExpect(jsonPath("$.plannedDate").value(planned.toString()))
            .andReturn().getResponse().getContentAsString();
        mvc.perform(post(endpoint).header("Authorization",bearer(manager)).header("Idempotency-Key","dispatch-1")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(json.readTree(dispatched).get("id").asText()));
        mvc.perform(post(endpoint).header("Authorization",bearer(manager)).header("Idempotency-Key","dispatch-again")
            .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1}")).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/dashboard/today-shipments").header("Authorization",bearer(manager)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalCount").value(0));
        mvc.perform(patch("/api/v1/dashboard-maintenance/today-shipments/"+id).header("Authorization",bearer(manager))
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("shipment",input,"version",1))))
            .andExpect(status().isConflict());
        for(String action:new String[]{"archive","transfer-to-pending"}) {
            mvc.perform(post("/api/v1/dashboard-maintenance/today-shipments/"+id+"/"+action)
                .header("Authorization",bearer(manager)).header("Idempotency-Key",action+"-shipped")
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1,\"reason\":\"误操作\"}"))
                .andExpect(status().isConflict());
        }
        jdbc.update("UPDATE product SET name_zh='后续改名' WHERE id=?",product);
        mvc.perform(get("/api/v1/shipping/statistics").param("from",date.toString()).param("to",date.toString())
            .header("Authorization",bearer(reader))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/shipping/statistics").param("from",date.toString()).param("to",date.toString()).param("keyword","SHIP-001")
            .header("Authorization",bearer(manager))).andExpect(status().isOk())
            .andExpect(jsonPath("$.summary.records").value(1)).andExpect(jsonPath("$.summary.quantity").value(5))
            .andExpect(jsonPath("$.summary.boxCount").value(2)).andExpect(jsonPath("$.summary.products").value(1))
            .andExpect(jsonPath("$.daily[0].quantity").value(5)).andExpect(jsonPath("$.products[0].records").value(1))
            .andExpect(jsonPath("$.details.items[0].productName").value("发货统计产品"));
        mvc.perform(get("/api/v1/shipping/statistics").param("from",date.toString()).param("to",date.toString()).param("keyword","%")
            .header("Authorization",bearer(manager))).andExpect(status().isOk()).andExpect(jsonPath("$.summary.records").value(0));
        mvc.perform(get("/api/v1/shipping/statistics").param("from",date.plusDays(1).toString()).param("to",date.toString())
            .header("Authorization",bearer(manager))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/shipping/statistics").param("from",date.minusDays(366).toString()).param("to",date.toString())
            .header("Authorization",bearer(manager))).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_shipment_dispatch",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='SHIPMENT_DISPATCH'",Integer.class)).isEqualTo(1);
    }

    @Test
    void shipmentLabelsValidatePermissionsAndRemainAvailableAfterReturn() throws Exception {
        String productId=createProduct("DOC-001","标签测试");
        String manager=user("doc-manager","PRODUCT_MATERIAL"), reader=user("doc-reader","SELECTION");
        var today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        String result=mvc.perform(post("/api/v1/dashboard-maintenance/today-shipments").header("Authorization",bearer(manager))
            .header("Idempotency-Key","doc-today").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(shipment(today,productId,3,1,today.atTime(23,59)))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id=json.readTree(result).get("id").asText();
        String endpoint="/api/v1/shipment-documents/today-shipments/"+id;
        var file=new MockMultipartFile("file","标签.pdf","application/pdf","%PDF-1.7 synthetic label".getBytes());
        mvc.perform(multipart(endpoint).file(file).param("kind","LABEL").header("Authorization",bearer(reader))).andExpect(status().isForbidden());
        mvc.perform(multipart(endpoint).file(new MockMultipartFile("file","bad.pdf","application/pdf","not-pdf".getBytes()))
            .param("kind","LABEL").header("Authorization",bearer(manager))).andExpect(status().isBadRequest());
        mvc.perform(multipart(endpoint).file(new MockMultipartFile("file","../label.pdf","application/pdf","%PDF-test".getBytes()))
            .param("kind","LABEL").header("Authorization",bearer(manager))).andExpect(status().isBadRequest());
        mvc.perform(multipart(endpoint).file(new MockMultipartFile("file","empty.txt","text/plain",new byte[0]))
            .param("kind","LABEL").header("Authorization",bearer(manager))).andExpect(status().isBadRequest());
        String uploaded=mvc.perform(multipart(endpoint).file(file).param("kind","LABEL").header("Authorization",bearer(manager)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.fileName").value("标签.pdf")).andReturn().getResponse().getContentAsString();
        String document=json.readTree(uploaded).get("id").asText();
        mvc.perform(multipart(endpoint).file(file).param("kind","CARTON_LABEL").header("Authorization",bearer(manager))).andExpect(status().isOk());
        mvc.perform(get(endpoint).param("kind","LABEL").header("Authorization",bearer(reader)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(endpoint+"/"+document+"/download")).andExpect(status().isUnauthorized());
        var download=mvc.perform(get(endpoint+"/"+document+"/download").header("Authorization",bearer(reader)))
            .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(download.getContentAsByteArray()).isEqualTo(file.getBytes());
        assertThat(download.getHeader("Content-Disposition")).startsWith("attachment;");
        mvc.perform(get("/api/v1/shipment-documents/today-shipments/missing/"+document+"/download").header("Authorization",bearer(reader))).andExpect(status().isNotFound());
        String returned=mvc.perform(post("/api/v1/dashboard-maintenance/today-shipments/"+id+"/transfer-to-pending")
            .header("Authorization",bearer(manager)).header("Idempotency-Key","doc-return").contentType(MediaType.APPLICATION_JSON)
            .content("{\"version\":0,\"reason\":\"调整安排\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String pending=json.readTree(returned).get("id").asText();
        mvc.perform(get("/api/v1/shipment-documents/pending-shipments/"+pending).param("kind","LABEL").header("Authorization",bearer(reader)))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(document));
        mvc.perform(get("/api/v1/shipment-documents/pending-shipments/"+pending+"/"+document+"/download").header("Authorization",bearer(reader))).andExpect(status().isOk());
        mvc.perform(multipart(endpoint).file(file).param("kind","LABEL").header("Authorization",bearer(manager))).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='SHIPMENT_DOCUMENT_UPLOAD'",Integer.class)).isEqualTo(2);
        String otherSku=createSku(productId,"DOC-002","另一款商品");
        var changed=new LinkedHashMap<>(shipment(today,productId,3,1,today.atTime(23,59)));
        changed.put("variantId",otherSku); changed.put("customerProductId",otherSku);
        mvc.perform(patch("/api/v1/dashboard-maintenance/pending-shipments/"+pending)
            .header("Authorization",bearer(manager)).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("shipment",changed,"version",0))))
            .andExpect(status().isOk());
        mvc.perform(get("/api/v1/shipment-documents/pending-shipments/"+pending).param("kind","LABEL")
            .header("Authorization",bearer(reader))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/shipment-documents/pending-shipments/"+pending+"/"+document+"/download")
            .header("Authorization",bearer(reader))).andExpect(status().isNotFound());
    }

    @Test
    void dispatchStatisticsUseInclusiveBusinessDatesAndTotalsIndependentOfPaging() throws Exception {
        String manager=user("stats-manager","PRODUCT_MATERIAL");
        for(int i=0;i<3;i++) {
            jdbc.update("""
                INSERT INTO dashboard_shipment_dispatch(id,today_shipment_id,product_id,product_code,product_name,sku_codes,
                  quantity,box_count,remark,planned_date,business_date,dispatched_at,actor_id,actor_name,request_key,source_version)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                ""","stat-"+i,"today-stat-"+i,"product-1","P-001","测试快照","SKU_1",i+1,1,"测试",
                java.sql.Date.valueOf("2026-10-01"),java.sql.Date.valueOf("2026-10-"+(i==2?"03":"02")),
                java.sql.Timestamp.from(java.time.Instant.parse("2026-10-01T16:00:00Z")),"test","操作人","req-"+i,0);
        }
        mvc.perform(get("/api/v1/shipping/statistics").header("Authorization",bearer(manager))
            .param("from","2026-10-02").param("to","2026-10-02").param("keyword","SKU_1").param("size","1").param("page","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.summary.records").value(2))
            .andExpect(jsonPath("$.summary.quantity").value(3)).andExpect(jsonPath("$.summary.boxCount").value(2))
            .andExpect(jsonPath("$.daily.length()").value(1)).andExpect(jsonPath("$.daily[0].date").value("2026-10-02"))
            .andExpect(jsonPath("$.details.items.length()").value(1)).andExpect(jsonPath("$.details.totalPages").value(2));
    }

    @Test
    void enforcesRoleBoundariesIdempotencyStateTransitionsAndTenItemHomeLimit() throws Exception {
        String productId=createProduct("DASH-001","工作台产品");
        String productToken=user("product-user","PRODUCT_MATERIAL");
        String selectionToken=user("selection-user","SELECTION");
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        Map<String,Object> pending=shipment(today.plusDays(1),productId,5,2,LocalDateTime.of(today.plusDays(3),java.time.LocalTime.of(23,59)));
        mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments")
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","invalid-deadline")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                                shipment(today.plusDays(1),productId,5,2,today.atTime(23,59)))))
                .andExpect(status().isBadRequest());

        String first=mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments")
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","pending-create-1")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(pending)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantityUnit").value("SET"))
                .andReturn().getResponse().getContentAsString();
        String pendingId=json.readTree(first).get("id").asText();
        mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments")
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","pending-create-1")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(pending)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(pendingId));
        Map<String,Object> changed=new LinkedHashMap<>(pending);changed.put("quantity",6);
        mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments")
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","pending-create-1")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(changed)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_CONFLICT"));

        mvc.perform(get("/api/v1/dashboard/pending-shipments").header("Authorization",bearer(selectionToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalCount").value(1));
        mvc.perform(get("/api/v1/dashboard-maintenance/pending-shipments").header("Authorization",bearer(selectionToken)))
                .andExpect(status().isForbidden());

        for(int i=0;i<11;i++){
            Map<String,Object> input=Map.of("productName","新品"+i,"expectedQuantity",i+1,"remark","预计",
                    "expectedCompletionDate",today.plusDays(i).toString());
            mvc.perform(post("/api/v1/dashboard-maintenance/pending-products")
                            .header("Authorization",bearer(selectionToken)).header("Idempotency-Key","new-product-"+i)
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/dashboard/pending-products").header("Authorization",bearer(productToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalCount").value(0)).andExpect(jsonPath("$.truncated").value(false));
        mvc.perform(get("/api/v1/dashboard/production-products").header("Authorization",bearer(selectionToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));

        Map<String,Object> transfer=Map.of("quantity",5,"boxCount",2,"remark","当日安排",
                "latestShipTime",LocalDateTime.of(today,java.time.LocalTime.of(18,0)).toString(),"version",0);
        String todayBody=mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/{id}/transfer-to-today",pendingId)
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","transfer-1")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shipDate").value(today.toString()))
                .andExpect(jsonPath("$.sourcePendingShipmentId").value(pendingId))
                .andReturn().getResponse().getContentAsString();
        String todayId=json.readTree(todayBody).get("id").asText();
        mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/{id}/transfer-to-today",pendingId)
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","transfer-1")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(todayId));
        assertThat(jdbc.queryForObject("SELECT status FROM dashboard_pending_shipment WHERE id=?",String.class,pendingId))
                .isEqualTo("TRANSFERRED_TO_TODAY");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_today_shipment WHERE source_pending_shipment_id=?",Integer.class,pendingId)).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT action FROM audit_event WHERE resource_type LIKE '%SHIPMENT%'",String.class))
                .contains("DASHBOARD_PENDING_SHIPMENT_CREATE","DASHBOARD_PENDING_SHIPMENT_TRANSFER");
        mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/{id}/archive",pendingId)
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","delete-history-stale")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"用户删除\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/{id}/archive",pendingId)
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","delete-history")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1,\"reason\":\"用户删除\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARCHIVED"));
        assertThat(jdbc.queryForObject("SELECT status FROM dashboard_today_shipment WHERE id=?",String.class,todayId)).isEqualTo("ACTIVE");
        mvc.perform(get("/api/v1/dashboard-maintenance/pending-shipments").header("Authorization",bearer(productToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/dashboard-maintenance/pending-shipments").param("status","ARCHIVED").header("Authorization",bearer(productToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void transfersTodayBackToPendingAtomicallyWithPermissionsAndIdempotency() throws Exception {
        String token=user("shipment-editor","PRODUCT_MATERIAL");
        String reader=user("shipment-reader","SELECTION");
        String productId=createProduct("RETURN-001","转待发货测试");
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=shipment(today,productId,7,3,today.atTime(23,59));
        String body=mvc.perform(post("/api/v1/dashboard-maintenance/today-shipments")
                        .header("Authorization",bearer(token)).header("Idempotency-Key","return-create")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id=json.readTree(body).get("id").asText();
        String path="/api/v1/dashboard-maintenance/today-shipments/"+id+"/transfer-to-pending";
        mvc.perform(post(path).header("Authorization",bearer(reader)).header("Idempotency-Key","return-denied")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"补充计划\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","return-no-reason")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","return-stale")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":99,\"reason\":\"补充计划\"}"))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_pending_shipment",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM dashboard_today_shipment WHERE id=?",String.class,id)).isEqualTo("ACTIVE");
        String transferred=mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","return-ok")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"补充计划\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(7))
                .andExpect(jsonPath("$.boxCount").value(3)).andExpect(jsonPath("$.productId").value(productId))
                .andExpect(jsonPath("$.plannedShipDate").value(today.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String targetId=json.readTree(transferred).get("id").asText();
        mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","return-ok")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"补充计划\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(targetId));
        mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","return-again")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"再次转移\"}"))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_pending_shipment",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM dashboard_today_shipment WHERE id=?",String.class,id)).isEqualTo("ARCHIVED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DASHBOARD_TODAY_TRANSFER_PENDING'",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT detail FROM audit_event WHERE action='DASHBOARD_TODAY_TRANSFER_PENDING'",String.class)).contains("补充计划");
        for(int cycle=0;cycle<3;cycle++){
            long pendingVersion=jdbc.queryForObject("SELECT version FROM dashboard_pending_shipment WHERE id=?",Long.class,targetId);
            var transfer=Map.of("quantity",5,"boxCount",3,"remark","更新数量", "latestShipTime",today.atTime(23,59).toString(),"version",pendingVersion);
            mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/{id}/transfer-to-today",targetId)
                            .header("Authorization",bearer(token)).header("Idempotency-Key","round-trip-out-"+cycle)
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
            long todayVersion=jdbc.queryForObject("SELECT version FROM dashboard_today_shipment WHERE id=?",Long.class,id);
            mvc.perform(post(path).header("Authorization",bearer(token)).header("Idempotency-Key","round-trip-back-"+cycle)
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",todayVersion,"reason","延期"))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(targetId)).andExpect(jsonPath("$.quantity").value(5));
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_pending_shipment",Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_today_shipment",Integer.class)).isEqualTo(1);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE action='DASHBOARD_PENDING_SHIPMENT_RETURN'",Integer.class)).isEqualTo(3);
    }

    @Test
    void validatesOptimisticLockAndSecureImageLifecycle() throws Exception {
        String selectionToken=user("selector","SELECTION");
        byte[] png=png();
        MockMultipartFile file=new MockMultipartFile("file","pattern.png","image/png",png);
        String body=mvc.perform(multipart("/api/v1/dashboard-images").file(file).param("purpose","PENDING_PRODUCT")
                        .header("Authorization",bearer(selectionToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mediaType").value("image/png"))
                .andReturn().getResponse().getContentAsString();
        String imageId=json.readTree(body).get("id").asText();
        mvc.perform(multipart("/api/v1/dashboard-images").file(file).param("purpose","SHIPMENT")
                        .header("Authorization",bearer(selectionToken)))
                .andExpect(status().isForbidden());
        MockMultipartFile bad=new MockMultipartFile("file","fake.png","image/png","not an image".getBytes());
        mvc.perform(multipart("/api/v1/dashboard-images").file(bad).param("purpose","PENDING_PRODUCT")
                        .header("Authorization",bearer(selectionToken)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DASHBOARD_IMAGE_INVALID"));

        LocalDate date=LocalDate.now().plusDays(4);
        Map<String,Object> input=new LinkedHashMap<>();input.put("productName","带图新品");input.put("imageId",imageId);
        input.put("expectedQuantity",10);input.put("remark","图案");input.put("expectedCompletionDate",date.toString());
        String created=mvc.perform(post("/api/v1/dashboard-maintenance/pending-products")
                        .header("Authorization",bearer(selectionToken)).header("Idempotency-Key","image-product")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode node=json.readTree(created);String id=node.get("id").asText();
        assertThat(jdbc.queryForObject("SELECT status FROM dashboard_image_asset WHERE id=?",String.class,imageId)).isEqualTo("ACTIVE");
        mvc.perform(get("/api/v1/dashboard-images/{id}/thumbnail",imageId).header("Authorization",bearer(selectionToken)))
                .andExpect(status().isOk()).andExpect(result->assertThat(result.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff"));

        Map<String,Object> changed=new LinkedHashMap<>(input);changed.put("productName","更新名称");
        Map<String,Object> update=Map.of("product",changed,"version",0);
        mvc.perform(patch("/api/v1/dashboard-maintenance/pending-products/{id}",id)
                        .header("Authorization",bearer(selectionToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(patch("/api/v1/dashboard-maintenance/pending-products/{id}",id)
                        .header("Authorization",bearer(selectionToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DASHBOARD_VERSION_CONFLICT"));
    }

    @Test
    void transfersShipmentImageExposesHistoryAndRestrictsArchivedImageToManagers() throws Exception {
        String productId=createProduct("DASH-IMG","带图发货产品");
        String productToken=user("image-manager","PRODUCT_MATERIAL");
        String selectionToken=user("image-reader","SELECTION");
        MockMultipartFile file=new MockMultipartFile("file","shipment.png","image/png",png());
        String upload=mvc.perform(multipart("/api/v1/dashboard-images").file(file).param("purpose","SHIPMENT")
                        .header("Authorization",bearer(productToken)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String imageId=json.readTree(upload).get("id").asText();
        LocalDate tomorrow=LocalDate.now(ZoneId.of("Asia/Shanghai")).plusDays(1);
        Map<String,Object> pending=new LinkedHashMap<>(shipment(tomorrow,productId,7,3,
                LocalDateTime.of(tomorrow,java.time.LocalTime.of(18,0))));pending.put("imageId",imageId);
        String created=mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments")
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","with-image")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(pending)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String pendingId=json.readTree(created).get("id").asText();
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        Map<String,Object> transfer=Map.of("quantity",7,"boxCount",3,"remark","带图转入","imageId",imageId,
                "latestShipTime",LocalDateTime.of(today,java.time.LocalTime.of(18,0)).toString(),"version",0);
        String transferred=mvc.perform(post("/api/v1/dashboard-maintenance/pending-shipments/{id}/transfer-to-today",pendingId)
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","with-image-transfer")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.imageId").value(imageId))
                .andReturn().getResponse().getContentAsString();
        String todayId=json.readTree(transferred).get("id").asText();
        assertThat(jdbc.queryForMap("SELECT attached_resource_type,attached_resource_id FROM dashboard_image_asset WHERE id=?",imageId))
                .containsEntry("ATTACHED_RESOURCE_TYPE","TODAY_SHIPMENT").containsEntry("ATTACHED_RESOURCE_ID",todayId);
        mvc.perform(get("/api/v1/dashboard-maintenance/pending-shipments/{id}/history",pendingId)
                        .header("Authorization",bearer(productToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].action").value("DASHBOARD_PENDING_SHIPMENT_TRANSFER"));
        mvc.perform(post("/api/v1/dashboard-maintenance/today-shipments/{id}/archive",todayId)
                        .header("Authorization",bearer(productToken)).header("Idempotency-Key","archive-image-today")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"验收归档\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/dashboard-images/{id}/thumbnail",imageId).header("Authorization",bearer(selectionToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/dashboard-images/{id}/thumbnail",imageId).header("Authorization",bearer(productToken)))
                .andExpect(status().isOk());
    }

    @Test
    void removesExpiredUnattachedImagesFromDatabaseAndDisk() throws Exception {
        String selectionToken=user("orphan-owner","SELECTION");
        MockMultipartFile file=new MockMultipartFile("file","orphan.png","image/png",png());
        String body=mvc.perform(multipart("/api/v1/dashboard-images").file(file).param("purpose","PENDING_PRODUCT")
                        .header("Authorization",bearer(selectionToken)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String imageId=json.readTree(body).get("id").asText();
        Map<String,Object> keys=jdbc.queryForMap("SELECT original_storage_key,thumbnail_storage_key FROM dashboard_image_asset WHERE id=?",imageId);
        Path original=imageDirectory.resolve(keys.get("original_storage_key").toString());
        Path thumbnail=imageDirectory.resolve(keys.get("thumbnail_storage_key").toString());
        assertThat(original).exists();assertThat(thumbnail).exists();
        jdbc.update("UPDATE dashboard_image_asset SET created_at=DATEADD('DAY',-2,CURRENT_TIMESTAMP) WHERE id=?",imageId);

        dashboardService.cleanupOrphans();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_image_asset WHERE id=?",Integer.class,imageId)).isZero();
        assertThat(original).doesNotExist();assertThat(thumbnail).doesNotExist();
    }

    @Test
    void fbaBatchIsAtomicIdempotentPermissionCheckedAndFilterable() throws Exception {
        String token=bearer(user("fba-writer","PRODUCT_MATERIAL")),reader=bearer(user("fba-reader","SELECTION"));
        String p1=createProduct("SYN-FBA-1","Synthetic FBA grey"),p2=createProduct("SYN-FBA-2","Synthetic FBA pink");
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var a=new LinkedHashMap<>(shipment(today,p1,220,10,today.atTime(23,59)));a.put("fba",Map.of("labelCode","SYN-LABEL","unitsPerBox",22));
        var b=new LinkedHashMap<>(shipment(today,p2,160,10,today.atTime(23,59)));b.put("fba",Map.of("unitsPerBox",-1));
        var details=fbaDetails("Synthetic batch");var request=Map.of("details",details,"scope","pending-shipments","items",java.util.List.of(a,b));
        String endpoint="/api/v1/dashboard-maintenance/fba-batches";
        mvc.perform(post(endpoint).header("Authorization",reader).header("Idempotency-Key","fba-create").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request))).andExpect(status().isForbidden());
        mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","fba-create").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request))).andExpect(status().isBadRequest());
        for(String table:java.util.List.of("dashboard_fba_batch","dashboard_pending_shipment","dashboard_command")) assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).isZero();
        b.put("fba",Map.of("unitsPerBox",16));
        String body=mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","fba-create").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id=json.readTree(body).path("id").asText();
        mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","fba-create").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request))).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_pending_shipment",Integer.class)).isEqualTo(2);
        a.put("quantity",221);
        mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","fba-create").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request))).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/dashboard-maintenance/pending-shipments").param("shipmentType","FBA").header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.items[0].fba.batch.id").value(id));
        mvc.perform(get("/api/v1/dashboard-maintenance/pending-shipments").param("shipmentType","DOMESTIC").header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        var added=Map.of("scope","pending-shipments","version",0,"items",java.util.List.of(a));
        mvc.perform(post(endpoint+"/"+id+"/items").header("Authorization",token).header("Idempotency-Key","fba-add").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(added))).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(post(endpoint+"/"+id+"/items").header("Authorization",token).header("Idempotency-Key","fba-add").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(added))).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(post(endpoint+"/"+id+"/items").header("Authorization",token).header("Idempotency-Key","fba-stale-add").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(added))).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_pending_shipment",Integer.class)).isEqualTo(3);
    }

    @Test
    void worklistSeparatesDatesAndCountsAllActiveRowsOutsideCurrentFilters() throws Exception {
        String token=bearer(user("work-counts","PRODUCT_MATERIAL"));
        String product=createProduct("SYN-WORK","Synthetic work");
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        String url="/api/v1/dashboard-maintenance/today-shipments";
        jdbc.update("UPDATE customer_product SET price_unit='件' WHERE product_id=?",product);
        for(int i=0;i<3;i++){
            LocalDate date=today.minusDays(i==2 ? 1 : 0);
            mvc.perform(post(url).header("Authorization",token).header("Idempotency-Key","day-"+i)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(shipment(date,product,40,1,date.atTime(23,59)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantityUnit").value("件"));
        }
        mvc.perform(get(url+"?shipmentType=DOMESTIC&status=ACTIVE&period=TODAY&size=1").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.workload.domestic").value(2))
            .andExpect(jsonPath("$.workload.domesticOverdue").value(1)).andExpect(jsonPath("$.workload.fba").value(0));
        mvc.perform(get(url+"?shipmentType=DOMESTIC&status=ACTIVE&period=OVERDUE").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.items[0].shipDate").value(today.minusDays(1).toString()));
        mvc.perform(get(url+"?shipmentType=FBA&status=ACTIVE&period=TODAY").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
            .andExpect(jsonPath("$.workload.domestic").value(2));
        mvc.perform(get(url+"?status=SHIPPED&period=TODAY").header("Authorization",token)).andExpect(status().isBadRequest());
    }

    @Test
    void shipmentRemarkKeepsPlainTextAndRejectsInvalidFormatting() throws Exception {
        String token=bearer(user("remark-format","PRODUCT_MATERIAL"));
        String product=createProduct("SYN-NOTE","Synthetic packing");
        LocalDate date=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=new LinkedHashMap<>(shipment(date,product,40,1,date.atTime(23,59)));
        String url="/api/v1/dashboard-maintenance/today-shipments";
        input.put("remark","  先发📦  ");
        for (String bad : java.util.List.of("<script>", "11", "00112300")) {
            input.put("remarkFormat",bad);
            mvc.perform(post(url).header("Authorization",token).header("Idempotency-Key","note-create")
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest());
        }
        input.put("remarkFormat","00312200");
        String id=json.readTree(mvc.perform(post(url).header("Authorization",token).header("Idempotency-Key","note-create")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.remark").value("先发📦"))
            .andExpect(jsonPath("$.remarkFormat").value("3122")).andReturn().getResponse().getContentAsByteArray()).path("id").asText();
        input.put("remark","先发📦");
        input.put("remarkFormat","");
        mvc.perform(patch(url+"/"+id).header("Authorization",token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",0,"shipment",input))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.remarkFormat").doesNotExist());
    }

    @Test
    void rejectsFractionalCountsBeforeCreatingOrUpdatingShipments() throws Exception {
        String token=bearer(user("whole-counts","PRODUCT_MATERIAL")),product=createProduct("SYN-INT","Synthetic");
        var day=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=new LinkedHashMap<>(shipment(day,product,10,4,day.atTime(23,59)));
        jdbc.update("UPDATE customer_product SET price_unit='公斤' WHERE id=?",input.get("customerProductId"));
        String base="/api/v1/dashboard-maintenance/";
        for(String scope:java.util.List.of("pending-shipments","today-shipments")){
            for(String field:java.util.List.of("quantity","boxCount")){
                var bad=new LinkedHashMap<>(input);
                bad.put(field,field.equals("boxCount")?1.22333:1.001);
                mvc.perform(post(base+scope).header("Authorization",token).header("Idempotency-Key",scope+field)
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(bad))).andExpect(status().isBadRequest());
            }
            var badPack=new LinkedHashMap<>(input);
            badPack.put("fba",Map.of("unitsPerBox",0.001));
            mvc.perform(post(base+"fba-batches").header("Authorization",token).header("Idempotency-Key","pack-"+scope)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("scope",scope,
                    "details",fbaDetails("Synthetic"),"items",java.util.List.of(badPack))))).andExpect(status().isBadRequest());
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_fba_batch",Integer.class)).isZero();
        for(String table:java.util.List.of("dashboard_pending_shipment","dashboard_today_shipment"))
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).isZero();

        mvc.perform(post(base+"fba-batches").header("Authorization",token).header("Idempotency-Key","valid-no-pack")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("scope","pending-shipments",
                "details",fbaDetails("Synthetic"),"items",java.util.List.of(input))))).andExpect(status().isOk());
        String id=jdbc.queryForObject("SELECT id FROM dashboard_pending_shipment",String.class);
        String pending=base+"pending-shipments/"+id;
        // 10 kg / 4 = 2.5 kg. Even if two boxes would make five kg, the inferred pack is invalid.
        var transfer=Map.of("quantity",5,"boxCount",2,"latestShipTime",day.atTime(23,59).toString(),"version",0);
        mvc.perform(post(pending+"/transfer-to-today").header("Authorization",token).header("Idempotency-Key","fractional-pack")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer))).andExpect(status().isBadRequest());
        input.put("quantity",5.5);
        mvc.perform(patch(pending).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("shipment",input,"version",0)))).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT quantity FROM dashboard_pending_shipment",Integer.class)).isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_today_shipment",Integer.class)).isZero();
    }

    @Test
    void legacyFractionStaysUnchangedUntilExplicitCorrection() throws Exception {
        String token=bearer(user("legacy-count","PRODUCT_MATERIAL")),product=createProduct("SYN-LEGACY","Synthetic");
        var day=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=shipment(day,product,10,2,day.atTime(23,59));
        String path="/api/v1/dashboard-maintenance/today-shipments";
        String body=mvc.perform(post(path).header("Authorization",token).header("Idempotency-Key","legacy-count-create")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id=json.readTree(body).path("id").asText();
        jdbc.update("UPDATE dashboard_today_shipment SET quantity=1.5 WHERE id=?",id);
        mvc.perform(post("/api/v1/shipping/today-shipments/"+id+"/dispatch").header("Authorization",token)
            .header("Idempotency-Key","legacy-count-dispatch").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("version",0)))).andExpect(status().isBadRequest());
        mvc.perform(post(path+"/"+id+"/transfer-to-pending").header("Authorization",token)
            .header("Idempotency-Key","legacy-count-return").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("version",0,"reason","Synthetic delay")))).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT quantity FROM dashboard_today_shipment WHERE id=?",java.math.BigDecimal.class,id))
            .isEqualByComparingTo("1.5");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_pending_shipment",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_shipment_dispatch",Integer.class)).isZero();
        mvc.perform(patch(path+"/"+id).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("shipment",input,"version",0))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(10));
    }

    @Test
    void splitFbaByBoxesKeepsTheBalanceAndIndependentReturns() throws Exception {
        String token=bearer(user("fba-split","PRODUCT_MATERIAL")),p=createProduct("SYN-SPLIT","Synthetic shipment");
        LocalDate day=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        String base="/api/v1/dashboard-maintenance/",latest=day.atTime(23,59).toString();
        String image=json.readTree(mvc.perform(multipart("/api/v1/dashboard-images")
            .file(new MockMultipartFile("file","split.png","image/png",png())).param("purpose","SHIPMENT")
            .header("Authorization",token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asText();
        var line=new LinkedHashMap<>(shipment(day.plusDays(1),p,1000,100,day.plusDays(2).atTime(16,30)));
        line.put("fba",Map.of("labelCode","SYN-LABEL","unitsPerBox",10));
        line.put("remarkFormat","31");line.put("imageId",image);
        mvc.perform(post(base+"fba-batches").header("Authorization",token).header("Idempotency-Key","split-create")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("details",fbaDetails("Split batch"),
                "scope","pending-shipments","items",java.util.List.of(line))))).andExpect(status().isOk());
        String id=jdbc.queryForObject("SELECT id FROM dashboard_pending_shipment",String.class);
        String endpoint=base+"pending-shipments/"+id+"/transfer-to-today";
        var body=new LinkedHashMap<String,Object>(Map.of("version",0,"quantity",100,"boxCount",10,"latestShipTime",latest,"imageId",image));
        for(Number boxes:java.util.List.<Number>of(0,9,10.5,100,101)){
            body.put("boxCount",boxes);
            mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","invalid-"+boxes)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isBadRequest());
        }
        body.put("boxCount",10);
        String request=json.writeValueAsString(body);
        mvc.perform(post(endpoint).header("Authorization",bearer(user("split-reader","SELECTION"))).header("Idempotency-Key","denied")
            .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isForbidden());
        String first=mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","split-first")
            .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isOk())
            .andExpect(jsonPath("$.quantity").value(100)).andExpect(jsonPath("$.boxCount").value(10))
            .andExpect(jsonPath("$.remarkFormat").value("31")).andExpect(jsonPath("$.fba.labelCode").value("SYN-LABEL"))
            .andReturn().getResponse().getContentAsString();
        String todayId=json.readTree(first).path("id").asText();
        assertThat(json.readTree(first).path("imageId").asText()).isNotBlank().isNotEqualTo(image);
        mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","split-first")
            .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(todayId));
        mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","stale")
            .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_today_shipment",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dashboard_pending_shipment WHERE id=? AND status='PENDING' AND box_count=90 AND quantity=900 AND version=1 AND image_asset_id=?",Integer.class,id,image)).isEqualTo(1);
        mvc.perform(post("/api/v1/shipping/today-shipments/"+todayId+"/dispatch").header("Authorization",token)
            .header("Idempotency-Key","split-dispatch").contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT quantity FROM dashboard_pending_shipment WHERE id=?",Integer.class,id)).isEqualTo(900);
        body.put("version",1);body.put("boxCount",20);body.put("quantity",200);
        mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","split-first")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isConflict());
        String second=json.readTree(mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","split-next")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).path("id").asText();
        assertThat(second).isNotEqualTo(todayId);
        mvc.perform(post(base+"today-shipments/"+second+"/transfer-to-pending").header("Authorization",token)
            .header("Idempotency-Key","split-return").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("version",0,"reason","Synthetic return")))).andExpect(status().isOk())
            .andExpect(jsonPath("$.boxCount").value(20)).andExpect(jsonPath("$.quantity").value(200))
            .andExpect(jsonPath("$.plannedShipDate").value(day.plusDays(1).toString()));
        assertThat(jdbc.queryForObject("SELECT SUM(quantity) FROM dashboard_pending_shipment WHERE status='PENDING'",Integer.class)).isEqualTo(900);
        body.put("version",2);body.put("quantity",700);body.put("boxCount",70);
        mvc.perform(post(endpoint).header("Authorization",token).header("Idempotency-Key","split-rest")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isOk())
            .andExpect(jsonPath("$.sourcePendingShipmentId").value(id));
        assertThat(jdbc.queryForObject("SELECT SUM(quantity) FROM dashboard_pending_shipment WHERE status='PENDING'",Integer.class)).isEqualTo(200);
    }

    @Test
    void fbaContextSurvivesEditRoundTripAndDispatchFreezesBatchMetadata() throws Exception {
        String token=bearer(user("fba-lifecycle","PRODUCT_MATERIAL")),p=createProduct("SYN-FBA-FLOW","Synthetic FBA product");
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var input=new LinkedHashMap<>(shipment(today,p,220,10,today.atTime(23,59)));input.put("fba",Map.of("labelCode","SYN-FBA","unitsPerBox",22));
        jdbc.update("UPDATE customer_product SET price_unit='个' WHERE product_id=?",p);
        input.put("remarkFormat","31");
        String base="/api/v1/dashboard-maintenance/",batches=base+"fba-batches";
        String batch=json.readTree(mvc.perform(post(batches).header("Authorization",token).header("Idempotency-Key","fba-flow").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("details",fbaDetails("Original batch"),"scope","pending-shipments","items",java.util.List.of(input))))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("id").asText();
        String pending=jdbc.queryForObject("SELECT id FROM dashboard_pending_shipment",String.class);
        jdbc.update("UPDATE customer_product SET price_unit='组' WHERE product_id=?",p);
        input.remove("remarkFormat");
        input.put("fba",Map.of("batchId",batch,"labelCode","SYN-EDIT","unitsPerBox",22));input.put("shipmentType","DOMESTIC");
        mvc.perform(patch(base+"pending-shipments/"+pending).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",0,"shipment",input)))).andExpect(status().isBadRequest());
        input.put("shipmentType","FBA");
        mvc.perform(patch(base+"pending-shipments/"+pending).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",0,"shipment",input)))).andExpect(status().isOk()).andExpect(jsonPath("$.fba.labelCode").value("SYN-EDIT"));
        // A legacy client omitting the new fields must retain the FBA context.
        input.remove("shipmentType");input.remove("fba");
        mvc.perform(patch(base+"pending-shipments/"+pending).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",1,"shipment",input)))).andExpect(status().isOk()).andExpect(jsonPath("$.shipmentType").value("FBA")).andExpect(jsonPath("$.fba.labelCode").value("SYN-EDIT"));
        var transfer=new LinkedHashMap<String,Object>(Map.of("version",2,"quantity",220,"boxCount",10,"remark","安排","latestShipTime",today.atTime(23,59).toString()));
        String active=mvc.perform(post(base+"pending-shipments/"+pending+"/transfer-to-today").header("Authorization",token).header("Idempotency-Key","fba-transfer").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer))).andExpect(status().isOk()).andExpect(jsonPath("$.fba.batch.id").value(batch)).andExpect(jsonPath("$.fba.unitsPerBox").value(22)).andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(active).path("quantityUnit").asText()).isEqualTo("个");
        assertThat(json.readTree(active).path("remarkFormat").asText()).isEqualTo("31");
        String todayId=json.readTree(active).path("id").asText();
        String back=mvc.perform(post(base+"today-shipments/"+todayId+"/transfer-to-pending").header("Authorization",token).header("Idempotency-Key","fba-back").contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"reason\":\"Synthetic delay\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.shipmentType").value("FBA")).andExpect(jsonPath("$.fba.labelCode").value("SYN-EDIT")).andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(back).path("quantityUnit").asText()).isEqualTo("个");
        assertThat(json.readTree(back).path("remarkFormat").asText()).isEqualTo("31");
        transfer.put("version",json.readTree(back).path("version").asLong());
        active=mvc.perform(post(base+"pending-shipments/"+pending+"/transfer-to-today").header("Authorization",token).header("Idempotency-Key","fba-again").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(transfer))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/shipping/today-shipments/"+todayId+"/dispatch").header("Authorization",token).header("Idempotency-Key","fba-dispatch").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",json.readTree(active).path("version").asLong())))).andExpect(status().isOk()).andExpect(jsonPath("$.fba.batch.details.name").value("Original batch")).andExpect(jsonPath("$.quantityUnit").value("个"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(batches+"/"+batch).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",0,"details",fbaDetails("Renamed batch"))))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT fba_snapshot FROM dashboard_shipment_dispatch",String.class)).contains("Original batch").doesNotContain("Renamed batch");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(batches+"/"+batch).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",0,"details",fbaDetails("Stale update"))))).andExpect(status().isConflict());
    }
    @Test
    void foreignShipmentOmitsBatchFieldsAndLogisticsEditsStayOnOneLine() throws Exception {
        String token=bearer(user("fba-flat","PRODUCT_MATERIAL")),p1=createProduct("SYN-FLAT-1","Synthetic flat one"),p2=createProduct("SYN-FLAT-2","Synthetic flat two");
        LocalDate day=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        String customer=jdbc.queryForObject("SELECT default_customer_id FROM customer_preferences WHERE id=1",String.class);
        var a=new LinkedHashMap<>(shipment(day,p1,22,1,day.atTime(23,59)));var b=shipment(day,p2,16,1,day.atTime(23,59));
        String base="/api/v1/dashboard-maintenance/";
        String response=mvc.perform(post(base+"fba-batches").header("Authorization",token).header("Idempotency-Key","flat-create").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("details",Map.of("customerId",customer,"warehouse","SYN-ORIGINAL"),"scope","pending-shipments","items",java.util.List.of(a,b)))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.details.name").value("")).andExpect(jsonPath("$.details.market").value("")).andReturn().getResponse().getContentAsString();
        String batch=json.readTree(response).path("id").asText(),line=jdbc.queryForObject("SELECT id FROM dashboard_pending_shipment WHERE product_id=?",String.class,p1);
        a.put("fba",Map.of("batchId",batch,"labelCode","SYN-LABEL","details",Map.of("customerId","wrong-subject","warehouse","SYN-NEW","merchant","SYN-STORE","reference","SYN-REFERENCE")));
        mvc.perform(patch(base+"pending-shipments/"+line).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",0,"shipment",a)))).andExpect(status().isBadRequest());
        a.put("fba",Map.of("batchId",batch,"labelCode","SYN-LABEL","details",Map.of("customerId",customer,"warehouse","SYN-NEW","merchant","SYN-STORE","reference","SYN-REFERENCE")));
        mvc.perform(patch(base+"pending-shipments/"+line).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",0,"shipment",a)))).andExpect(status().isOk()).andExpect(jsonPath("$.fba.details.warehouse").value("SYN-NEW"));
        assertThat(jdbc.queryForObject("SELECT details FROM dashboard_fba_batch WHERE id=?",String.class,batch)).contains("SYN-ORIGINAL").doesNotContain("SYN-NEW");
        assertThat(jdbc.queryForObject("SELECT fba_line FROM dashboard_pending_shipment WHERE product_id=?",String.class,p2)).doesNotContain("SYN-NEW");
        a.put("fba",Map.of("batchId",batch,"labelCode","SYN-REVISED"));
        mvc.perform(patch(base+"pending-shipments/"+line).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",1,"shipment",a)))).andExpect(status().isOk()).andExpect(jsonPath("$.fba.details.warehouse").value("SYN-NEW"));
        for (String term : java.util.List.of("SYN-STORE","SYN-REVISED")) {
            mvc.perform(get(base+"pending-shipments").param("keyword",term).param("shipmentType","FBA").header("Authorization",token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.items[0].id").value(line));
        }
        for(String term:java.util.List.of("SYN-ORIGINAL","syn-new","SYN-REFERENCE"))
            mvc.perform(get(base+"pending-shipments").param("keyword",term).header("Authorization",token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        String active=mvc.perform(post(base+"pending-shipments/"+line+"/transfer-to-today").header("Authorization",token).header("Idempotency-Key","flat-transfer").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("version",2,"quantity",22,"boxCount",1,"latestShipTime",day.atTime(23,59).toString()))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.fba.details.warehouse").value("SYN-NEW")).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/shipping/today-shipments/"+json.readTree(active).path("id").asText()+"/dispatch").header("Authorization",token).header("Idempotency-Key","flat-dispatch").contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.fba.details.warehouse").value("SYN-NEW"));
    }
    private Map<String,Object> fbaDetails(String name){return Map.of("name",name,"customerId",jdbc.queryForObject("SELECT default_customer_id FROM customer_preferences WHERE id=1",String.class),"market","Synthetic US","merchant","Synthetic store","warehouse","SYN-WH");}

    private byte[] png() throws Exception {BufferedImage image=new BufferedImage(32,24,BufferedImage.TYPE_INT_RGB);ByteArrayOutputStream out=new ByteArrayOutputStream();ImageIO.write(image,"png",out);return out.toByteArray();}
    private Map<String,Object> shipment(LocalDate date,String productId,int quantity,int boxes,LocalDateTime latest){return Map.of(
            "date",date.toString(),"productId",productId,"quantity",quantity,"boxCount",boxes,"remark","安排",
            "latestShipTime",latest.toString(),"customerProductId",jdbc.queryForObject("SELECT id FROM product_variant WHERE product_id=? ORDER BY sku_code LIMIT 1",String.class,productId),"variantId",jdbc.queryForObject("SELECT id FROM product_variant WHERE product_id=? ORDER BY sku_code LIMIT 1",String.class,productId));}
    private String createProduct(String code,String name){String id=UUID.randomUUID().toString();jdbc.update("""
            INSERT INTO product (id,product_code,product_code_normalized,name_zh,status,created_by,updated_by)
            VALUES (?,?,?,?,'ACTIVE','test','test')
            """,id,code,code.toUpperCase(),name);
        createSku(id,code+"-SKU",name);return id;}
    private String createSku(String productId,String code,String name){
        String id=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO product_variant(id,product_id,sku_code,sku_code_normalized,variant_name,status,attribute_signature) VALUES(?,?,?,?,?,'ACTIVE',?)",id,productId,code,code.toUpperCase(),name,id);
        jdbc.update("INSERT INTO customer_product(id,customer_id,product_id,variant_id,sku_code,product_name,supply_price,price_unit,created_by,updated_by) SELECT ?,default_customer_id,?,?,?,?,NULL,'套','test','test' FROM customer_preferences WHERE id=1",id,productId,id,code,name);
        return id;
    }
    private String user(String login,String role)throws Exception{String id=UUID.randomUUID().toString();var encoder=new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();jdbc.update("""
            INSERT INTO iam_user (id,login_name,display_name,password_hash,role,status,must_change_password)
            VALUES (?,?,?,?,?,'ENABLED',FALSE)
            """,id,login,login,encoder.encode(PASSWORD),role);jdbc.update("INSERT INTO iam_user_role(user_id,role_id) SELECT id,role FROM iam_user WHERE id=?",id);String response=mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("loginName",login,"password",PASSWORD))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();return json.readTree(response).get("token").asText();}
    private String bearer(String token){return "Bearer "+token;}
    private void clean(){for(String table:new String[]{"development_file","development_record","development_command","development_project","launch_revision","launch_workspace","product_development","dashboard_shipment_dispatch","dashboard_shipment_document","dashboard_command","dashboard_today_shipment","dashboard_pending_shipment",
            "dashboard_fba_batch","dashboard_pending_product","dashboard_image_asset","product_auxiliary_material","variant_attribute","customer_product","product_variant_supplier","product_variant","product",
            "iam_password_reset_challenge","audit_event","iam_session","iam_user"}){jdbc.update("DELETE FROM "+table);}}
}
