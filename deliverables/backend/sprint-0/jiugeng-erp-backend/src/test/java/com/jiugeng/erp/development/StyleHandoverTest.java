package com.jiugeng.erp.development;

import static com.jiugeng.erp.development.VisualDevelopment.uuid;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={
        "app.development.storage-dir=${java.io.tmpdir}/jiugeng-erp164-handover-tests",
        "spring.datasource.url=jdbc:h2:mem:style-handover-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc @ActiveProfiles("test")
class StyleHandoverTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired VisualDevelopment work;
    private static final String PROJECTS="/api/v1/development/projects/";
    private static final String PENDING="/api/v1/samples/pending-handovers";
    private String admin,project,endpoint,design,sample,photo,otherPhoto,dimension,otherDimension,render,reference;
    private ObjectNode request,results;

    private String login(String role,String user)throws Exception {
        String login="ho-"+user.substring(0,8),password="Synthetic-Handover-2026";
        db.update("INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password) VALUES(?,?,?,?,?,'ENABLED',FALSE)",
                user,login,login,new BCryptPasswordEncoder().encode(password),role);
        db.update("INSERT INTO iam_user_role(user_id,role_id) VALUES(?,?)",user,role);
        var response=mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("loginName",login,"password",password))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer "+json.readTree(response.getContentAsByteArray()).path("token").asText();
    }
    private String upload(String style,String category)throws Exception {
        String id=uuid(),path=PROJECTS+project+"/uploads";
        var out=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(48,48,BufferedImage.TYPE_INT_RGB),"png",out);
        var fields=json.createObjectNode().put("id",id).put("category",category).put("styleId",style)
                .put("name",style+".png").put("size",out.size());
        postJson(path,fields,200,admin);
        mvc.perform(put(path+"/"+id).header("Authorization",admin).param("offset","0")
                .contentType(MediaType.APPLICATION_OCTET_STREAM).content(out.toByteArray())).andExpect(status().isOk());
        mvc.perform(post(path+"/"+id+"/complete").header("Authorization",admin)).andExpect(status().isOk());
        return id;
    }
    private JsonNode postJson(String path,ObjectNode body,int code,String token)throws Exception{
        var response=mvc.perform(post(path).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body))).andExpect(status().is(code)).andReturn().getResponse();
        return code==200?json.readTree(response.getContentAsByteArray()):null;
    }
    private JsonNode getJson(String path)throws Exception{
        return json.readTree(mvc.perform(get(path).header("Authorization",admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }
    private Integer count(String sql,Object... args){return db.queryForObject("SELECT COUNT(*) FROM "+sql,Integer.class,args);}
    private long revision(){return work.project(project,false).revision();}
    @BeforeEach void setup()throws Exception{
        String owner=uuid(),customer=uuid();
        admin=login("ADMIN",owner);
        db.update("INSERT INTO customer(id,name,status,created_by,updated_by) VALUES(?,?,'ACTIVE','test','test')",customer,"合成客户 "+customer);
        db.update("UPDATE customer_preferences SET default_customer_id=? WHERE id=1",customer);
        project=uuid();endpoint=PROJECTS+project+"/handovers";
        var doc=json.createObjectNode();
        var styles=doc.putArray("styles");
        styles.addObject().put("id","black").put("name","黑色");
        styles.addObject().put("id","grey").put("name","灰色");
        db.update("""
                INSERT INTO development_project(id,title,owner_id,state,stage,revision,document_json)
                VALUES(?,?,?,'ACTIVE','HANDOVER',1,?)
                """,project,"合成测试项目",owner,doc.toString());
        photo=upload("black","SAMPLE");otherPhoto=upload("grey","SAMPLE");
        dimension=upload("black","DESIGN");otherDimension=upload("grey","DESIGN");
        render=upload("black","DESIGN");reference=upload("black","REFERENCE");
        var designDoc=doc.deepCopy();
        designDoc.putArray("previewIds").add(render).add(otherDimension).add(dimension).add(reference);
        designDoc.putArray("dimensionIds").add(dimension).add(otherDimension);
        designDoc.set("files",json.valueToTree(work.files(project)));
        designDoc.putArray("requirements");designDoc.putArray("specifications");
        design=work.insert(project,"DESIGN","CONFIRMED",designDoc);
        results=json.createObjectNode().put("designId",design);
        var accepted=results.putArray("results");
        accepted.addObject().put("styleId","black").put("conclusion","PASS").put("final",true).putArray("photoIds").add(photo);
        accepted.addObject().put("styleId","grey").put("conclusion","PASS").put("final",true).putArray("photoIds").add(otherPhoto);
        sample=work.insert(project,"SAMPLE","REVIEWED",results);
        doc.putObject("finalSamples").put("black",sample).put("grey",sample);
        db.update("UPDATE development_project SET document_json=? WHERE id=?",doc.toString(),project);
        request=json.createObjectNode().put("requestId",uuid()).put("revision",revision()).put("styleId","black")
                .put("designId",design).put("sampleId",sample).put("mainFileId",photo).put("includeDesign",true)
                .put("productName","合成新品").put("skuName","合成新品 · 黑").put("skuCode","TEST-"+uuid());
    }

    @Test void pendingReceiptIsIdempotentAndKeepsTheAcceptedPhotoWhenPlaced()throws Exception {
        var first=postJson(endpoint,request,200,admin);
        assertThat(postJson(endpoint,request,200,admin)).isEqualTo(first);
        assertThat(first.path("sampleLocationId").isNull()).isTrue();
        String id=first.path("id").asText(),product=first.path("productId").asText(),sku=first.path("skuId").asText();
        assertThat(getJson(PENDING).findValuesAsText("id")).contains(id);
        assertThat(getJson(endpoint).size()).isEqualTo(1);
        assertThat(getJson("/api/v1/products/"+product+"/handovers").size()).isEqualTo(1);
        assertThat(count("product_library WHERE product_id=?",product)).isOne();
        assertThat(count("customer_product WHERE variant_id=?",sku)).isOne();
        assertThat(count("sample_location WHERE id=?",id)).isZero();
        assertThat(db.queryForObject("SELECT main_image_asset_id FROM product_variant WHERE id=?",String.class,sku))
                .isNotBlank().isNotEqualTo(first.path("sampleImageId").asText());
        postJson(endpoint,request.deepCopy().put("skuCode","changed"),409,admin);
        postJson(endpoint,request.deepCopy().put("requestId",uuid()).put("revision",revision()),409,admin);
        var location=json.createObjectNode().put("locationCode"," B-02 ");
        String register=PENDING+"/"+id+"/register";
        postJson(register,location,403,login("SELECTION",uuid()));
        var placed=postJson(register,location,200,admin);
        assertThat(placed.path("locationCode").asText()).isEqualTo("B-02");
        assertThat(placed.path("sampleLocationId").asText()).isEqualTo(id);
        assertThat(postJson(register,location,200,admin)).isEqualTo(placed);
        postJson(register,location.put("locationCode","C-12"),409,admin);
        assertThat(count("sample_location WHERE id=? AND sample_image_id=? AND variant_id=?",id,first.path("sampleImageId").asText(),sku)).isOne();
        assertThat(getJson(PENDING).findValuesAsText("id")).doesNotContain(id);
        db.update("UPDATE sample_location SET location_code='C-03' WHERE id=?",id);
        assertThat(getJson(endpoint).at("/0/locationCode").asText()).isEqualTo("C-03");
        String samples="/api/v1/samples/style-handovers?q="+first.path("skuCode").asText();
        assertThat(getJson(samples).at("/items/0/locationCode").asText()).isEqualTo("C-03");
        db.update("UPDATE sample_location SET deletion_key=id WHERE id=?",id);
        assertThat(getJson(endpoint).at("/0/sampleRemoved").asBoolean()).isTrue();
        assertThat(getJson(PENDING).findValuesAsText("id")).doesNotContain(id);
    }

    @Test void additionalStylePreservesSiblingsAndCreatesAnIndependentSample()throws Exception{
        var first=postJson(endpoint,request.put("locationCode","TEST-A"),200,admin);
        String parent=first.path("productId").asText();
        var second=request.deepCopy().put("requestId",uuid()).put("revision",revision()).put("styleId","grey")
                .put("productId",parent).put("skuName","合成新品 · 灰").put("skuCode","TEST-"+uuid())
                .put("locationCode","TEST-B").put("mainFileId",otherPhoto);
        postJson(endpoint,second.deepCopy().put("skuId",first.path("skuId").asText()),409,admin);
        postJson(endpoint,second,200,admin);
        assertThat(count("product_variant WHERE product_id=? AND lifecycle_status='ACTIVE'",parent)).isEqualTo(2);
        assertThat(count("sample_location WHERE product_id=?",parent)).isEqualTo(2);
        assertThat(getJson(endpoint).size()).isEqualTo(2);
    }

    @Test void rejectsCrossStylePhotosStaleVersionsUnacceptedEvidenceAndUnauthorizedWrites()throws Exception{
        postJson(endpoint,request,403,login("SELECTION",uuid()));
        postJson(endpoint,request.deepCopy().put("revision",0),409,admin);
        postJson(endpoint,request.deepCopy().put("designId",uuid()),409,admin);
        postJson(endpoint,request.deepCopy().put("mainFileId",otherPhoto),400,admin);
        ((ObjectNode)results.path("results").get(0)).put("conclusion","FAIL");
        db.update("UPDATE development_record SET document_json=? WHERE id=?",results.toString(),sample);
        postJson(endpoint,request,400,admin);
        assertThat(getJson(endpoint).size()).isZero();
    }

    @Test void linkingAnExistingSkuPreservesItsImageAndDoesNotDuplicateIt()throws Exception{
        String product=uuid(),sku=uuid(),url="https://example.com/retained.jpg";
        db.update("""
                INSERT INTO product(id,product_code,product_code_normalized,name_zh,product_name,status,created_by,updated_by)
                VALUES(?,?,?,?,?,'ACTIVE','test','test')
                """, product,product,product,"既有合成产品","既有合成产品");
        db.update("""
                INSERT INTO product_variant(id,product_id,sku_code,sku_code_normalized,variant_name,status,attribute_signature,main_image_url)
                VALUES(?,?,?,?,?,'ACTIVE',?,?)
                """, sku,product,sku,sku,"既有合成款",sku,url);
        var result=postJson(endpoint,request.put("productId",product).put("skuId",sku).put("locationCode","TEST-9"),200,admin);
        assertThat(result.path("skuId").asText()).isEqualTo(sku);
        assertThat(count("product_variant WHERE product_id=?",product)).isOne();
        assertThat(db.queryForObject("SELECT main_image_url FROM product_variant WHERE id=?",String.class,sku)).isEqualTo(url);
        assertThat(count("sample_location WHERE variant_id=? AND sample_image_id=?",sku,result.path("sampleImageId").asText())).isOne();
    }

    private ObjectNode cmd(String sku,long rev,String action,ObjectNode data) {
        var body=json.createObjectNode().put("revision",rev).put("requestId",uuid()).put("action",action);
        if(!sku.isBlank())body.put("skuId",sku);
        body.set("data",data);return body;
    }
    private String asset(String path)throws Exception{
        var raw=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(60,44,BufferedImage.TYPE_INT_RGB),"png",raw);
        var result=mvc.perform(post(path+"/files").param("name","illustration.png").header("Authorization",admin)
                .contentType(MediaType.APPLICATION_OCTET_STREAM).content(raw.toByteArray())).andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).path("id").asText();
    }
    @Test void deferredListingIsBoundToTheReceiptAndOnlyFillsAnEmptyMarket()throws Exception{
        String hero=upload("black","PRODUCT"),unused=upload("black","PRODUCT");
        var source=json.createObjectNode().put("market","US").put("styleId","black").put("mainId",hero).put("complete",true);
        source.putArray("fileIds").add(hero);
        source.putObject("fields").put("title","开发版标题");
        work.insert(project,"LISTING","FINAL",source);
        work.insert(project,"LISTING","DRAFT",source.deepCopy().put("styleId","grey").put("mainId",otherPhoto));
        var bad=source.deepCopy().put("market","DE").put("mainId",reference);
        bad.putArray("fileIds").add(reference);
        work.insert(project,"LISTING","DRAFT",bad);
        request.put("revision",revision()).put("includeListing",false);
        var receipt=postJson(endpoint,request,200,admin);
        String sku=receipt.path("skuId").asText(),path="/api/v1/products/"+receipt.path("productId").asText()+"/library";
        var data=json.createObjectNode().put("market","US").put("handoverId",receipt.path("id").asText());
        var command=cmd(sku,1,"IMPORT_LISTING",data);
        postJson(path,command,403,login("PRODUCT_MATERIAL",uuid()));
        postJson(path,cmd(sku,1,"IMPORT_LISTING",data.deepCopy().put("handoverId",uuid())),400,admin);
        postJson(path,cmd(sku,1,"IMPORT_LISTING",data.deepCopy().put("market","DE")),400,admin);
        assertThat(getJson(path).path("revision").asInt()).isOne();
        var saved=postJson(path,command,200,admin);
        var doc=saved.path("document");
        var detail=doc.path("skus").path(sku);
        var imported=detail.path("listings").path("US");
        assertThat(imported.path("fields").path("title").asText()).isEqualTo("开发版标题");
        assertThat(imported.path("complete").asBoolean()).isFalse();
        assertThat(imported.path("mainId").asText()).isEqualTo(hero);
        assertThat(doc.path("files").has(hero)).isTrue();
        assertThat(doc.path("files").has(unused)).isFalse();
        assertThat(doc.path("files").has(reference)).isFalse();
        assertThat(detail.path("erp").asText()).isEqualTo(photo);
        assertThat(postJson(path,command,200,admin).path("revision").asInt()).isEqualTo(2);
        postJson(path,cmd(sku,2,"IMPORT_LISTING",data),400,admin);
        assertThat(getJson(endpoint).get(0).path("includeListing").asBoolean()).isFalse();
        assertThat(getJson(path).path("revision").asInt()).isEqualTo(2);
    }
    @Test void discardOnlyRemovesPendingRevisionAndPermitsAReplacement()throws Exception{
        var receipt=postJson(endpoint,request,200,admin);
        String sku=receipt.path("skuId").asText(),path="/api/v1/products/"+receipt.path("productId").asText()+"/library";
        var id=json.createObjectNode().put("id",dimension);
        postJson(path,cmd(sku,1,"DISCARD",id),400,admin);
        var draft=json.createObjectNode().put("id",asset(path)).put("kind","尺寸图").put("previous",dimension).put("note","合成修订");
        postJson(path,cmd(sku,1,"ADD",draft),200,admin);
        var discard=cmd(sku,2,"DISCARD",json.createObjectNode().put("id",draft.path("id").asText()));
        var result=postJson(path,discard,200,admin);
        var files=result.path("document").path("files");
        assertThat(files.has(draft.path("id").asText())).isFalse();
        assertThat(files.has(dimension)).isTrue();
        assertThat(files.path(dimension).path("historical").asBoolean()).isFalse();
        assertThat(result.path("events").get(0).path("detail").asText()).contains("舍弃");
        assertThat(postJson(path,discard,200,admin).path("revision").asInt()).isEqualTo(3);
        postJson(path,cmd(sku,3,"ADD",draft.deepCopy().put("id",asset(path))),200,admin);
    }
    @Test void productionVersionsAndListingDoNotAlterFrozenEvidence()throws Exception{
        var row=postJson(endpoint,request.put("skuCode",""),200,admin);
        assertThat(row.path("skuCode").asText()).isNotBlank();
        String sku=row.path("skuId").asText(),path="/api/v1/products/"+row.path("productId").asText()+"/library";
        var initial=getJson(path).path("document");
        assertThat(initial.path("skus").path(sku).path("erp").asText()).isEqualTo(photo);
        assertThat(initial.path("files").has(otherPhoto)).isFalse();
        assertThat(initial.path("files").has(otherDimension)).isFalse();
        assertThat(initial.path("files").has(reference)).isFalse();
        assertThat(initial.path("files").has(render)).isTrue();
        var image=mvc.perform(get(path+"/files/"+photo).header("Authorization",admin)).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(image.getContentType()).startsWith("image/png");
        assertThat(image.getContentAsByteArray()).isNotEmpty();
        mvc.perform(get(path+"/files/"+otherPhoto).header("Authorization",admin)).andExpect(status().isBadRequest());
        String file=asset(path),v2=asset(path);
        var add=cmd(sku,1,"ADD",json.createObjectNode().put("id",file).put("kind","设计图").put("all",true));
        postJson(path,add,200,admin);postJson(path,add,200,admin);
        postJson(path,add.deepCopy().put("requestId",uuid()),409,admin);
        var proposed=postJson(path,cmd(sku,2,"ADD",json.createObjectNode().put("id",v2).put("kind","设计图")
            .put("previous",file).put("note","合成更新")),200,admin).path("document").path("files");
        assertThat(proposed.path(v2).path("draft").asBoolean()).isTrue();
        assertThat(proposed.path(file).path("historical").asBoolean()).isFalse();
        postJson(path,cmd(sku,3,"ERP_IMAGE",json.createObjectNode().put("id",v2)),400,admin);
        var activated=postJson(path,cmd(sku,3,"ACTIVATE",json.createObjectNode().put("id",v2)),200,admin).path("document").path("files");
        assertThat(activated.path(file).path("historical").asBoolean()).isTrue();
        assertThat(activated.path(v2).path("all").asBoolean()).isTrue();
        var listing=json.createObjectNode().put("market","US").put("mainId",v2).put("complete",true).put("checked",true);
        listing.putArray("fileIds").add(v2);
        postJson(path,cmd(sku,4,"LISTING",listing),400,admin);
        var fields=listing.putObject("fields");
        for(String k:java.util.List.of("title","bullets","description","keywords","intro","ad","aplus"))fields.put(k,"合成内容");
        var saved=postJson(path,cmd(sku,4,"LISTING",listing),200,admin).path("document").path("skus").path(sku);
        assertThat(saved.path("erp").asText()).isEqualTo(photo);
        assertThat(saved.path("listings").path("US").path("complete").asBoolean()).isTrue();
        var updated=postJson(path,cmd(sku,5,"ERP_IMAGE",json.createObjectNode().put("id",v2)),200,admin);
        assertThat(updated.path("document").path("skus").path(sku).path("erp").asText()).isEqualTo(v2);
        assertThat(getJson(endpoint).get(0).path("mainFileId").asText()).isEqualTo(photo);
        assertThat(updated.path("events").size()).isEqualTo(6);
    }
    @Test void analysisNeedsHumanEvidenceAndTransferredListingContinuesOnProduct()throws Exception{
        var analysis=json.createObjectNode().put("confirmed",true).put("improvement","合成修改目标");
        var path=PROJECTS+project+"/commands";
        postJson(path,cmd("",revision(),"SAVE_ANALYSIS",analysis),400,admin);
        analysis.put("proof","合成依据");
        var revised=postJson(path,cmd("",revision(),"SAVE_ANALYSIS",analysis),200,admin);
        assertThat(revised.path("project").path("document").path("goal").asText()).isEqualTo("合成修改目标");
        var draft=json.createObjectNode().put("styleId","black").put("market","US");
        draft.putObject("fields").put("title","合成文案");
        postJson(path,cmd("",revision(),"SAVE_LISTING",draft),200,admin);
        draft.putArray("fileIds").add(otherPhoto);
        postJson(path,cmd("",revision(),"SAVE_LISTING",draft),400,admin);
        var row=postJson(endpoint,request.put("includeListing",true).put("revision",revision()),200,admin);
        var lib=getJson("/api/v1/products/"+row.path("productId").asText()+"/library").path("document");
        var site=lib.path("skus").path(row.path("skuId").asText()).path("listings").path("US");
        assertThat(site.path("fields").path("title").asText()).isEqualTo("合成文案");
        assertThat(site.path("complete").asBoolean()).isFalse();
        draft.remove("fileIds");
        postJson(path,cmd("",revision(),"SAVE_LISTING",draft),400,admin);
    }

    @Test void excludingProductionFilesStillTransfersOnlyThisStylesConfirmedDimensionsAndEvidence()throws Exception {
        var row=postJson(endpoint,request.put("includeDesign",false),200,admin);
        assertThat(VisualDevelopment.strings(row.path("dimensionFileIds"))).containsExactly(dimension);
        var lib=getJson("/api/v1/products/"+row.path("productId").asText()+"/library").path("document");
        var files=lib.path("files");
        assertThat(files.size()).isEqualTo(2);
        assertThat(files.path(dimension).path("kind").asText()).isEqualTo("尺寸图");
        assertThat(files.path(photo).path("kind").asText()).isEqualTo("实拍");
        for(String excluded:java.util.List.of(reference,render,otherDimension,otherPhoto))
            assertThat(files.has(excluded)).isFalse();
        var sku=lib.path("skus").path(row.path("skuId").asText());
        assertThat(VisualDevelopment.strings(sku.path("dimensionFileIds"))).containsExactly(dimension);
        assertThat(sku.has("requirements")).isFalse();
    }

    @Test void revisedTemplatePreservesTransferredAndAcceptedStylesAndTheirOriginalDrawings()throws Exception {
        var first=postJson(endpoint,request,200,admin);
        var updated=work.entry(project,design,"DESIGN").document().deepCopy().put("noSourceReason","仅用尺寸图");
        updated.withArray("requirements").addObject().put("id","length").put("name","长度");
        var next=work.insert(project,"DESIGN","PENDING",updated);
        var result=postJson(PROJECTS+project+"/commands",cmd("",revision(),"CONFIRM_DESIGN",json.createObjectNode().put("id",next)),200,admin);
        var accepted=result.path("project").path("document").path("finalSamples");
        assertThat(accepted.path("black").asText()).isEqualTo(sample);
        assertThat(accepted.path("grey").asText()).isEqualTo(sample);
        assertThat(result.path("readiness").size()).isZero();
        assertThat(result.at("/project/document/styleDesignIds/grey").asText()).isEqualTo(design);
        assertThat(getJson(endpoint).get(0).path("designId").asText()).isEqualTo(design);
        var grey=request.deepCopy().put("requestId",uuid()).put("revision",revision()).put("styleId","grey")
                .put("productId",first.path("productId").asText()).put("skuName","合成新品 · 灰")
                .put("skuCode","TEST-"+uuid()).put("mainFileId",otherPhoto);
        postJson(endpoint,grey.deepCopy().put("designId",next),409,admin);
        var second=postJson(endpoint,grey,200,admin);
        assertThat(second.path("designId").asText()).isEqualTo(design);
        assertThat(VisualDevelopment.strings(second.path("dimensionFileIds"))).containsExactly(otherDimension);
        var complete=json.createObjectNode().put("productId",first.path("productId").asText())
                .put("receiverId",work.project(project,false).ownerId());
        var mappings=complete.putArray("mappings");
        mappings.addObject().put("styleId","black").put("skuId",first.path("skuId").asText());
        mappings.addObject().put("styleId","grey").put("skuId",second.path("skuId").asText());
        postJson(PROJECTS+project+"/commands",cmd("",revision(),"COMPLETE",complete),200,admin);
        var snapshot=work.records(project,"HANDOVER").getFirst().document();
        assertThat(snapshot.path("skuMappings").findValuesAsText("designId")).containsExactly(design,design);
    }

    @Test void lateValidationFailureRollsBackProductLibraryAndSample()throws Exception{
        long start=revision();
        postJson(endpoint,request.put("locationCode","x".repeat(101)),400,admin);
        assertThat(count("product_variant WHERE sku_code=?",request.path("skuCode").asText())).isZero();
        assertThat(count("development_style_handover WHERE project_id=?",project)).isZero();
        assertThat(revision()).isEqualTo(start);
        postJson(endpoint,request.put("locationCode","ok"),200,admin);
    }
}
