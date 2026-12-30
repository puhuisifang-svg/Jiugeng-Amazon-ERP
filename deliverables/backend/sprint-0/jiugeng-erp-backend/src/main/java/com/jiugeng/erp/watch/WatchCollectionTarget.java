package com.jiugeng.erp.watch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    private final JdbcClient jdbc;
    private final WatchRepository repository;
    private final ObjectMapper mapper;
    WatchCollectionTarget(JdbcClient jdbc,WatchRepository repository,ObjectMapper mapper){
        this.jdbc=jdbc;this.repository=repository;this.mapper=mapper;
    }
    public String kind(){return "STORE";}
    public CollectionAdapter.Target prepare(String id){
        repository.lockStore(id);
        var store=repository.store(id).orElseThrow();
        if(!store.status().equals("ACTIVE"))throw new ResponseStatusException(HttpStatus.CONFLICT,"店铺已暂停");
        return new CollectionAdapter.Target(kind(),id,store.storeKey(),store.version());
    }
    @Override public Reading read(CollectionAdapter adapter,CollectionAdapter.Target target,String job,boolean lastAttempt){
        if(!WatchSupplement.SOURCE.equals(adapter.provider()))throw bad("仅支持鸥鹭巡店");
        var result=adapter.collect(target,job);
        String warning=result.fields().path("warning").asText("");
        String note="鸥鹭核实 "+result.fields().path("itemCount").asInt()+" 件 · "+result.fields().path("pageCount").asInt()+" 页";
        return new Reading(adapter.provider(),result,warning.isBlank()?note:note+" · "+warning,!warning.isBlank());
    }
    public String apply(CollectionAdapter.Target target,String provider,String job,CollectionAdapter.Observation o){
        if(!WatchSupplement.SOURCE.equals(provider))throw bad("仅支持鸥鹭巡店");
        var products=o.fields().path("products");
        int pages=o.fields().path("pageCount").asInt(),count=o.fields().path("itemCount").asInt();
        if(!products.isArray()||products.isEmpty()||products.size()>300||products.size()!=count||pages<1||pages>3)
            throw bad("巡店结果不完整");
        var last=jdbc.sql("SELECT observed_at FROM watch_auto_baseline WHERE store_id=:id AND provider=:source")
            .param("id",target.id()).param("source",provider).query((r,n)->r.getTimestamp(1).toInstant()).optional();
        if(last.isPresent()&&o.observedAt().isBefore(last.get()))return "";
        // All historical providers and promoted imports participate, irrespective of later absence.
        var known=repository.knownAsins(target.id());
        // A retry can reuse page one but recover page two. Only an identical window is a no-op.
        if(last.isPresent()&&last.get().equals(o.observedAt())){
            boolean found=false;
            for(var item:products)if(!known.contains(item.path("asin").asText())){found=true;break;}
            if(!found)return "";
        }
        boolean seed=known.isEmpty()&&last.isEmpty();
        var day=o.observedAt().atZone(ZoneId.of("America/Los_Angeles")).toLocalDate();
        repository.insertRun(job,target.id(),job,job,"SUCCEEDED",count,count,pages,true,job,
            "COMPLETE","PROMOTED","OALUR_INCREMENT",o.observedAt(),"SYSTEM");
        int events=0,added=0,unknown=0;
        var seen=new HashSet<String>();
        for(var item:products){
            String asin=item.path("asin").asText("");
            if(!asin.matches("[A-Z0-9]{10}")||!seen.add(asin))throw bad("商品标识无效或重复");
            if(known.contains(asin))continue;
            LocalDate listed=null;
            try{listed=LocalDate.parse(item.path("listedAt").asText(""));}
            catch(DateTimeException ignored){/* A missing date is not a launch. */}
            if(listed!=null&&listed.isAfter(day))listed=null;
            String type=seed?"BASELINE":listed==null?"UNKNOWN":listed.isBefore(day.minusDays(29))?"BACKFILL":"RECENT";
            String title=WatchSupplement.title(asin,item.path("title").asText(""));
            insert(target.id(),job,asin,title,item,o.observedAt(),type,listed);
            added++;
            if("UNKNOWN".equals(type))unknown++;
            if("RECENT".equals(type)||"UNKNOWN".equals(type)){
                String eventId=UUID.randomUUID().toString();
                String key=UUID.nameUUIDFromBytes((target.id()+":"+asin).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
                repository.insertEvent(eventId,key,target.id(),job,asin,title,o.observedAt());
                boolean recent="RECENT".equals(type);
                jdbc.sql("UPDATE watch_new_product_event SET novelty_status=:status,novelty_reason=:reason WHERE id=:id")
                    .param("status",recent?"SUSPECTED":"PENDING")
                    .param("reason",recent?"鸥鹭参考上架日期 "+listed+"，近 30 天内，未核实首发":"本店首次发现，鸥鹭未提供有效上架日期")
                    .param("id",eventId).update();
                events++;
            }
        }
        var coverage=mapper.createObjectNode().put("inventoryComplete",false).put("pageCount",pages)
            .put("itemCount",count).put("added",added).put("opportunities",events)
            .put("known",count-added).put("recent",events-unknown).put("unknownDate",unknown)
            .put("backfill",seed?0:added-events).put("baseline",seed?added:0)
            .put("coverage","OALUR_BUY_BOX_WINDOW").put("warning",o.fields().path("warning").asText(""));
        for(String key:List.of("received","unverified","discarded","duplicates"))
            if(o.fields().has(key))coverage.set(key,o.fields().get(key));
        jdbc.sql("UPDATE watch_run SET adapter_name=:provider,coverage_json=:coverage WHERE id=:id")
            .param("coverage",coverage.toString()).param("provider",provider).param("id",job).update();
        jdbc.sql(last.isEmpty()?"INSERT INTO watch_auto_baseline(store_id,provider,observed_at) VALUES(:id,:source,:at)"
            :"UPDATE watch_auto_baseline SET observed_at=:at WHERE store_id=:id AND provider=:source")
            .param("id",target.id()).param("source",provider).param("at",Timestamp.from(o.observedAt())).update();
        return events==0?"":"本店首次发现 "+events+" 件待看商品";
    }
    private void insert(String store,String job,String asin,String title,JsonNode item,Instant at,String type,LocalDate listed){
        var price=item.path("price").isNumber()?item.path("price").decimalValue():null;
        if(price!=null&&(price.signum()<0||price.precision()-price.scale()>12))price=null;
        String image=item.path("imageUrl").asText("");
        String parent=item.path("parent").asText("");
        var count=item.path("ratingCount");
        String rating=item.path("rating").asText("");
        jdbc.sql("""
            INSERT INTO watch_presence(store_id,provider,asin,title,first_at,last_at,last_run_id,
                listing_date,parent_asin,discovery,sales_30,image_url,price,price_type,rating,rating_count)
            VALUES(:store,'oalur-us',:asin,:title,:at,:at,:job,:listed,:parent,:type,:sales,:image,:price,:priceType,:rating,:count)
            """).param("store",store).param("asin",asin).param("title",title).param("at",Timestamp.from(at)).param("job",job)
            .param("listed",listed).param("parent",parent.matches("[A-Z0-9]{10}")?parent:null).param("type",type)
            .param("sales",item.path("sales30").isIntegralNumber()&&item.path("sales30").asLong()>=0?item.path("sales30").asLong():null,java.sql.Types.BIGINT)
            .param("image",image.startsWith("https://")&&image.length()<=2000?image:null)
            .param("price",price).param("priceType",price==null?null:"FEATURED")
            .param("rating",rating.isBlank()||rating.length()>100?null:rating)
            .param("count",count.isIntegralNumber()&&count.canConvertToInt()&&count.asInt()>=0?count.asInt():null,java.sql.Types.INTEGER).update();
    }
    private ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
