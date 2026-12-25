package com.jiugeng.erp.watch;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.collection.CollectionAdapter;
import com.jiugeng.erp.collection.CollectionAdapter.*;
import com.jiugeng.erp.collection.CollectionTarget.Reading;
import com.jiugeng.erp.oalur.OalurStorefront;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Network work lives entirely outside the scheduler's lease-checked write transaction. */
@Component @Profile("!mock")
class WatchSupplement {
    static final String SOURCE="oalur-us";
    static final Set<String> WINDOW_SOURCES=Set.of(SOURCE,"amazon-public-us","apify-amazon-us");
    static final List<String> FIELDS=List.of("title","imageUrl","price","rating");
    private final OalurStorefront market;
    private final ObjectMapper json;
    WatchSupplement(OalurStorefront market,ObjectMapper json){this.market=market;this.json=json;}

    static boolean missing(String asin,String field,Object value){
        if(value==null)return true;
        String text=value.toString().strip();
        return text.isEmpty()||text.matches("(?i)-+|—+|N/A|未知|未观测|暂无数据|暂无")
            ||field.equals("title")&&(text.equalsIgnoreCase(asin)||text.equals("监控新品 "+asin));
    }
    static String title(String asin,String text){
        return missing(asin,"title",text)?asin:text.substring(0,Math.min(300,text.length()));
    }
    Reading read(CollectionAdapter adapter,Target target,String job,boolean lastAttempt){
        String provider=adapter.provider();
        Observation primary;
        try{primary=adapter.collect(target,job);}
        catch(CollectionFailure failure){
            if(!WINDOW_SOURCES.contains(provider)||failure.retryable()&&!lastAttempt||Thread.currentThread().isInterrupted())throw failure;
            return fallback(target,failure.getMessage());
        }
        if(!WINDOW_SOURCES.contains(provider))return new Reading(provider,primary,"",false);
        if(primary==null||!primary.pagesComplete()||!"COMPLETE".equals(primary.quality())
            ||primary.fields()==null||!primary.fields().path("products").isArray()||primary.fields().path("products").isEmpty())
            return fallback(target,"主来源未返回有效商品窗口");
        return enrich(provider,target,primary);
    }
    private String problem(RuntimeException error){
        return error instanceof OalurStorefront.Unavailable?error.getMessage():"暂时无法读取鸥鹭数据";
    }
    private Reading fallback(Target target,String reason){
        OalurStorefront.Window window;
        try{window=market.seller(target.key());}
        catch(RuntimeException error){throw new CollectionFailure(reason+"；鸥鹭补查失败，"+problem(error),false,0);}
        if(window.products().isEmpty())throw new CollectionFailure(reason+"；鸥鹭未补到商品，"+window.note(),false,0);
        var fields=json.createObjectNode().put("inventoryComplete",false).put("pageCount",1)
            .put("coverage","OALUR_BUY_BOX_WINDOW").put("primaryFailure",reason);
        var products=fields.putArray("products");
        for(var row:window.products()){
            var asin=row.path("asin").asText();
            var item=products.addObject().put("asin",asin).put("title",title(asin,row.path("title").asText("")));
            for(var field:List.of("price","rating","imageUrl"))if(row.hasNonNull(field))item.set(field,row.get(field));
        }
        fields.put("itemCount",products.size());
        var note="鸥鹭补查匹配 "+products.size()+" 件购物车商品，非全店清单。"+reason;
        return new Reading(SOURCE,new Observation(window.at(),"COMPLETE",true,fields),note,true);
    }
    private record Gap(String asin,List<String> fields) {
        boolean profile(){return fields.contains("title")||fields.contains("imageUrl");}
        Gap remaining(Map<String,JsonNode> local){
            var data=local.get(asin);
            if(data==null)return this;
            return new Gap(asin,fields.stream().filter(k->missing(asin,k,data.path(k).asText(""))).toList());
        }
    }
    private Reading enrich(String provider,Target target,Observation primary){
        var gaps=new ArrayList<Gap>();
        for(var row:primary.fields().path("products")){
            String asin=row.path("asin").asText();
            var fields=FIELDS.stream().filter(k->!k.equals("rating")||row.path("ratingCount").asInt(-1)!=0)
                .filter(k->missing(asin,k,row.path(k).asText(""))).toList();
            if(!fields.isEmpty()&&asin.matches("[A-Z0-9]{10}"))gaps.add(new Gap(asin,fields));
        }
        if(gaps.isEmpty())return new Reading(provider,primary,"",false);
        // Never persist market values as primary observations. The same projection is used on every page read.
        var ids=gaps.stream().map(Gap::asin).toList();
        Map<String,JsonNode> data=Map.of();
        String warning="";
        OalurStorefront.Window window=null;
        try{
            data=market.local(ids);
            var todo=unresolved(gaps,data);
            if(!todo.isEmpty()){
                // One gap in a multi-product window can coexist with many missing seller listings.
                window=primary.fields().path("products").size()>1?market.seller(target.key()):market.cachedSeller(target.key());
                data=market.local(ids);
                fillDetails(unresolved(gaps,data));
            }
        }catch(RuntimeException error){warning="，"+problem(error);}
        // A later failed lookup must not hide an earlier successful one.
        try{data=market.local(ids);}catch(RuntimeException error){warning="，"+problem(error);}
        int filled=0,remaining=0;
        for(var gap:gaps){
            int missing=gap.remaining(data).fields.size();
            if(missing<gap.fields.size())filled++;
            if(missing>0)remaining++;
        }
        var fields=(ObjectNode)primary.fields().deepCopy();
        fields.put("oalurProducts",filled).put("incompleteProducts",remaining);
        int extra=additional(target,fields,window);
        String note="鸥鹭补充 "+filled+" 件"+(extra>0?"，另匹配同店 "+extra+" 件":"")
            +(remaining==0?"":"，仍有 "+remaining+" 件缺项")+warning+"。仅代表可见商品";
        return new Reading(provider,new Observation(primary.observedAt(),primary.quality(),primary.pagesComplete(),fields),note,false);
    }
    private void fillDetails(List<Gap> pending){
        if(pending.isEmpty())return;
        var attempted=market.attempts(pending.stream().map(Gap::asin).toList());
        int left=2;
        for(var gap:pending.stream().sorted(Comparator.comparing(Gap::profile).reversed()).toList()){
            var recent=attempted.getOrDefault(gap.asin,Set.of());
            if(!recent.contains(gap.profile()?"PROFILE":"MARKET")){
                market.detail(gap.asin,gap.profile());
                if(--left==0)return;
            }
            // Never use historical prices or ratings. A missing image or title may exist last month.
            if(gap.profile()&&!recent.contains("ARCHIVE")&&gap.remaining(market.local(List.of(gap.asin))).profile()){
                market.archive(gap.asin);
                if(--left==0)return;
            }
        }
    }
    private int additional(Target target,ObjectNode fields,OalurStorefront.Window window){
        if(window==null||window.at()==null||window.products().isEmpty())return 0;
        var seen=new HashSet<String>();
        fields.path("products").forEach(r->seen.add(r.path("asin").asText()));
        var extras=json.createArrayNode();
        for(var row:window.products()){
            String asin=row.path("asin").asText("");
            if(!asin.matches("[A-Z0-9]{10}")||!"US".equals(row.path("site").asText())
                ||!target.key().equals(row.path("buyBoxSellerId").asText())||!seen.add(asin))continue;
            var item=extras.addObject().put("asin",asin).put("title",title(asin,row.path("title").asText("")));
            for(String key:List.of("price","imageUrl","rating","ratingCount"))if(row.hasNonNull(key))item.set(key,row.get(key));
        }
        if(!extras.isEmpty()){
            var extra=fields.putObject("oalurWindow").put("observedAt",window.at().toString()).put("pageCount",1)
                .put("itemCount",extras.size()).put("inventoryComplete",false).put("coverage","OALUR_BUY_BOX_WINDOW");
            extra.set("products",extras);
        }
        return extras.size();
    }
    private List<Gap> unresolved(List<Gap> gaps,Map<String,JsonNode> data){
        return gaps.stream().map(g->g.remaining(data)).filter(g->!g.fields.isEmpty()).toList();
    }
}
