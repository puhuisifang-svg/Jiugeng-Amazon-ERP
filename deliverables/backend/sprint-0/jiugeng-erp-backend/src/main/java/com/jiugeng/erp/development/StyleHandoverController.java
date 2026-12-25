package com.jiugeng.erp.development;

import static com.jiugeng.erp.development.VisualDevelopment.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.catalogmedia.HandoverImages;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.product.ProductHandoverGateway;
import com.jiugeng.erp.sample.SampleHandoverGateway;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** One accepted style per receipt. The project, product, library, and sample writes share one transaction. */
@RestController @Profile("!mock") @RequestMapping("/api/v1")
class StyleHandoverController {
    private final VisualDevelopment work;
    private final DevelopmentFiles files;
    private final ProductLibrary library;
    private final ProductHandoverGateway products;
    private final SampleHandoverGateway samples;
    private final HandoverImages images;
    StyleHandoverController(VisualDevelopment work,DevelopmentFiles files,ProductLibrary library,
            ProductHandoverGateway products,SampleHandoverGateway samples,HandoverImages images) {
        this.work=work;this.files=files;this.library=library;
        this.products=products;this.samples=samples;this.images=images;
    }
    record Input(String requestId,long revision,String styleId,String designId,String sampleId,String mainFileId,
                 String productId,String productName,String skuId,String skuName,String skuCode,String locationCode,
                 boolean includeDesign,boolean includeListing) {}
    record Register(String locationCode) {}
    record Evidence(String styleName,List<String> photos) {}
    private static ResponseStatusException conflict(String message){return new ResponseStatusException(HttpStatus.CONFLICT,message);}
    private static String clean(String value){return Objects.toString(value,"").strip();}
    private ObjectNode receipt(ResultSet r,int n)throws SQLException{
        var data=work.decode(r.getString("receipt_json"));
        return data.put("locationCode",r.getString("location_code")).put("sampleLocationId",r.getString("sample_location_id"));
    }

    private List<ObjectNode> withStorage(List<ObjectNode> rows) {
        var ids=rows.stream().map(r->text(r,"sampleLocationId")).filter(id->!id.isBlank()).toList();
        var locations=samples.currentLocations(ids);
        for(var row:rows){
            var id=text(row,"sampleLocationId");
            if(!id.isBlank())row.put("locationCode",locations.getOrDefault(id,"已移除")).put("sampleRemoved",!locations.containsKey(id));
        }
        return rows;
    }

    @GetMapping("/samples/style-handovers") @PreAuthorize("hasAuthority('samples.read')")
    @Transactional(readOnly=true)
    Map<String,Object> sampleHistory(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int page,
                                      @RequestParam(defaultValue="20") int size){
        check(q.length()<=200&&page>=0&&page<=100000&&Set.of(10,20,50,100).contains(size),"查询参数无效");
        String from=" FROM development_style_handover WHERE (:q='' OR LOCATE(LOWER(:q),LOWER(receipt_json))>0)";
        var rows=work.database().sql("SELECT *"+from+" ORDER BY CASE WHEN sample_location_id IS NULL THEN 0 ELSE 1 END,created_at DESC,id LIMIT :limit OFFSET :offset")
            .param("q",q.strip()).param("limit",size).param("offset",(long)page*size).query(this::receipt).list();
        long total=work.database().sql("SELECT COUNT(*)"+from).param("q",q.strip()).query(Long.class).single();
        return Map.of("items",withStorage(rows),"total",total);
    }

    @GetMapping("/development/projects/{projectId}/handovers") @PreAuthorize("hasAuthority('development.read')")
    @Transactional(readOnly=true)
    List<ObjectNode> projectList(@PathVariable String projectId) {
        work.project(projectId,false);
        return withStorage(work.database().sql("SELECT * FROM development_style_handover WHERE project_id=:id ORDER BY created_at,id")
                .param("id",projectId).query(this::receipt).list());
    }
    @GetMapping("/products/{productId}/handovers") @PreAuthorize("hasAuthority('products.read')")
    @Transactional(readOnly=true)
    List<ObjectNode> productList(@PathVariable String productId) {
        return withStorage(work.database().sql("SELECT * FROM development_style_handover WHERE product_id=:id ORDER BY created_at DESC,id")
                .param("id",productId).query(this::receipt).list());
    }
    @GetMapping("/samples/pending-handovers") @PreAuthorize("hasAuthority('samples.read')")
    @Transactional(readOnly=true)
    List<ObjectNode> pending() {
        return work.database().sql("SELECT * FROM development_style_handover WHERE sample_location_id IS NULL ORDER BY created_at,id")
                .query(this::receipt).list();
    }

    @PostMapping("/development/projects/{projectId}/handovers") @Transactional
    @PreAuthorize("hasAuthority('development.write') and hasAuthority('development.review') and hasAuthority('products.write')")
    ObjectNode receive(@PathVariable String projectId,@RequestBody Input input,
                       @AuthenticationPrincipal AuthenticatedActor actor,Authentication auth) {
        String location=clean(input.locationCode());
        if(!location.isEmpty()&&auth.getAuthorities().stream().noneMatch(a->a.getAuthority().equals("samples.write")))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"登记库位需要样品维护权限，可先留空后由仓库登记");
        check(clean(input.requestId()).matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"),"无效的交接请求编号");
        check(!clean(input.styleId()).isEmpty()&&!clean(input.designId()).isEmpty()&&!clean(input.sampleId()).isEmpty()
                &&!clean(input.mainFileId()).isEmpty(),"请选择款式、设计版本、最终样品和识别图");
        var project=work.project(projectId,true);
        String fingerprint=hash(projectId+"|"+work.mapper().valueToTree(input));
        var previous=work.database().sql("SELECT * FROM development_style_handover WHERE request_id=:r")
                .param("r",input.requestId()).query((r,n)->{
                    if(!actor.userId().equals(r.getString("actor_id"))||!fingerprint.equals(r.getString("fingerprint")))
                        throw conflict("该请求编号已用于其他交接，请刷新");
                    return receipt(r,n);
                }).optional();
        if(previous.isPresent())return previous.get();
        if(project.revision()!=input.revision())throw conflict("项目有更新，请刷新后重新确认交接");
        check("ACTIVE".equals(project.state()),"请先开始或恢复开发");
        String style=input.styleId(),parentId=clean(input.productId()),skuId=clean(input.skuId());
        for(var other:projectList(projectId)){
            if(style.equals(text(other,"styleId")))throw conflict("此款已交接，请勿重复建档");
            if(!parentId.equals(text(other,"productId")))throw conflict("同一项目的款式须交接到同一个产品父体");
            if(skuId.equals(text(other,"skuId")))throw conflict("该 SKU 已关联本项目的其他款式");
        }
        var design=StyleDesigns.forStyle(work,project,style);
        var sample=work.entry(projectId,input.sampleId(),"SAMPLE");
        var evidence=evidence(project,design,sample,input);
        check(work.records(projectId,"ANNOTATION").stream().noneMatch(e->e.document().path("required").asBoolean()
                &&"OPEN".equals(e.state())&&(text(e.document(),"styleId").isBlank()||style.equals(text(e.document(),"styleId")))),
                "请先解决本款必须处理的标注");
        var dimensions=StyleDesigns.dimensions(design.document(),style);
        check(!dimensions.isEmpty(),"本款确认版缺少尺寸图，请核对设计图纸");
        work.assertFiles(projectId,dimensions,true);
        for(String fileId:dimensions){
            var file=files.file(projectId,fileId);
            check("DESIGN".equals(file.category()) && applicable(file,style),"请选择本款或通用的正式尺寸图");
        }
        var photos=evidence.photos();
        work.assertFiles(projectId,photos,true);
        for(String id:photos){
            var file=files.file(projectId,id);
            check("SAMPLE".equals(file.category())&&applicable(file,style),"实拍图必须是本款或通用的样品实拍");
        }
        var main=files.file(projectId,input.mainFileId());
        check("READY".equals(main.state())&&main.mediaType().startsWith("image/")&&applicable(main,style)
                &&(photos.contains(main.id())||"PRODUCT".equals(main.category())
                    ||("DESIGN".equals(main.category())&&strings(design.document().path("previewIds")).contains(main.id()))),
                "请选择本款定样实拍、当前设计预览或产品图作为识别图");
        String id=uuid();
        var frozen=files.file(projectId,photos.contains(main.id())?main.id():photos.getFirst());
        byte[] bytes=read(projectId,frozen);
        String sampleImageId=images.importSample(frozen.name(),bytes,id,actor);
        // Linking an existing SKU must never replace its live ERP identification image.
        String cover=skuId.isBlank()?images.importSku(main.name(),main.id().equals(frozen.id())?bytes:read(projectId,main),actor):null;
        var product=products.receive(parentId,input.productName(),skuId,
                clean(input.skuName()).isBlank()?evidence.styleName():input.skuName(),input.skuCode(),cover,actor);
        library.receive(projectId,style,product.productId(),product.skuId(),design.id(),sample.id(),
                main.id(),photos,dimensions,input.includeDesign(),input.includeListing(),cover,actor);
        ObjectNode data=work.mapper().createObjectNode().put("id",id).put("projectId",projectId)
                .put("styleId",style).put("styleName",evidence.styleName()).put("designId",design.id())
                .put("designVersion",design.sequence()).put("sampleId",sample.id()).put("sampleRound",sample.document().path("round").asInt(sample.sequence()))
                .put("mainFileId",main.id()).put("sampleImageId",sampleImageId)
                .put("productId",product.productId()).put("productName",product.productName())
                .put("skuId",product.skuId()).put("skuName",product.skuName()).put("skuCode",product.skuCode())
                .put("includeDesign",input.includeDesign()).put("includeListing",input.includeListing())
                .put("createdAt",Instant.now().toString()).put("locationCode","").putNull("sampleLocationId");
        data.set("photoIds",work.mapper().valueToTree(photos));
        data.set("dimensionFileIds",work.mapper().valueToTree(dimensions));
        work.database().sql("""
                INSERT INTO development_style_handover
                    (id,project_id,style_id,design_id,sample_id,product_id,sku_id,sample_image_id,request_id,actor_id,fingerprint,receipt_json)
                VALUES (:id,:p,:style,:d,:s,:product,:sku,:image,:r,:a,:fp,:doc)
                """).param("id",id).param("p",projectId).param("style",style).param("d",design.id()).param("s",sample.id())
                .param("product",product.productId()).param("sku",product.skuId()).param("image",sampleImageId)
                .param("r",input.requestId()).param("a",actor.userId()).param("fp",fingerprint).param("doc",data.toString()).update();
        if(!location.isBlank())place(data,location,actor);
        work.insert(projectId,"STYLE_HANDOVER","CONFIRMED",data);
        work.history(projectId,"定样交接",actor,evidence.styleName()+" · "+product.skuCode()+(location.isBlank()?" · 待入库":" · 已入库"));
        work.database().sql("UPDATE development_project SET revision=revision+1,updated_at=CURRENT_TIMESTAMP WHERE id=:p")
                .param("p",projectId).update();
        return data;
    }
    private static boolean applicable(DevelopmentFiles.FileInfo file,String style){
        return clean(file.styleId()).isBlank()||style.equals(file.styleId());
    }
    private byte[] read(String project,DevelopmentFiles.FileInfo file) {
        try(var in=Files.newInputStream(files.ready(project,file.id(),false))) {
            byte[] bytes=in.readNBytes(20*1024*1024+1);
            check(bytes.length==file.size()&&bytes.length<=20*1024*1024,"图片不完整或超过 20 MB");
            return bytes;
        } catch(IOException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"实拍或识别图暂时无法读取，请稍后重试");}
    }

    static Evidence evidence(Project project,Entry design,Entry sample,Input input) {
        String style=input.styleId();
        if(!StyleDesigns.applies(project.document(),style,design)||!design.id().equals(input.designId())
                ||!design.id().equals(text(sample.document(),"designId")))throw conflict("设计版本已变更，请用当前设计重新确认样品");
        check("REVIEWED".equals(sample.state())&&sample.id().equals(input.sampleId())
                &&sample.id().equals(project.document().path("finalSamples").path(style).asText("")),"请选择已验收的最终样品");
        String name="";
        for(JsonNode s:design.document().path("styles"))if(style.equals(text(s,"id")))name=text(s,"name");
        check(!name.isBlank(),"款式不属于当前已确认设计");
        for(JsonNode r:sample.document().path("results"))if(style.equals(text(r,"styleId"))){
            check("PASS".equals(text(r,"conclusion"))&&r.path("final").asBoolean(),"该款尚未定样合格");
            var photos=strings(r.path("photoIds")).stream().distinct().toList();
            check(!photos.isEmpty(),"定样必须保留验收实拍");
            return new Evidence(name,photos);
        }
        throw conflict("本轮未验收所选款式");
    }

    @PostMapping("/samples/pending-handovers/{id}/register") @Transactional
    @PreAuthorize("hasAuthority('samples.write')")
    ObjectNode register(@PathVariable String id,@RequestBody Register input,@AuthenticationPrincipal AuthenticatedActor actor){
        var data=work.database().sql("SELECT * FROM development_style_handover WHERE id=:id FOR UPDATE")
                .param("id",id).query(this::receipt).optional().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"待入库记录不存在"));
        String location=clean(input.locationCode());
        check(!location.isEmpty(),"请填写库位编码");
        if(!text(data,"sampleLocationId").isEmpty()){
            if(location.equals(text(data,"locationCode")))return data;
            throw conflict("该样品已入库，变更库位请前往样品管理");
        }
        return place(data,location,actor);
    }
    private ObjectNode place(ObjectNode data,String location,AuthenticatedActor actor) {
        String id=text(data,"id");
        String sampleId=samples.register(id,text(data,"productId"),text(data,"skuId"),location,
                text(data,"styleName"),text(data,"sampleImageId"),actor);
        int count=work.database().sql("""
                UPDATE development_style_handover SET sample_location_id=:s,location_code=:loc,
                    registered_by=:a,registered_at=CURRENT_TIMESTAMP WHERE id=:id AND sample_location_id IS NULL
                """).param("s",sampleId).param("loc",location).param("a",actor.userId()).param("id",id).update();
        if(count!=1)throw conflict("样品登记状态已变化，请刷新");
        return data.put("sampleLocationId",sampleId).put("locationCode",location);
    }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String,String>> error(ResponseStatusException e){
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message",Objects.requireNonNullElse(e.getReason(),"交接失败")));
    }
    @ExceptionHandler(DuplicateKeyException.class)
    ResponseEntity<Map<String,String>> duplicate(){
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message","款式、SKU 或库位已登记，请刷新后核对"));
    }
}
