package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import static com.jiugeng.erp.oalur.MarketQuery.*;

@Component @Profile("!mock")
class OalurStore {
    private final JdbcClient db;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    final OalurWords words;
    OalurStore(JdbcClient db,ObjectMapper json,TransactionTemplate tx){this.db=db;this.json=json;this.tx=tx;words=new OalurWords(db,this,json);}
    void seedWords(){tx.executeWithoutResult(t->words.backfill());}
    static long expiry(String kind,long at,Map<String,Integer> ttl){
        int hours=ttl.get(kind);
        long until=at+hours*3600L;
        var day=Instant.ofEpochSecond(at).atZone(US).toLocalDate();
        if((kind.equals("DAILY")||kind.equals("MARKET"))&&hours==24)
            return Math.min(until,day.plusDays(1).atStartOfDay(US).toEpochSecond());
        if(kind.equals("MONTHLY"))
            return Math.min(until,day.withDayOfMonth(1).plusMonths(1).atStartOfDay(US).toEpochSecond());
        return until;
    }
    record Row(String kind,String asin,ObjectNode data,long at,Long empty,String note){
        boolean negative(long now,Map<String,Integer> ttl){return empty!=null&&empty+ttl.get("EMPTY")*3600L>now;}
        boolean fresh(long now,Map<String,Integer> ttl){
            return at>0&&data!=null&&expiry(kind,at,ttl)>now;
        }
    }
    ObjectNode decode(String s){
        if(s==null)return null;
        try{return (ObjectNode)json.readTree(s);}catch(Exception ex){throw new IllegalStateException("市场资料读取失败");}
    }
    Map<String,Integer> policy(){
        Map<String,Integer> m=new TreeMap<>();
        db.sql("SELECT kind,hours FROM oalur_policy").query((r,n)->{m.put(r.getString(1),r.getInt(2));return n;}).list();
        return m;
    }
    private Row row(java.sql.ResultSet r,int n)throws java.sql.SQLException{
        return new Row(r.getString("kind"),r.getString("asin"),decode(r.getString("payload")),r.getLong("received"),
            r.getObject("empty_at",Long.class),r.getString("note"));
    }
    Row find(MarketQuery q){return db.sql("SELECT * FROM oalur_pool WHERE cache_id=:id").param("id",q.id()).query(this::row).optional().orElse(null);}
    static String group(String field){
        return switch(field){
            case "title","brand","imageUrl","bullets","listedAt","parent","historicMonth" -> "PROFILE";
            case "dimensions","weight" -> "SIZE";
            case "commission","fbaFee" -> "FEES";
            case "monthly" -> "MONTHLY";
            case "daily","last1" -> "DAILY";
            case "keywords" -> "REVERSE";
            default -> "MARKET";
        };
    }
    static final Set<String> META=Set.of("site","source","observedAt","asOf","asin","channel","fieldTimes","stale","previous","errors","_times","buyBoxSellerId");
    private void put(MarketQuery q,ObjectNode value,long at,String empty){
        String payload=value==null?null:value.toString();
        var image=value==null?null:value.path("imageUrl").asText(null);
        db.sql("""
            INSERT INTO oalur_pool(cache_id,kind,subject,asin,payload,received,empty_at,note,image_url,query_json)
            VALUES(:id,:k,:s,:a,:p,:at,:e,:note,:img,:params)
            ON DUPLICATE KEY UPDATE payload=COALESCE(:p,payload),received=CASE WHEN :at>0 THEN :at ELSE received END,
            empty_at=:e,note=:note,image_url=COALESCE(:img,image_url)
            """).param("id",q.id()).param("k",q.kind()).param("s",q.subject()).param("a",q.asin(),java.sql.Types.VARCHAR)
            .param("p",payload,java.sql.Types.LONGVARCHAR).param("at",payload==null?0L:at)
            .param("e",empty==null?null:at,java.sql.Types.BIGINT).param("note",empty,java.sql.Types.VARCHAR)
            .param("img",image,java.sql.Types.VARCHAR).param("params",q.params().toString()).update();
    }
    void absent(MarketQuery q,Instant time,String note){put(q,null,time.getEpochSecond(),note.substring(0,Math.min(note.length(),220)));}
    private void record(String asin,String kind,String date,long at,ObjectNode value){
        var combined=db.sql("SELECT payload FROM oalur_history WHERE asin=:a AND kind=:k AND day_key=:d")
            .param("a",asin).param("k",kind).param("d",date).query(String.class).optional().map(this::decode).orElseGet(json::createObjectNode);
        combined.setAll(value);
        db.sql("""
          INSERT INTO oalur_history(asin,day_key,kind,received,payload) VALUES(:a,:d,:k,:t,:p)
          ON DUPLICATE KEY UPDATE payload=:p,received=:t
          """).param("a",asin).param("d",date).param("k",kind).param("t",at).param("p",combined.toString()).update();
    }
    private void mergeProduct(String asin,ObjectNode data,long at,String source){
        var groups=new HashMap<String,ObjectNode>();
        data.fields().forEachRemaining(e->{
            if(!META.contains(e.getKey())&&!e.getValue().isNull())
                groups.computeIfAbsent(group(e.getKey()),k->json.createObjectNode()).set(e.getKey(),e.getValue());
        });
        var date=Instant.ofEpochSecond(at).atZone(US).toLocalDate();
        groups.forEach((kind,patch)->{
            var query=product(kind,asin);
            var old=find(query);
            if(old!=null&&old.at>at)return;
            var value=old==null||old.data==null?json.createObjectNode():old.data.deepCopy();
            var times=value.withObject("/_times");
            if(DETAIL.contains(source))times.put("_detail",at);
            if(kind.equals("MARKET")||kind.equals("DAILY")){
                String historyKind=source.equals("SEARCH")?"SEARCH":kind;
                record(asin,historyKind,date.toString(),at,patch);
            }
            if(kind.equals("DAILY")&&patch.has("last1"))patch.withObject("/daily").set(date.toString(),patch.get("last1"));
            if(kind.equals("PROFILE")&&!source.equals("ARCHIVE")&&patch.has("title")&&patch.has("imageUrl"))value.remove("historicMonth");
            patch.fields().forEachRemaining(f->{
                var k=f.getKey();
                if(source.equals("ARCHIVE")&&value.hasNonNull(k))return;
                if(k.equals("monthly")||k.equals("daily")){
                    var series=value.withObject("/"+k);
                    f.getValue().fields().forEachRemaining(point->{
                        series.set(point.getKey(),point.getValue());
                        if(k.equals("monthly"))record(asin,"MONTHLY",point.getKey(),at,json.createObjectNode().set("units",point.getValue()));
                    });
                    var keys=new TreeSet<String>();series.fieldNames().forEachRemaining(keys::add);
                    while(keys.size()>(k.equals("daily")?30:12))series.remove(keys.pollFirst());
                }else value.set(k,f.getValue());
                times.put(k,at);
            });
            put(query,value,at,null);
        });
    }
    synchronized void seed(String asin,ObjectNode data,Instant instant){
        tx.executeWithoutResult(t->mergeProduct(asin,data,instant.getEpochSecond(),"SEED"));
    }
    // One detail request covers all four groups. Preserve fresh siblings and historical field timestamps.
    private void missingGroups(MarketQuery q,ObjectNode value,Instant instant,String note,boolean keepObserved){
        var ttl=policy();
        long at=instant.getEpochSecond();
        for(String kind:DETAIL){
            if(value!=null&&value.properties().stream().anyMatch(e->group(e.getKey()).equals(kind)))continue;
            var other=product(kind,q.asin());
            var old=find(other);
            if((kind.equals(q.kind())&&!keepObserved)||old==null||!old.fresh(at,ttl))
                absent(other,instant,kind.equals(q.kind())?note:"本次商品详情未返回该项，保留历史值");
            else if(old.data()!=null){
                // A partial search result can lack commission or sales. Remember the detail attempt.
                var data=old.data().deepCopy();
                data.withObject("/_times").put("_detail",at);
                if(old.empty()==null)put(other,data,old.at(),null);
            }
        }
    }
    void noData(MarketQuery q,Instant instant,String note){noData(q,instant,note,false);}
    synchronized void noData(MarketQuery q,Instant instant,String note,boolean keepObserved){
        if(DETAIL.contains(q.kind()))tx.executeWithoutResult(t->missingGroups(q,null,instant,note,keepObserved));
        else absent(q,instant,note);
    }
    // Serialize only short local merges. Never hold a JDBC transaction over a remote request.
    void store(MarketQuery q,ObjectNode value,Instant instant){store(q,value,instant,false);}
    synchronized void store(MarketQuery q,ObjectNode value,Instant instant,boolean keepObserved){
        long at=instant.getEpochSecond();
        tx.executeWithoutResult(t->{
            if(PRODUCT.contains(q.kind())){
                mergeProduct(q.asin(),value,at,q.kind());
                if(DETAIL.contains(q.kind()))missingGroups(q,value,instant,"该项暂无数据，已保存其他可用资料",keepObserved);
            }
            else{
                put(q,value,at,null);
                if(q.kind().equals("WEEK")||q.kind().equals("MONTH")||q.exact()&&!value.has("_sources"))words.index(q,value,at);
                if(q.kind().equals("SEARCH"))for(var row:value.path("rows"))mergeProduct(row.path("asin").asText(),(ObjectNode)row,at,"SEARCH");
                if(q.kind().equals("ARCHIVE"))mergeProduct(q.asin(),value,at,"ARCHIVE");
                if(q.kind().equals("REVIEWS"))for(var r:value.path("rows")){
                    db.sql("""
                      INSERT INTO oalur_review(asin,is_parent,review_key,received,payload) VALUES(:a,:b,:id,:t,:p)
                      ON DUPLICATE KEY UPDATE received=:t,payload=:p
                      """).param("a",q.asin()).param("b",q.params().path("parent").asBoolean())
                        .param("id",r.path("id").asText()).param("t",at).param("p",r.toString()).update();
                }
            }
        });
    }
    void count(String module,String kind,String outcome){
        db.sql("""
          INSERT INTO oalur_usage(day_key,module_name,kind,outcome,hits) VALUES(:d,:m,:k,:o,1)
          ON DUPLICATE KEY UPDATE hits=hits+1
          """).param("d",LocalDate.now(ZoneId.of("Asia/Shanghai")).toString()).param("m",module).param("k",kind).param("o",outcome).update();
    }
    // A partial seller page and an attempted detail have different meanings. Batch-read the attempt
    // timestamps so a cached miss cannot monopolize the two single-item slots of a large store.
    Map<String,Set<String>> watchAttempts(Collection<String> ids,MarketQuery archive){
        var result=new HashMap<String,Set<String>>();
        var keys=List.copyOf(new LinkedHashSet<>(ids));
        var ttl=policy();long now=Instant.now().getEpochSecond();
        for(int i=0;i<keys.size();i+=500){
            var rows=db.sql("""
                SELECT * FROM oalur_pool WHERE asin IN (:ids) AND
                    (kind IN ('PROFILE','MARKET') OR (kind='ARCHIVE' AND query_json=:month))
                """).param("ids",keys.subList(i,Math.min(keys.size(),i+500)))
                .param("month",archive.params().toString()).query(this::row).list();
            for(var r:rows){
                long at=r.data==null?0:r.data.path("_times").path("_detail").asLong();
                if(r.negative(now,ttl)||(r.kind.equals("ARCHIVE")?r.fresh(now,ttl):expiry(r.kind,at,ttl)>now))
                    result.computeIfAbsent(r.asin,k->new HashSet<>()).add(r.kind);
            }
        }
        return result;
    }
    List<String> imageAsins(String url){
        return db.sql("SELECT asin FROM oalur_pool WHERE kind='PROFILE' AND image_url=:url")
            .param("url",url).query(String.class).list();
    }
    Map<String,JsonNode> products(Collection<String> ids){return products(ids,PRODUCT);}
    Map<String,JsonNode> products(Collection<String> ids,Set<String> kinds){
        var result=new LinkedHashMap<String,JsonNode>();
        if(ids.isEmpty())return result;
        var ttl=policy();long now=Instant.now().getEpochSecond();
        var rows=db.sql("SELECT * FROM oalur_pool WHERE asin IN (:ids) AND kind IN (:k) AND payload IS NOT NULL ORDER BY received")
            .param("ids",ids).param("k",kinds).query(this::row).list();
        for(var r:rows){
            var obj=(ObjectNode)result.computeIfAbsent(r.asin,x->json.createObjectNode().put("asin",x).put("site","US").put("channel","API").put("source","鸥鹭"));
            var times=obj.withObject("/fieldTimes");
            var stale=obj.withArray("stale");
            r.data.fields().forEachRemaining(e->{
                if(e.getKey().equals("_times"))return;
                long at=r.data.path("_times").path(e.getKey()).asLong(r.at);
                obj.set(e.getKey(),e.getValue());times.put(e.getKey(),Instant.ofEpochSecond(at).toString());
                if(expiry(r.kind,at,ttl)<=now||!r.fresh(now,ttl)||r.empty()!=null)stale.add(e.getKey());
            });
            var date=Instant.ofEpochSecond(r.at);
            obj.put("observedAt",date.toString()).put("asOf",date.atZone(US).toLocalDate().toString());
        }
        return result;
    }
}
