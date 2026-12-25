package com.jiugeng.erp.development;

import static com.jiugeng.erp.development.VisualDevelopment.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import com.jiugeng.erp.catalogmedia.HandoverImages;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.product.ProductHandoverGateway;
import com.jiugeng.erp.product.ProductLookup;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("!mock")
@Transactional(rollbackFor=Exception.class)
class ProductLibrary {
    private final VisualDevelopment work;
    private final JdbcClient db;
    private final DevelopmentFiles files;
    private final ProductLookup products;
    private final HandoverImages images;
    private final ProductHandoverGateway gateway;

    ProductLibrary(VisualDevelopment work,JdbcClient db,DevelopmentFiles files,ProductLookup products,HandoverImages images,ProductHandoverGateway gateway) {
        this.work=work;this.db=db;this.files=files;this.products=products;this.images=images;this.gateway=gateway;
    }

    record Library(long revision,ObjectNode document) {}
    record Request(String requestId,long revision,String action,String skuId,ObjectNode data) {}
    record Download(Path path,String media,String name) {}
    static ObjectNode object(){return JsonNodeFactory.instance.objectNode();}
    static ObjectNode obj(ObjectNode d,String key){return d.withObjectProperty(key);}
    static ArrayNode array(ObjectNode d,String key){return d.withArrayProperty(key);}
    private Library current(String id,boolean lock) {
        if(lock)gateway.lock(id);
        return db.sql("SELECT revision,document_json FROM product_library WHERE product_id=:p"+(lock?" FOR UPDATE":""))
            .param("p",id).query((r,n)->new Library(r.getLong(1),work.decode(r.getString(2)))).optional().orElseGet(()->new Library(0,object()));
    }
    private void save(String p,String sku,Library lib,String detail,String request,String fingerprint,AuthenticatedActor actor){
        String data=lib.document.toString();
        check(data.length()<=4000000,"资料索引过大，请分批整理");
        String sql=lib.revision==0?"INSERT INTO product_library(product_id,revision,document_json) VALUES(:p,:v,:d)":
            "UPDATE product_library SET revision=:v,document_json=:d,updated_at=CURRENT_TIMESTAMP WHERE product_id=:p";
        db.sql(sql).param("p",p).param("v",lib.revision+1).param("d",data).update();
        db.sql("INSERT INTO product_library_event(id,product_id,sku_id,actor_id,actor_name,revision,detail,fingerprint) VALUES(:i,:p,:s,:a,:n,:v,:d,:f)")
          .param("i",request).param("p",p).param("s",sku).param("a",actor.userId()).param("n",actor.displayName()).param("v",lib.revision+1).param("d",detail).param("f",fingerprint).update();
    }
    Map<String,Object> read(String id){
        check(products.findById(id).isPresent(),"产品不存在");
        Library l=current(id,false);
        var events=db.sql("SELECT sku_id,actor_name,detail,revision,occurred_at FROM product_library_event WHERE product_id=:p ORDER BY revision DESC LIMIT 200")
          .param("p",id).query((r,n)->Map.of("skuId",r.getString(1),"actor",r.getString(2),"detail",r.getString(3),"revision",r.getLong(4),"time",r.getTimestamp(5).toInstant().toString())).list();
        return Map.of("revision",l.revision,"document",l.document,"events",events);
    }
    static String site(ObjectNode data){
        String market=required(data,"market",16).toUpperCase(Locale.ROOT);
        check(market.matches("[A-Z][A-Z0-9_-]{1,15}"),"站点无效");
        return market;
    }
    static ObjectNode listing(ObjectNode data,boolean complete){
        ObjectNode fields=object();
        for(String key:List.of("title","bullets","description","keywords","intro","ad","aplus","adAdvice")){
            String value=text(data.path("fields"),key);
            check(value.length()<=12000,"单项上架内容不能超过 12000 字");
            if(complete&&!key.equals("adAdvice"))check(!value.isBlank(),"请补齐所有上架资料后再定稿");
            fields.put(key,value);
        }
        var ids=strings(data.path("fileIds"));String main=text(data,"mainId");
        check(ids.size()<=100&&ids.stream().distinct().count()==ids.size(),"素材最多100份且不能重复");
        check(main.isBlank()||ids.contains(main),"主图必须在所选素材内");
        check(!complete||(!main.isBlank()&&data.path("checked").asBoolean()),"请指定主图并按实样完成核对");
        ObjectNode out=object().put("mainId",main).put("complete",complete).put("at",Instant.now().toString());
        out.set("fields",fields);ids.forEach(array(out,"fileIds")::add);return out;
    }
    static boolean applies(JsonNode f,String sku){return f.path("all").asBoolean()||strings(f.path("skus")).contains(sku);}
    private ObjectNode file(ObjectNode doc,String key){
        var node=doc.path("files").path(key);check(node.isObject(),"文件不在产品资料中");return (ObjectNode)node;
    }
    private ObjectNode usable(ObjectNode doc,String key,String sku){
        var node=file(doc,key);check(applies(node,sku)&&!node.path("draft").asBoolean(),"请先核对资料适用范围及版本");return node;
    }
    private static void assign(ObjectNode f,String sku){
        if(!strings(f.path("skus")).contains(sku))array(f,"skus").add(sku);
    }
    private static ObjectNode asset(String id,String name,String media,String kind,String sku){
        ObjectNode f=object().put("id",id).put("name",name).put("media",media).put("kind",kind).put("version",1).put("group",id).put("at",Instant.now().toString());
        assign(f,sku);return f;
    }
    void receive(String projectId,String styleId,String productId,String skuId,String designId,String sampleId,String mainFileId,List<String> photoIds,List<String> dimensions,boolean includeDesign,boolean includeListing,String newCover,AuthenticatedActor actor){
        Library lib=current(productId,true);var doc=lib.document;
        var design=work.entry(projectId,designId,"DESIGN");
        var media=new LinkedHashSet<String>();
        media.add(mainFileId);
        media.addAll(photoIds);
        media.addAll(dimensions);
        if(includeDesign)media.addAll(StyleDesigns.drawings(design.document(),styleId));
        if(includeDesign)media.addAll(strings(design.document().path("sourceIds")));
        ObjectNode skuDoc=obj(obj(doc,"skus"),skuId);
        skuDoc.put("projectId",projectId).put("styleId",styleId).put("sampleId",sampleId).put("designId",designId).put("designVersion",design.sequence());
        skuDoc.set("dimensionFileIds",work.mapper().valueToTree(dimensions));
        if(newCover!=null)skuDoc.put("erp",mainFileId).put("erpAssetId",newCover);
        if(includeDesign)for(String key:List.of("requirements","specifications","description"))skuDoc.set(key,design.document().path(key));
        var listings=work.records(projectId,"LISTING");Set<String> seen=new HashSet<>();
        if(includeListing)for(var entry:listings){
            var listing=entry.document();String market=text(listing,"market");
            if(styleId.equals(text(listing,"styleId"))&&seen.add(market)){
                var draft=listing.deepCopy();draft.put("complete",false);
                var sites=obj(skuDoc,"listings");
                if(sites.has(market))array(obj(skuDoc,"listingHistory"),market).add(draft);
                else sites.set(market,draft);
                media.addAll(strings(draft.path("fileIds")));
            }
        }
        var all=work.files(projectId);
        for(var raw:all){
            String id=raw.get("id").toString(),style=Objects.toString(raw.get("styleId"),""),category=raw.get("category").toString();
            if(category.equals("REFERENCE")||!style.isBlank()&&!style.equals(styleId))continue;
            if(!media.contains(id)&&!(includeListing&&category.equals("PRODUCT"))&&!(includeDesign&&category.equals("HANDOVER")))continue;
            if(category.equals("SAMPLE")&&!photoIds.contains(id))continue;
            var bucket=obj(doc,"files");
            if(bucket.has(id)){
                var existing=(ObjectNode)bucket.get(id);
                assign(existing,skuId);
                if(dimensions.contains(id))existing.put("kind","尺寸图");
                continue;
            }
            String mediaType=raw.get("mediaType").toString();
            String kind=dimensions.contains(id)?"尺寸图":category.equals("SOURCE")?"源稿":category.equals("DESIGN")?"设计图":photoIds.contains(id)?"实拍":category.equals("HANDOVER")?"交接附件":"产品图";
            var f=asset(id,raw.get("name").toString(),mediaType,kind,skuId).put("project",projectId).put("version",design.sequence()).put("size",((Number)raw.get("sizeBytes")).longValue());
            bucket.set(id,f);
        }
        check(doc.path("files").has(mainFileId),"识别图必须来自本款正式资料，不能使用竞品参考图");
        for(String fileId:dimensions)
            check(strings(doc.path("files").path(fileId).path("skus")).contains(skuId),"确认尺寸图交接失败，请重新核对本款资料");
        for(JsonNode listing:skuDoc.path("listings"))for(String key:strings(listing.path("fileIds")))usable(doc,key,skuId);
        save(productId,skuId,lib,"定样交接 · 图纸 V"+design.sequence()+"，已关联本款文件"+(includeListing?"及上架草稿":""),uuid(),hash(projectId+styleId),actor);
    }
    private List<String> scope(String p,ObjectNode input,String sku){
        var ids=strings(input.path("skus"));
        if(ids.isEmpty())ids=List.of(sku);
        check(ids.size()<=200,"适用款式过多");
        for(String id:ids)check(products.findSku(p,id).isPresent(),"所选 SKU 不属于本产品");
        return ids.stream().distinct().toList();
    }
    private static void setScope(ObjectNode f,boolean all,List<String> ids){
        f.put("all",all);var list=f.putArray("skus");ids.forEach(list::add);
    }
    private void changeScope(ObjectNode doc,ObjectNode target,String p,String sku,ObjectNode input){
        var ids=scope(p,input,sku);boolean all=input.path("all").asBoolean();
        String id=text(target,"id");
        if(!all)doc.path("skus").fields().forEachRemaining(entry->{
            if(ids.contains(entry.getKey()))return;
            check(!id.equals(text(entry.getValue(),"erp")),"其他款式仍使用该识别图，请先更换");
            for(JsonNode site:entry.getValue().path("listings"))check(!strings(site.path("fileIds")).contains(id),"该文件仍用于其他款式的上架资料");
        });
        setScope(target,all,ids);
    }
    private String importListing(String product,String sku,ObjectNode doc,ObjectNode detail,ObjectNode data,AuthenticatedActor actor){
        String market=site(data),receiptId=required(data,"handoverId",36);
        check(!detail.path("listings").has(market),"当前站点已有资料，不能覆盖");
        var receipt=db.sql("SELECT receipt_json FROM development_style_handover WHERE id=:id AND product_id=:p AND sku_id=:s")
                .param("id",receiptId).param("p",product).param("s",sku).query(String.class).optional().map(work::decode)
                .orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"未找到本款的定样交接记录"));
        String project=required(receipt,"projectId",36),style=required(receipt,"styleId",36);
        check(!receipt.path("includeListing").asBoolean()&&project.equals(text(detail,"projectId"))
                &&style.equals(text(detail,"styleId"))&&text(receipt,"sampleId").equals(text(detail,"sampleId"))
                &&text(receipt,"designId").equals(text(detail,"designId")),"请核对本款当前交接来源");
        work.project(project,false);
        // SAVE_LISTING freezes this style at handover. Take only the last revision for the selected market.
        var source=work.records(project,"LISTING").stream().map(Entry::document)
                .filter(r->style.equals(text(r,"styleId"))&&market.equals(text(r,"market"))).findFirst()
                .orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"本款在所选站点没有可带入的开发资料"));
        var draft=listing(source,false).put("by",actor.displayName());
        var bucket=obj(doc,"files");
        var available=work.files(project);
        for(String id:strings(draft.path("fileIds"))){
            var raw=available.stream().filter(f->id.equals(f.get("id"))).findFirst()
                    .orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"原上架素材已不可用，请核对开发资料"));
            String category=raw.get("category").toString(),owner=Objects.toString(raw.get("styleId"),""),mime=raw.get("mediaType").toString();
            check(Set.of("PRODUCT","HANDOVER").contains(category)&&(owner.isBlank()||style.equals(owner)),"仅可带入本款或共用的上架资料");
            check(!id.equals(text(draft,"mainId"))||mime.startsWith("image/"),"原上架主图格式不正确");
            if(bucket.has(id)){
                var existing=file(doc,id);
                check(project.equals(text(existing,"project"))&&!existing.path("draft").asBoolean()&&!existing.path("historical").asBoolean(),"原素材已有版本变动，请核对产品资料");
                assign(existing,sku);
            }else{
                String kind=category.equals("HANDOVER")?"交接附件":"产品图";
                var item=asset(id,raw.get("name").toString(),mime,kind,sku).put("project",project)
                        .put("version",receipt.path("designVersion").asInt()).put("size",((Number)raw.get("sizeBytes")).longValue());
                bucket.set(id,item);
            }
        }
        obj(detail,"listings").set(market,draft);
        return market+" 站 · 从定样交接补带上架草稿";
    }
    private String mutate(String p,String sku,ObjectNode doc,String action,ObjectNode data,AuthenticatedActor actor) throws IOException{
        ObjectNode detail=obj(obj(doc,"skus"),sku);
        switch(action){
            case "SCOPE" -> {
                var item=usable(doc,required(data,"id",36),sku);
                check(!item.path("historical").asBoolean(),"历史资料的适用范围不可改写");
                for(var other:doc.path("files"))check(!text(item,"id").equals(text(other,"previous"))||!other.path("draft").asBoolean(),"该资料有待确认新版，请先核对新版");
                changeScope(doc,item,p,sku,data);
                return "调整适用款式 · "+text(item,"name");
            }
            case "ORDER" -> {
                var ids=strings(data.path("ids"));
                check(ids.size()<=500&&new HashSet<>(ids).size()==ids.size(),"排序无效");
                for(String key:ids)usable(doc,key,sku);
                detail.set("order",data.path("ids"));return "调整本款图库排序";
            }
            case "ERP_IMAGE" -> {
                String key=required(data,"id",36);var f=usable(doc,key,sku);
                check(text(f,"media").startsWith("image/"),"请选择图库图片");
                var source=resolve(p,f,false);
                String asset=images.importSku(source.name,Files.readAllBytes(source.path),actor);
                gateway.setCover(p,sku,asset,actor);
                detail.put("erp",key).put("erpAssetId",asset);return "设置 ERP 识别图 · "+source.name;
            }
            case "IMPORT_LISTING" -> {return importListing(p,sku,doc,detail,data,actor);}
            case "LISTING" -> {
                String market=site(data);
                var entry=listing(data,data.path("complete").asBoolean());
                for(String key:strings(entry.path("fileIds"))){
                    var f=usable(doc,key,sku);
                    if(key.equals(text(entry,"mainId")))check(text(f,"media").startsWith("image/"),"主图必须为图片");
                }
                var listings=obj(detail,"listings");
                if(listings.has(market)){
                    var prior=listings.get(market).deepCopy();
                    var history=array(obj(detail,"listingHistory"),market);history.add(prior);
                }
                entry.put("by",actor.displayName());listings.set(market,entry);
                return market+" 站 · "+(entry.path("complete").asBoolean()?"核对并定稿":"保存上架草稿");
            }
            case "DISCARD" -> {
                String key=required(data,"id",36);
                var draft=file(doc,key);
                check(draft.path("draft").asBoolean()&&applies(draft,sku),"只能舍弃本款适用的新版草稿");
                var current=usable(doc,required(draft,"previous",36),sku);
                check(!current.path("historical").asBoolean(),"正式版已更新，请核对最新版本");
                // Remove the pending reference only. Stored files, released revisions and audit events remain intact.
                obj(doc,"files").remove(key);
                return "舍弃 V"+draft.path("version").asInt()+" 草稿 · "+text(draft,"name");
            }
            case "ACTIVATE" -> {
                var f=file(doc,required(data,"id",36));
                check(f.path("draft").asBoolean()&&applies(f,sku),"请核对新版草稿");
                var prev=usable(doc,required(f,"previous",36),sku);
                check(!prev.path("historical").asBoolean(),"正式版已更新，请核对最新版本");
                f.put("all",prev.path("all").asBoolean());f.set("skus",prev.path("skus").deepCopy());
                prev.put("historical",true);f.put("draft",false).put("approvedBy",actor.displayName());
                return "确认启用 V"+f.path("version").asInt()+" · "+text(f,"name");
            }
            case "ADD" -> {
                String key=required(data,"id",36);
                var row=db.sql("SELECT original_name,media_type,size_bytes FROM product_library_file WHERE id=:i AND product_id=:p AND uploaded_by=:a")
                    .param("i",key).param("p",p).param("a",actor.userId()).query().listOfRows().stream().findFirst();
                check(row.isPresent()&&!doc.path("files").has(key),"上传记录不存在或已加入图库");
                var raw=row.get();String name=raw.get("original_name").toString();
                String kind=required(data,"kind",32);
                check(Set.of("产品图","场景图","尺寸图","实拍","设计图","工艺说明","包装资料","说明书","源稿","上架视频","交接附件").contains(kind),"请选择有效的资料类型");
                var file=asset(key,name,raw.get("media_type").toString(),kind,sku).put("size",((Number)raw.get("size_bytes")).longValue());
                var parent=text(data,"previous");
                if(!parent.isBlank()){
                    var prior=usable(doc,parent,sku);check(!prior.path("historical").asBoolean(),"请从当前正式版更新");
                    for(var item:doc.path("files"))check(!parent.equals(text(item,"previous"))||!item.path("draft").asBoolean(),"已有待确认版本");
                    file.put("previous",parent).put("draft",true).put("group",text(prior,"group")).put("kind",text(prior,"kind"))
                        .put("version",prior.path("version").asInt()+1).put("note",required(data,"note",1000)).put("all",prior.path("all").asBoolean());
                    file.set("skus",prior.path("skus").deepCopy());
                }else setScope(file,data.path("all").asBoolean(),scope(p,data,sku));
                obj(doc,"files").set(key,file);
                return (parent.isBlank()?"新增资料":"保留新版草稿")+" · "+name;
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"未知资料操作");
        }
    }
    Map<String,Object> command(String p,Request request,AuthenticatedActor actor) throws IOException{
        check(request.requestId!=null&&request.requestId.matches("[a-fA-F0-9-]{36}")&&request.action!=null&&request.data!=null&&request.skuId!=null,"请补全资料请求");
        check(request.data.toString().length()<=250000,"请分批保存");
        Library lib=current(p,true);
        String fingerprint=hash(p+":"+request.skuId+":"+actor.userId()+":"+request.revision+":"+request.action+":"+request.data);
        var prior=db.sql("SELECT fingerprint FROM product_library_event WHERE id=:i").param("i",request.requestId).query(String.class).optional();
        if(prior.isPresent()){check(prior.get().equals(fingerprint),"请勿重复使用操作标识");return read(p);}
        if(lib.revision()!=request.revision)throw new ResponseStatusException(HttpStatus.CONFLICT,"资料已更新，请刷新并核对后再保存");
        check(products.findById(p).filter(ProductLookup.ProductReference::active).isPresent()&&products.findSku(p,request.skuId).filter(ProductLookup.SkuReference::active).isPresent(),"请维护本产品下启用的款式");
        String message=mutate(p,request.skuId,lib.document,request.action,request.data,actor);
        save(p,request.skuId,lib,message,request.requestId,fingerprint,actor);return read(p);
    }
    Download binary(String p,String id,boolean thumb) throws IOException{
        check(products.findById(p).isPresent(),"产品不存在");return resolve(p,file(current(p,false).document,id),thumb);
    }
    private Download resolve(String p,JsonNode file,boolean thumb) throws IOException{
        String id=text(file,"id"),project=text(file,"project"),mime=text(file,"media");
        if(thumb)check(mime.startsWith("image/"),"没有预览图");
        Path path=project.isBlank()?files.libraryPath(id,thumb):files.retained(project,id,thumb);
        return new Download(path,thumb?"image/jpeg":mime,text(file,"name"));
    }
    String upload(String p,String name,InputStream input,AuthenticatedActor actor) throws IOException{
        check(products.findById(p).isPresent(),"产品不存在");
        check(name!=null&&!name.isBlank()&&name.length()<=240&&name.chars().noneMatch(c->c<32||c=='/'||c==92),"文件名无效");
        String key=uuid();var path=files.path(key,".library");
        String media;long size;
        try{
            try(var out=Files.newOutputStream(path,StandardOpenOption.CREATE_NEW)){
                byte[] bytes=new byte[65536];int count;size=0;
                while((count=input.read(bytes))!=-1){size+=count;check(size<=200L*1024*1024,"文件不能超过 200 MB");out.write(bytes,0,count);}
            }
            media=DevelopmentFiles.media(name,size);
            files.storeLibrary(key,path,media);
            db.sql("INSERT INTO product_library_file(id,product_id,original_name,media_type,size_bytes,uploaded_by) VALUES(:i,:p,:n,:m,:s,:a)")
                .param("i",key).param("p",p).param("n",name).param("m",media).param("s",size).param("a",actor.userId()).update();
        }catch(IOException|RuntimeException ex){Files.deleteIfExists(path);Files.deleteIfExists(files.path(key,".library-thumb"));throw ex;}
        return key;
    }
}
