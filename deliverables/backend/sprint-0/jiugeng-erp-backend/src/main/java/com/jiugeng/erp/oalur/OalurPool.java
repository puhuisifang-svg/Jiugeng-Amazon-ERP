package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import static com.jiugeng.erp.oalur.OalurChannel.*;
import static com.jiugeng.erp.oalur.MarketQuery.*;

@Service @Profile("!mock")
class OalurPool {
    enum Mode { SMART, MISSING, FORCE, LOCAL }
    record Result(String state,JsonNode data,String observedAt,String expiresAt,String note,int requests,
                  @com.fasterxml.jackson.annotation.JsonIgnore JsonNode observed){
        Result(String state,JsonNode data,String observedAt,String expiresAt,String note,int requests){
            this(state,data,observedAt,expiresAt,note,requests,null);
        }
    }
    private final JdbcClient db;
    private final OalurStore store;
    private final MarketGateway gateway;
    private final ObjectMapper json;
    private final ConcurrentMap<String,CompletableFuture<Result>> pending=new ConcurrentHashMap<>();
    OalurPool(JdbcClient db,OalurStore store,MarketGateway gateway,ObjectMapper json){
        this.db=db;this.store=store;this.gateway=gateway;this.json=json;
    }
    // The backfill requires the schema created by Flyway, unlike configuration-only startup.
    @Bean
    @ConditionalOnProperty(name="spring.flyway.enabled", havingValue="true", matchIfMissing=true)
    ApplicationRunner oalurPoolBackfill(){
        return args -> backfill();
    }

    private void backfill(){
        store.seedWords();
        if(db.sql("SELECT COUNT(*) FROM oalur_workspace WHERE owner_id='SYSTEM' AND item_type='SEED'").query(Long.class).single()!=0)return;
        var rows=db.sql("""
            SELECT s.asin,s.payload,s.observed_at FROM oalur_snapshot s JOIN oalur_run r ON r.id=s.run_id
            WHERE r.channel='API' ORDER BY s.observed_at
            """).query((r,n)->new String[]{r.getString(1),r.getString(2),r.getString(3)}).list();
        for(var row:rows){
            var d=store.decode(row[1]);
            if("US".equals(d.path("site").asText())&&row[0].equals(d.path("asin").asText()))
                store.seed(row[0],d,Instant.parse(row[2]));
        }
        db.sql("""
           SELECT t.asin,t.updated_at FROM oalur_task t JOIN oalur_run r ON r.id=t.run_id
           WHERE r.channel='API' AND t.state='EMPTY' AND t.updated_at IS NOT NULL ORDER BY t.updated_at
           """).query((r,n)->new String[]{r.getString(1),r.getString(2)}).list().forEach(row->{
            var q=product("MARKET",row[0]);var old=store.find(q);var t=Instant.parse(row[1]);
            if(old==null||old.at()<t.getEpochSecond())store.absent(q,t,"上次同步暂无商品资料");
        });
        db.sql("INSERT INTO oalur_workspace(owner_id,item_type,item_key,payload,changed_at) VALUES('SYSTEM','SEED','snapshot','{}',:t)")
          .param("t",Instant.now().toString()).update();
    }
    // A detail reply can omit a still-valid sibling (e.g. fees). Once the old values
    // expire, keep them stale but respect the newer lookup's no-data retry window.
    private boolean recentDetailMiss(OalurStore.Row row,Map<String,Integer> ttl,long now){
        if(row.empty()!=null||row.data()==null||!DETAIL.contains(row.kind()))return false;
        long checked=row.data().path("_times").path("_detail").asLong();
        return checked>row.at()&&checked+ttl.get("EMPTY")*3600L>now
            &&OalurStore.expiry(row.kind(),checked,ttl)>now;
    }
    private boolean fetch(MarketQuery q,OalurStore.Row r,Mode mode,Map<String,Integer> ttl,long now){
        if(mode==Mode.LOCAL)return false;
        if(mode==Mode.FORCE)return true;
        if(r==null)return true;
        if(r.negative(now,ttl))return false;
        if(r.data()==null)return true;
        if(mode==Mode.MISSING)return false;
        if(!r.fresh(now,ttl)||r.empty()!=null)return !recentDetailMiss(r,ttl,now);
        if(q.kind().equals("FEES")||q.kind().equals("MARKET")){
            // A search summary can refresh price or FBA without returning sales or commission.
            var times=r.data().path("_times");
            long detail=times.path("_detail").asLong();
            var required=q.kind().equals("MARKET")?List.of("sales30"):List.of("commission","fbaFee");
            for(String field:required){
                long seen=times.path(field).asLong(r.data().hasNonNull(field)?r.at():0);
                if(OalurStore.expiry(q.kind(),Math.max(seen,detail),ttl)<=now)return true;
            }
        }
        if(q.kind().equals("MARKET")){
            for(String k:List.of("PROFILE","SIZE","FEES")){
                var other=store.find(product(k,q.asin()));
                if(other!=null&&other.data()!=null&&!other.negative(now,ttl)&&!other.fresh(now,ttl)
                    &&!recentDetailMiss(other,ttl,now))return true;
            }
        }
        return false;
    }
    private Result response(MarketQuery q,OalurStore.Row r,String state,String note,int calls,Map<String,Integer> ttl){
        JsonNode data=r==null||r.data()==null?null:r.data().deepCopy();
        if(data!=null)((ObjectNode)data).remove("_times");
        long at=r==null?0:r.at();
        Long expiry=r==null?null:r.empty()!=null?r.empty()+ttl.get("EMPTY")*3600L:OalurStore.expiry(q.kind(),at,ttl);
        return new Result(state,data,at==0?null:Instant.ofEpochSecond(at).toString(),
            expiry==null?null:Instant.ofEpochSecond(expiry).toString(),note,calls);
    }
    List<MarketQuery> requests(String asin,Extras x){
        var list=new ArrayList<MarketQuery>();
        list.add(product("MARKET",asin));
        if(x.monthly())list.add(product("MONTHLY",asin));
        if(x.dailyPoint())list.add(product("DAILY",asin));
        if(x.keywords())list.add(product("REVERSE",asin));
        return list;
    }
    int estimate(List<MarketQuery> list,Mode mode){
        var ttl=store.policy();long now=Instant.now().getEpochSecond();
        return list.stream().mapToInt(q->q.exact()?store.words.estimate(q,mode,ttl,now):fetch(q,store.find(q),mode,ttl,now)?1:0).sum();
    }
    Result load(MarketQuery q,Mode mode,String module,Supplier<Access> auth){
        if(q.exact())return store.words.load(q,mode,module,auth,gateway);
        String key=DETAIL.contains(q.kind())?product("MARKET",q.asin()).id():q.id();
        if(mode==Mode.LOCAL)return perform(q,mode,module,auth);
        var active=new CompletableFuture<Result>();
        CompletableFuture<Result> running;
        while((running=pending.putIfAbsent(key,active))!=null){
            try{
                var other=running.join();
                if(other.requests()==0){
                    // The leader only looked at its own cached group. Recheck our mode and fields.
                    pending.remove(key,running);
                    continue;
                }
                store.count(module,q.kind(),"JOIN");
                var local=perform(q,Mode.LOCAL,module,auth);
                return new Result(local.state(),local.data(),local.observedAt(),local.expiresAt(),other.state().equals("STALE")?other.note():local.note(),0);
            }catch(CompletionException e){if(e.getCause() instanceof RuntimeException cause)throw cause;throw e;}
        }
        try{
            var result=perform(q,mode,module,auth);active.complete(result);return result;
        }catch(RuntimeException e){active.completeExceptionally(e);throw e;}
        finally{pending.remove(key,active);}
    }
    private Result perform(MarketQuery q,Mode mode,String module,Supplier<Access> auth){
        var old=store.find(q);var ttl=store.policy();long now=Instant.now().getEpochSecond();
        // A seller search can return only the title or sales. Allow one real detail lookup for a
        // known gap, sharing the same negative cache, time limits and in-flight key as other modules.
        boolean watchGap=mode==Mode.SMART&&"WATCH".equals(module)&&DETAIL.contains(q.kind())
            &&old!=null&&old.data()!=null&&!old.negative(now,ttl)
            &&OalurStore.expiry(q.kind(),old.data().path("_times").path("_detail").asLong(),ttl)<=now;
        // Seller discovery has a daily clock independent of general market search cache policy.
        if(mode==Mode.SMART&&"WATCH".equals(module)&&"SEARCH".equals(q.kind())&&old!=null){
            var zone=ZoneId.of("Asia/Shanghai");
            long start=LocalDate.now(zone).atStartOfDay(zone).toEpochSecond();
            if(old.empty()!=null&&old.empty()>=start){
                store.count(module,q.kind(),"NEGATIVE");
                return response(q,old,"EMPTY",Objects.toString(old.note(),""),0,ttl);
            }
            if(old.at()>=start&&old.data()!=null&&old.empty()==null){
                store.count(module,q.kind(),"HIT");
                return response(q,old,"HIT","",0,ttl);
            }
            watchGap=true;
        }
        if(!watchGap&&!fetch(q,old,mode,ttl,now)){
            String state=old==null?"MISS":old.negative(now,ttl)?"EMPTY":old.empty()!=null||!old.fresh(now,ttl)?"STALE":"HIT";
            if(mode!=Mode.LOCAL)store.count(module,q.kind(),state.equals("EMPTY")?"NEGATIVE":"HIT");
            String note=old==null?"":Objects.toString(old.note(),"");
            if(state.equals("STALE")&&recentDetailMiss(old,ttl,now))
                note="最近一次详情未返回该项，已过期资料仅供参考，暂不重复查询";
            return response(q,old,state,note,0,ttl);
        }
        var login=auth.get();
        try{
            var result=gateway.fetch(login,q,Instant.now());
            var at=Instant.now();
            store.store(q,result,at,"WATCH".equals(module));
            var row=store.find(q);
            boolean any=DETAIL.contains(q.kind())?result.properties().stream().anyMatch(x->OalurStore.group(x.getKey()).equals(q.kind())):true;
            if(!any){
                store.count(module,q.kind(),"NO_DATA");
                return response(q,row,"EMPTY","该项暂无数据，已保存其他可用资料",1,ttl);
            }
            store.count(module,q.kind(),"SUCCESS");
            var r=response(q,row,"UPDATED","",1,ttl);
            return new Result(r.state,r.data,r.observedAt,r.expiresAt,r.note,1,result);
        }catch(Halt h){
            if(h instanceof OalurBudget.Exhausted)throw h;
            if(h.reason==Failure.EMPTY){
                store.noData(q,Instant.now(),h.detail,"WATCH".equals(module));
                store.count(module,q.kind(),"NO_DATA");
                return response(q,store.find(q),"EMPTY",h.detail,1,ttl);
            }
            store.count(module,q.kind(),"ERROR");
            if(old!=null&&old.data()!=null&&(h.reason==Failure.UNAVAILABLE||h.reason==Failure.LAYOUT||h.reason==Failure.BUSINESS))
                return response(q,old,"STALE",h.detail+"，保留上次资料",1,ttl);
            throw h;
        }
    }
    MarketQuery archive(String asin){
        return parse(json.createObjectNode().put("kind","ARCHIVE").put("asin",asin),json);
    }
    boolean needsProfile(String asin,String title,String image){
        var row=store.find(product("PROFILE",asin));
        JsonNode local=row==null||row.data()==null?json.createObjectNode():row.data();
        return ((title==null||title.isBlank()||asin.equalsIgnoreCase(title.strip()))&&!local.hasNonNull("title"))
            ||((image==null||image.isBlank())&&!local.hasNonNull("imageUrl"));
    }
    int archiveEstimate(String asin,String title,String image){
        return needsProfile(asin,title,image)?estimate(List.of(archive(asin)),Mode.SMART):0;
    }
    Reading collect(String asin,Extras x,Mode mode,Supplier<Access> auth){
        return collect(asin,x,mode,auth,asin,"",false);
    }
    Reading collect(String asin,Extras x,Mode mode,Supplier<Access> auth,String title,String image,boolean fallback){
        var out=json.createObjectNode().put("site","US").put("asin",asin);
        List<String> notes=new ArrayList<>();
        int requests=0;
        var observed=out.deepCopy();
        for(var q:requests(asin,x)){
            try{
                var result=load(q,mode,"SYNC",auth);
                requests+=result.requests();
                if(!result.note.isBlank())notes.add(result.note);
                if(result.observed instanceof ObjectNode patch)observed.setAll(patch);
                if(fallback&&q.kind().equals("MARKET")&&result.state.equals("EMPTY")&&needsProfile(asin,title,image)){
                    try{
                        var past=load(archive(asin),Mode.SMART,"SYNC",auth);
                        requests+=past.requests;
                        if(past.data!=null&&!Set.of("EMPTY","STALE").contains(past.state)){
                            for(var k:List.of("title","brand","imageUrl","listedAt","historicMonth","bullets"))
                                if(past.data.has(k))out.set(k,past.data.get(k));
                            notes.add("仅补上月缺失资料，不回填历史销量");
                        }else notes.add("上月暂无可补资料");
                    }catch(Halt h){
                        if(h.authentication()||h.reason==Failure.QUOTA||h.reason==Failure.RATE)throw h;
                        notes.add(h.detail);
                    }
                }
                if(result.data!=null&&!"EMPTY".equals(result.state)&&(!"STALE".equals(result.state)||mode==Mode.MISSING)){
                    var fields=(ObjectNode)result.data;
                    if(q.kind().equals("MARKET")){
                        var product=store.products(List.of(asin)).get(asin);
                        if(product!=null)for(String k:List.of("title","brand","bullets","imageUrl","dimensions","weight","listedAt","parent","commission","fbaFee"))
                            if(product.has(k))out.set(k,product.get(k));
                        if(product!=null)for(var key:product.path("stale"))
                            if("sales30".equals(key.asText()))fields.remove("sales30");
                    }
                    out.setAll(fields);
                }
            }catch(Halt h){
                if(h.authentication()||h.reason==Failure.QUOTA||h.reason==Failure.RATE||q.kind().equals("MARKET"))throw h;
                notes.add(h.detail);
            }
        }
        if(requests==0&&notes.isEmpty())notes.add("复用本地数据，未请求鸥鹭");
        return new Reading(out,String.join("，",notes),observed.size()>2?observed:null);
    }
}
