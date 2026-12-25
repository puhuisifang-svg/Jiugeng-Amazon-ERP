package com.jiugeng.erp.watch;

import com.fasterxml.jackson.databind.JsonNode;
import com.jiugeng.erp.collection.CollectionAdapter;
import com.jiugeng.erp.collection.CollectionTarget;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component @Profile("!mock")
class WatchCollectionTarget implements CollectionTarget {
    private final JdbcClient jdbc;private final WatchRepository repository;private final com.fasterxml.jackson.databind.ObjectMapper mapper;
    private final WatchSupplement supplement;
    WatchCollectionTarget(JdbcClient jdbc,WatchRepository repository,com.fasterxml.jackson.databind.ObjectMapper mapper,WatchSupplement supplement){this.supplement=supplement;this.jdbc=jdbc;this.repository=repository;this.mapper=mapper;}
    @Override public Reading read(CollectionAdapter adapter,CollectionAdapter.Target target,String job,boolean lastAttempt){
        return supplement.read(adapter,target,job,lastAttempt);
    }
    public String kind(){return "STORE";}
    public CollectionAdapter.Target prepare(String id){
        repository.lockStore(id);var store=repository.store(id).orElseThrow();
        if(!store.status().equals("ACTIVE"))throw new ResponseStatusException(HttpStatus.CONFLICT,"店铺已暂停");
        return new CollectionAdapter.Target(kind(),id,store.storeKey(),store.version());
    }
    public String apply(CollectionAdapter.Target target,String provider,String job,CollectionAdapter.Observation o){
        return applyWindow(target,provider,job,o,false);
    }
    // A seller page may contain additional verified ASINs. Record them under their own source
    // and clock, while sharing the one job/run and preserving the primary item count.
    String applyAdditional(CollectionAdapter.Target target,String job,JsonNode extra){
        if(extra==null||!extra.hasNonNull("observedAt")||extra.path("products").isEmpty())return "";
        var observation=new CollectionAdapter.Observation(Instant.parse(extra.path("observedAt").asText()),"COMPLETE",true,extra);
        return applyWindow(target,WatchSupplement.SOURCE,job,observation,true);
    }
    private String applyWindow(CollectionAdapter.Target target,String provider,String job,CollectionAdapter.Observation o,boolean additional){
        JsonNode products=o.fields()==null?null:o.fields().get("products");
        if(products==null||!products.isArray()||products.isEmpty()||products.size()>10000)throw bad("店铺完整商品集合无效或为空");
        var seen=new LinkedHashMap<String,String>();
        for(JsonNode product:products){String asin=product.path("asin").asText(),title=product.path("title").asText();
            if(!asin.matches("[A-Z0-9]{10}")||title.isBlank()||title.length()>300||seen.put(asin,title)!=null)throw bad("商品标识、标题或去重契约不完整");
        }
        int pages=o.fields().path("pageCount").asInt(0),items=o.fields().path("itemCount").asInt(-1);
        if(pages<=0||items!=seen.size())throw bad("页数或商品总数与完整集合不一致");
        var last=jdbc.sql("SELECT observed_at FROM watch_auto_baseline WHERE store_id=:id AND provider=:source").param("id",target.id()).param("source",provider).query((r,n)->r.getTimestamp(1).toInstant()).optional();
        if(last.isPresent()&&!o.observedAt().isAfter(last.get()))return "";
        // Never turn a cached seller page from before a primary snapshot into a new discovery.
        var latest=jdbc.sql("SELECT MAX(observed_at) FROM watch_auto_baseline WHERE store_id=:id")
            .param("id",target.id()).query((r,n)->r.getTimestamp(1)).optional();
        boolean fallback=WatchSupplement.SOURCE.equals(provider);
        if(fallback&&!additional&&latest.isPresent()&&!o.observedAt().isAfter(latest.get().toInstant()))return "";
        boolean established=last.isPresent()||!additional&&latest.isPresent()&&(fallback||jdbc.sql(
            "SELECT COUNT(*) FROM watch_auto_baseline WHERE store_id=:id AND provider<>:fallback")
            .param("id",target.id()).param("fallback",WatchSupplement.SOURCE).query(Long.class).single()>0);
        var known=new HashSet<>(jdbc.sql("SELECT asin FROM watch_presence WHERE store_id=:id")
            .param("id",target.id()).query(String.class).list());
        boolean inventoryComplete=!WatchSupplement.WINDOW_SOURCES.contains(provider)&&o.fields().path("inventoryComplete").asBoolean(true);
        String runId=job;
        if(!additional){
            repository.insertRun(runId,target.id(),job,job,"SUCCEEDED",seen.size(),seen.size(),pages,true,job,"COMPLETE","PROMOTED",fallback?"OALUR_BUY_BOX_WINDOW":"EXTERNAL_COMPLETE",o.observedAt(),"SYSTEM");
            var coverage=mapper.createObjectNode().put("inventoryComplete",inventoryComplete).put("pageCount",pages).put("itemCount",items).put("coverage",o.fields().path("coverage").asText("ADAPTER_CONTRACT"));
            for(var key:List.of("primaryFailure","oalurProducts","incompleteProducts"))
                if(o.fields().has(key))coverage.set(key,o.fields().get(key));
            if(o.fields().has("oalurWindow")){
                var extra=o.fields().path("oalurWindow");
                coverage.put("oalurOtherMatches",extra.path("itemCount").asInt()).put("oalurObservedAt",extra.path("observedAt").asText());
            }
            if(o.fields().has("visitedPages"))coverage.set("visitedPages",o.fields().get("visitedPages"));
            jdbc.sql("UPDATE watch_run SET adapter_name=:provider,coverage_json=:coverage WHERE id=:id").param("coverage",coverage.toString()).param("provider",provider).param("id",runId).update();
        }
        // Automatic snapshots are isolated from MANUAL store baselines and prior manual source history.
        var existing=new HashSet<>(jdbc.sql("SELECT asin FROM watch_presence WHERE store_id=:id AND provider=:source").param("id",target.id()).param("source",provider).query(String.class).list());
        int events=0;LocalDate day=o.observedAt().atZone(ZoneId.of("America/Los_Angeles")).toLocalDate();
        for(var entry:seen.entrySet()){
            if(existing.contains(entry.getKey()))jdbc.sql("UPDATE watch_presence SET title=CASE WHEN :preserveTitle THEN title ELSE :title END,last_at=:at,missing_count=0,missing_day=NULL,missing_at=NULL,last_run_id=:run WHERE store_id=:id AND provider=:source AND asin=:asin")
                .param("preserveTitle",WatchSupplement.missing(entry.getKey(),"title",entry.getValue())).param("title",entry.getValue()).param("at",Timestamp.from(o.observedAt())).param("run",runId).param("id",target.id()).param("source",provider).param("asin",entry.getKey()).update();
            else {
                jdbc.sql("INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id) VALUES(:id,:source,:asin,:title,:at,:at,:run)")
                    .param("id",target.id()).param("source",provider).param("asin",entry.getKey()).param("title",entry.getValue()).param("at",Timestamp.from(o.observedAt())).param("run",runId).update();
                if(established&&!known.contains(entry.getKey())){
                    String key=target.id()+":"+entry.getKey();
                    try { key=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
                    catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
                    if(jdbc.sql("SELECT COUNT(*) FROM watch_new_product_event WHERE store_id=:id AND asin=:asin").param("id",target.id()).param("asin",entry.getKey()).query(Long.class).single()==0){
                        repository.insertEvent(UUID.randomUUID().toString(),key,target.id(),runId,entry.getKey(),entry.getValue(),o.observedAt());events++;
                    }
                }
            }
        }
        for(JsonNode product:products){
            String image=product.path("imageUrl").asText(null),rating=product.path("rating").asText(null);
            if(image!=null&&(!image.startsWith("https://")||image.length()>2000))image=null;
            if(rating!=null&&rating.length()>100)rating=null;
            var price=product.path("price").isNumber()?product.path("price").decimalValue():null;
            if(price!=null&&(price.signum()<0||price.compareTo(new java.math.BigDecimal("999999999999.99"))>0))price=null;
            String priceType=price==null?null:(product.path("priceType").asText().equals("OFFER_FROM")?"OFFER_FROM":"FEATURED");
            var count=product.path("ratingCount");
            Integer ratingCount=count.isIntegralNumber()&&count.canConvertToInt()&&count.asInt()>=0?count.asInt():null;
            jdbc.sql("UPDATE watch_presence SET image_url=COALESCE(:image,image_url),price=COALESCE(:price,price),price_type=COALESCE(:priceType,price_type),rating=CASE WHEN :unrated THEN NULL ELSE COALESCE(:rating,rating) END,rating_count=CASE WHEN :hasStars THEN :ratingCount ELSE COALESCE(:ratingCount,rating_count) END WHERE store_id=:store AND provider=:source AND asin=:asin")
                .param("unrated",Integer.valueOf(0).equals(ratingCount)).param("hasStars",rating!=null).param("ratingCount",ratingCount,java.sql.Types.INTEGER)
                .param("image",image).param("priceType",priceType).param("price",price).param("rating",rating).param("store",target.id()).param("source",provider).param("asin",product.path("asin").asText()).update();
        }
        String observedName=o.fields().path("storeName").asText("").trim();
        if(!observedName.isEmpty()&&observedName.length()<=200)
            jdbc.sql("UPDATE watch_store SET store_name=:name,updated_at=CURRENT_TIMESTAMP WHERE id=:id AND store_name=store_key")
                .param("name",observedName).param("id",target.id()).update();
        int missing=0;
        // Public search coverage cannot establish absence from a seller inventory.
        for(String asin:existing)if(inventoryComplete&&!seen.containsKey(asin)){
            var prior=jdbc.sql("SELECT missing_count,missing_day FROM watch_presence WHERE store_id=:id AND provider=:source AND asin=:asin").param("id",target.id()).param("source",provider).param("asin",asin).query((r,n)->new Object[]{r.getInt(1),r.getDate(2)}).single();
            java.sql.Date previous=(java.sql.Date)prior[1];int count=(Integer)prior[0];
            if(previous==null||day.isAfter(previous.toLocalDate())){count++;if(count==2)missing++;
                jdbc.sql("UPDATE watch_presence SET missing_count=:count,missing_day=:day,missing_at=COALESCE(missing_at,:at),last_run_id=:run WHERE store_id=:id AND provider=:source AND asin=:asin")
                    .param("count",count).param("day",day).param("at",Timestamp.from(o.observedAt())).param("run",runId).param("id",target.id()).param("source",provider).param("asin",asin).update();
            }
        }
        if(last.isEmpty())jdbc.sql("INSERT INTO watch_auto_baseline(store_id,provider,observed_at) VALUES(:id,:source,:at)").param("id",target.id()).param("source",provider).param("at",Timestamp.from(o.observedAt())).update();
        else jdbc.sql("UPDATE watch_auto_baseline SET observed_at=:at WHERE store_id=:id AND provider=:source").param("id",target.id()).param("source",provider).param("at",Timestamp.from(o.observedAt())).update();
        String message=events+missing>0?"店铺发现 "+events+" 个首次发现商品、"+missing+" 个疑似下架商品":"";
        if(!additional&&!fallback&&o.fields().has("oalurWindow")){
            String extra=applyAdditional(target,job,o.fields().get("oalurWindow"));
            if(!extra.isBlank())return message.isBlank()?extra:message+"。鸥鹭另有记录，"+extra;
        }
        return message;
    }
    private ResponseStatusException bad(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
}
