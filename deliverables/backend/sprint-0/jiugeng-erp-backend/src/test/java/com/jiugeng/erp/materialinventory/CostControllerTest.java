package com.jiugeng.erp.materialinventory;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static com.jiugeng.erp.materialinventory.CostTypes.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class CostControllerTest {
    @Autowired CostService service;
    @Autowired CostGroupService groups;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired MaterialRepository materialRepository;
    @Autowired MaterialService materials;
    @Autowired ObjectMapper mapper;
    String product,sku;
    final AuthenticatedActor actor=new AuthenticatedActor(){public String userId(){return "cost-test";}public String loginName(){return "cost-test";}public String displayName(){return "成本测试";}};
    static BigDecimal n(String v){return new BigDecimal(v);}
    @BeforeEach void setup(){
        product=UUID.randomUUID().toString();sku=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO product(id,product_code,product_code_normalized,name_zh,status,created_by,updated_by) VALUES(?,?,?,'成本测试产品','ACTIVE','test','test')",product,product,product);
        jdbc.update("INSERT INTO product_variant(id,product_id,sku_code,sku_code_normalized,variant_name,status,attribute_signature) VALUES(?,?,?,?,'四方罩','ACTIVE',?)",sku,product,sku,sku,sku);
    }
    String material(String price){String id=UUID.randomUUID().toString();jdbc.update("INSERT INTO auxiliary_material(id,material_code,material_code_normalized,name,material_type,unit,status,created_by,updated_by) VALUES(?,?,?,'测试物料','包装','件','ACTIVE','test','test')",id,id,id);
        if(price!=null)service.savePrice(id,new PriceInput(n(price),"件","MANUAL",null,"测试核价",-1L,true),actor);return id;}
    MaterialInput line(String id,String quantity,String per){return new MaterialInput(id,n(quantity),"件",BigDecimal.ONE,n(per),BigDecimal.ZERO,"");}
    Input input(List<MaterialInput> materials,List<LaborInput> labor){return new Input("件",BigDecimal.ONE,materials,labor,"无需物料","无需人工");}
    LaborInput labor(String price,String basis,String per){String id=service.operation(null,new OperationInput(UUID.randomUUID().toString(),true,-1L),actor).id();return new LaborInput(id,n(price),basis,BigDecimal.ONE,n(per),"测试工价");}
    Version save(Input input){var preview=service.preview(sku,input);return service.save(sku,new Save(input,preview.sourceHash(),null,"首次核算"),actor);}
    @Test void sampleCostsAndBoxAllocationAreExact(){
        var lines=new ArrayList<MaterialInput>();for(String p:List.of("4.7","2.33","1.7","0.7","0.3","0.12"))lines.add(line(material(p),"1","1"));lines.add(line(material("7"),"1","50"));
        var labor=new ArrayList<LaborInput>();for(String p:List.of("1","2.2","0.7","0.4","0.4","0.15","0.5","0.2"))labor.add(labor(p,"PIECE","1"));
        var v=save(input(lines,labor));assertThat(v.snapshot().materialTotal()).isEqualTo("9.990");assertThat(v.snapshot().laborTotal()).isEqualTo("5.550");assertThat(v.snapshot().total()).isEqualTo("15.540");
        var published=service.publish(v.id(),new Publish(v.revision(),"核准"),actor);assertThat(published.status()).isEqualTo("EFFECTIVE");assertThat(published.stale()).isFalse();
        assertThat(jdbc.queryForObject("SELECT standard_quantity FROM product_auxiliary_material WHERE variant_id=? AND auxiliary_material_id=?",BigDecimal.class,sku,lines.get(6).materialId())).isEqualByComparingTo("0.02");
    }
    @Test void priceAloneAllowsUnitCorrectionButCostVersionReferencesStillLockIt(){
        String id=material("2");assertThat(materialRepository.unitLocked(id)).isFalse();
        save(input(List.of(line(id,"1","1")),List.of()));
        assertThat(materialRepository.unitLocked(id)).isTrue();
        service.saveField(id,new CostField(null,0L),actor);
        assertThat(materialRepository.unitLocked(id)).isTrue();
        assertThatThrownBy(()->materials.delete(List.of(id),actor)).hasMessageContaining("成本版本引用");
    }
    @Test void pricesRequireExplicitNetConfirmationAndOptimisticVersion(){
        String id=material(null);assertThatThrownBy(()->service.savePrice(id,new PriceInput(n("2"),"件","MANUAL",null,"原因",-1L,false),actor)).hasMessageContaining("确认");
        service.savePrice(id,new PriceInput(n("0"),"件","MANUAL",null,"免费物料",-1L,true),actor);
        assertThatThrownBy(()->service.savePrice(id,new PriceInput(n("3"),"件","MANUAL",null,"原因",-1L,true),actor)).hasMessageContaining("刷新");
        assertThatThrownBy(()->service.savePrice(id,new PriceInput(n("3"),"件","PURCHASE","missing","原因",0L,true),actor)).hasMessageContaining("有效人民币采购");
    }
    @Test void clearedAndRecreatedPriceRejectsStaleLegacyHttpWrites()throws Exception{
        String id=material("2");String token=login("ADMIN");
        jdbc.update("UPDATE material_standard_cost SET version=7 WHERE material_id=?",id);
        service.saveField(id,new CostField(null,7L),actor);
        assertThat(service.price(id)).isNull();
        service.saveField(id,new CostField(n("4"),-1L),actor);
        long recreated=service.price(id).version();assertThat(recreated).isGreaterThan(7L);
        var stale=new PriceInput(n("9"),"件","MANUAL",null,"陈旧页面",7L,true);
        mvc.perform(put("/api/v1/product-costs/materials/"+id+"/price").header("Authorization",token)
            .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(stale)))
            .andExpect(status().isConflict());
        assertThat(new BigDecimal(service.price(id).netPrice())).isEqualByComparingTo("4");
        service.saveField(id,new CostField(null,recreated),actor);
        var latest=service.savePrice(id,new PriceInput(n("5"),"件","MANUAL",null,"再次填写",-1L,true),actor);
        assertThat(latest.version()).isGreaterThan(recreated);
    }
    @Test void missingPriceBlocksPublicationAndPriceChangeKeepsSnapshot(){
        String id=material(null);var v=save(input(List.of(line(id,"1","1")),List.of()));assertThat(v.snapshot().errors()).isNotEmpty();
        assertThatThrownBy(()->service.publish(v.id(),new Publish(v.revision(),"核准"),actor)).hasMessageContaining("缺少");
        service.savePrice(id,new PriceInput(n("2"),"件","MANUAL",null,"核定",-1L,true),actor);
        assertThat(service.version(v.id()).stale()).isTrue();assertThatThrownBy(()->service.publish(v.id(),new Publish(v.revision(),"核准"),actor)).hasMessageContaining("变化");
        var fresh=service.preview(sku,v.input());var revised=service.save(sku,new Save(v.input(),fresh.sourceHash(),v.revision(),"补价格"),actor);var effective=service.publish(revised.id(),new Publish(revised.revision(),"核准"),actor);
        service.savePrice(id,new PriceInput(n("3"),"件","MANUAL",null,"涨价",0L,true),actor);
        assertThat(service.version(effective.id()).snapshot().total()).isEqualTo("2.000");assertThat(service.version(effective.id()).stale()).isTrue();
        var second=save(effective.input());service.publish(second.id(),new Publish(second.revision(),"新价格"),actor);
        assertThat(service.version(effective.id()).status()).isEqualTo("HISTORICAL");assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sku_cost_version WHERE variant_id=? AND status='EFFECTIVE'",Integer.class,sku)).isEqualTo(1);
    }
    @Test void laborBatchAndBoxDivisorsAreIndependent(){
        var in=new Input("件",n("50"),List.of(),List.of(labor("100","BATCH","1"),labor("10","BOX","20")),"无需物料","");
        assertThat(service.preview(sku,in).laborTotal()).isEqualTo("2.500");
    }
    @Test void staleDraftRevisionAndDisabledSourceCannotPublish(){
        String id=material("1");var v=save(input(List.of(line(id,"1","1")),List.of()));
        assertThatThrownBy(()->service.save(sku,new Save(v.input(),v.sourceHash(),null,"重复草稿"),actor)).hasMessageContaining("草稿");
        jdbc.update("UPDATE auxiliary_material SET status='DISABLED' WHERE id=?",id);
        assertThatThrownBy(()->service.publish(v.id(),new Publish(v.revision(),"核准"),actor)).hasMessageContaining("变化");
        assertThat(service.version(v.id()).snapshot().total()).isEqualTo("1.000");
    }
    @Test void pricesAndLineTotalsRoundToThreeDecimalsBeforeSumming(){
        var in=input(List.of(line(material("1.2345"),"0.5","1"),line(material("1.2345"),"0.5","1")),List.of(labor("0.001","PIECE","1")));
        var snapshot=service.preview(sku,in);
        assertThat(snapshot.materials()).allSatisfy(m->{assertThat(m.price()).isEqualTo("1.235");assertThat(m.amount()).isEqualTo("0.618");});
        assertThat(snapshot.materialTotal()).isEqualTo("1.236");assertThat(snapshot.laborTotal()).isEqualTo("0.001");assertThat(snapshot.total()).isEqualTo("1.237");
        assertThat(service.initial(sku).unit()).isEqualTo("套");assertThat(service.initial(sku).baseQuantity()).isEqualByComparingTo("1");
        assertThat(CostController.amount("1.234500")).isEqualTo("1.235");
    }
    @Test void unchangedDraftDoesNotAdvanceRevisionOrWriteHistory(){
        String id=material("2");var first=save(input(List.of(line(id,"1","1")),List.of()));
        var count=jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE resource_id=?",Long.class,sku);
        var same=input(List.of(line(id,"1.0000","1.00")),List.of());
        var second=service.save(sku,new Save(same,service.preview(sku,same).sourceHash(),first.revision(),first.reason()),actor);
        assertThat(second.revision()).isEqualTo(first.revision());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_event WHERE resource_id=?",Long.class,sku)).isEqualTo(count);
        var noted=service.save(sku,new Save(same,second.sourceHash(),second.revision(),"新备注"),actor);
        assertThat(noted.revision()).isEqualTo(first.revision()+1);
        assertThat(noted.reason()).isEqualTo("新备注");
    }
    @Test void simplifiedExportUsesBusinessLabelsAndThreeDecimals()throws Exception{
        var v=save(input(List.of(line(material("2.5"),"0.5","1")),List.of(labor("1.25","PIECE","1"))));
        String csv=mvc.perform(get("/api/v1/product-costs/versions/"+v.id()+"/export").header("Authorization",login("ADMIN")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).contains("草稿","每套用量","1.250","成本合计","2.500").doesNotContain("DRAFT","PIECE","换算系数","分摊成品数","核算基数");
    }
    @Test void csvEscapesFormulaPrefixesAndQuotes(){var b=new StringBuilder();CostController.row(b," =SUM(1,2)\nmore","a\"b","普通名称");assertThat(b.toString()).startsWith("\"' =SUM(1,2)").contains("a\"\"b");}
    String login(String role)throws Exception{String id=UUID.randomUUID().toString();jdbc.update("INSERT INTO iam_user(id,login_name,display_name,password_hash,role,status,must_change_password) VALUES(?,?,?,?,?,'ENABLED',FALSE)",id,id,"成本测试",new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("Synthetic-Cost-42"),role);jdbc.update("INSERT INTO iam_user_role(user_id,role_id) SELECT id,role FROM iam_user WHERE id=?",id);var response=mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("loginName",id,"password","Synthetic-Cost-42")))).andExpect(status().isOk()).andReturn().getResponse();return "Bearer "+mapper.readTree(response.getContentAsString()).get("token").asText();}
    @Test void capabilityAndValidationGates()throws Exception{
        String reader=login("SELECTION"),writer=login("PRODUCT_MATERIAL"),admin=login("ADMIN");
        mvc.perform(get("/api/v1/product-costs").header("Authorization",reader)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/product-costs").header("Authorization",writer)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/product-costs/groups").header("Authorization",reader)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/product-costs/parents").header("Authorization",reader)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/product-costs/groups").param("productId",product).header("Authorization",writer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalCount").value(1)).andExpect(jsonPath("$.matchingSkuCount").value(1));
        mvc.perform(get("/api/v1/product-costs/parents").header("Authorization",writer)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/product-costs/groups").param("size","0").header("Authorization",writer)).andExpect(status().isBadRequest());
        var v=save(input(List.of(),List.of()));
        mvc.perform(post("/api/v1/product-costs/versions/"+v.id()+"/publish").header("Authorization",writer).contentType(MediaType.APPLICATION_JSON).content("{\"revision\":0,\"reason\":\"test\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/product-costs/skus/"+sku+"/preview").header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content("{\"unit\":\"件\",\"baseQuantity\":0,\"materials\":[],\"labor\":[]}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/product-costs/versions/"+v.id()+"/export").header("Authorization",reader)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/product-costs/versions/"+v.id()+"/export").header("Authorization",writer)).andExpect(status().isOk());
    }
    @Test void staleFilterIsAppliedBeforePagination(){
        String id=material("1");var v=save(input(List.of(line(id,"1","1")),List.of()));service.publish(v.id(),new Publish(v.revision(),"确认"),actor);
        service.savePrice(id,new PriceInput(n("2"),"件","MANUAL",null,"调整",0L,true),actor);
        var list=service.list("",product,"STALE",0,1);assertThat(list.totalCount()).isEqualTo(1);assertThat(list.items().getFirst().stale()).isTrue();
        assertThat(service.list("",product,"STALE",1,1).items()).isEmpty();
        assertThat(groups.page("",product,"STALE",0,1).items().getFirst().children().getFirst().stale()).isTrue();
        assertThat(groups.page("",product,"STALE",1,1).items()).isEmpty();
    }
    String addSku(String parent,String name){
        String id=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO product_variant(id,product_id,sku_code,sku_code_normalized,variant_name,status,attribute_signature) VALUES(?,?,?,?,?,'ACTIVE',?)",id,parent,id,id,name,id);
        return id;
    }
    @Test void parentPageKeepsMoreThanOneHundredChildrenTogether(){
        for(int i=0;i<101;i++)addSku(product,"合成子体 "+i);
        var first=groups.page("",product,"",0,1);
        assertThat(first.totalCount()).isEqualTo(1);assertThat(first.matchingSkuCount()).isEqualTo(102);
        assertThat(first.items().getFirst().children()).hasSize(102);assertThat(first.items().getFirst().skuCount()).isEqualTo(102);
        assertThat(groups.page("",product,"",1,1).items()).isEmpty();
    }
    @Test void groupSearchMatchesNamesAndEscapesWildcardsWithoutLosingParentCount(){
        String match=addSku(product,"合成 50%_宽度");addSku(product,"合成普通款");
        jdbc.update("UPDATE product SET product_name='合成父体新名称' WHERE id=?",product);
        var result=groups.page("50%_",product,"",0,20);
        assertThat(result.totalCount()).isEqualTo(1);assertThat(result.matchingSkuCount()).isEqualTo(1);
        assertThat(result.items().getFirst().product().name()).isEqualTo("合成父体新名称");
        assertThat(result.items().getFirst().skuCount()).isEqualTo(3);
        assertThat(result.items().getFirst().children()).extracting(r->r.sku().id()).containsExactly(match);
        assertThat(groups.page("合成父体新名称",product,"",0,20).items().getFirst().children()).hasSize(3);
        jdbc.update("UPDATE product_variant SET deleted_at=CURRENT_TIMESTAMP WHERE id=?",match);
        assertThat(groups.page("50%_",product,"",0,20).items()).isEmpty();
        assertThat(groups.parents()).anyMatch(p->p.id().equals(product));
        jdbc.update("UPDATE product SET deleted_at=CURRENT_TIMESTAMP WHERE id=?",product);
        assertThat(groups.parents()).noneMatch(p->p.id().equals(product));
        assertThat(groups.page("",product,"",0,20).items()).isEmpty();
    }
    @Test void groupedStatusKeepsEffectiveAndDraftAmountsSeparate(){
        addSku(product,"尚未核算");
        var effective=save(input(List.of(line(material("2"),"1","1")),List.of(labor("3","PIECE","1"))));
        service.publish(effective.id(),new Publish(effective.revision(),"确认"),actor);
        var draft=save(input(List.of(line(material("8"),"1","1")),List.of()));
        var result=groups.page("",product,"DRAFT",0,1);
        assertThat(result.matchingSkuCount()).isEqualTo(1);assertThat(result.items().getFirst().skuCount()).isEqualTo(2);
        var row=result.items().getFirst().children().getFirst();
        assertThat(row.current().snapshot().total()).isEqualTo("5.000");
        assertThat(row.draft().id()).isEqualTo(draft.id());assertThat(row.draft().snapshot().total()).isEqualTo("8.000");
        assertThat(groups.page("",product,"EFFECTIVE",0,1).matchingSkuCount()).isEqualTo(1);
        assertThat(groups.page("",product,"MISSING",0,1).matchingSkuCount()).isEqualTo(1);
        assertThatThrownBy(()->groups.page("",product,"BAD_STATE",0,1)).hasMessageContaining("状态无效");
    }
    @Test void incompleteGroupsAreFilteredBeforeParentPagination(){
        save(input(List.of(line(material(null),"1","1")),List.of()));
        var result=groups.page("",product,"INCOMPLETE",0,1);
        assertThat(result.totalCount()).isEqualTo(1);assertThat(result.items().getFirst().children()).hasSize(1);
        assertThat(groups.page("",product,"INCOMPLETE",1,1).items()).isEmpty();
    }
    @Test @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void concurrentNewDraftsProduceOneWinner()throws Exception{
        var executor=java.util.concurrent.Executors.newFixedThreadPool(2);var ready=new java.util.concurrent.CountDownLatch(2);var start=new java.util.concurrent.CountDownLatch(1);
        try{
            var in=input(List.of(),List.of());var hash=service.preview(sku,in).sourceHash();
            java.util.concurrent.Callable<String> task=()->{ready.countDown();start.await(5,java.util.concurrent.TimeUnit.SECONDS);try{service.save(sku,new Save(in,hash,null,"并发测试"),actor);return "saved";}catch(MaterialException e){return e.code();}};
            var a=executor.submit(task);var b=executor.submit(task);assertThat(ready.await(5,java.util.concurrent.TimeUnit.SECONDS)).isTrue();start.countDown();
            assertThat(List.of(a.get(10,java.util.concurrent.TimeUnit.SECONDS),b.get(10,java.util.concurrent.TimeUnit.SECONDS))).containsExactlyInAnyOrder("saved","COST_CONFLICT");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sku_cost_version WHERE variant_id=?",Integer.class,sku)).isEqualTo(1);
        }finally{start.countDown();executor.shutdownNow();executor.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS);jdbc.update("DELETE FROM sku_cost_version WHERE variant_id=?",sku);jdbc.update("DELETE FROM sku_cost_state WHERE variant_id=?",sku);jdbc.update("DELETE FROM audit_event WHERE resource_id=?",sku);jdbc.update("DELETE FROM product_variant WHERE id=?",sku);jdbc.update("DELETE FROM product WHERE id=?",product);}
    }
}
