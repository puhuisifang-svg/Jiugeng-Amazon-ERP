package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Narrow US storefront port. Search membership must be proved by the same seller on the same page. */
@Service @Profile("!mock")
public class OalurStorefront {
    private final OalurPool pool;
    private final OalurStore store;
    private final OalurSync sync;
    private final ObjectMapper json;
    OalurStorefront(OalurPool pool,OalurStore store,OalurSync sync,ObjectMapper json){
        this.pool=pool;this.store=store;this.sync=sync;this.json=json;
    }
    public record Window(Instant at,List<JsonNode> products,String note) {}
    public static final class Unavailable extends RuntimeException {
        private Unavailable(String reason){super(reason);}
    }
    private OalurPool.Result load(MarketQuery q){
        try{return pool.load(q,OalurPool.Mode.SMART,"WATCH",sync::marketAccess);}
        catch(OalurChannel.Halt h){throw new Unavailable(h.detail);}
        catch(ResponseStatusException ex){throw new Unavailable("请核对鸥鹭应用绑定");}
    }
    public Window seller(String id){return seller(id,false);}
    public Window cachedSeller(String id){return seller(id,true);}
    public boolean ready(){return sync.watchReady();}
    public record SellerPage(Instant at,List<JsonNode> products,int received,int total,
                             int unverified,int discarded,String note) {}
    private Window seller(String id,boolean local){
        var result=page(id,1,local);
        return new Window(result.at(),result.products(),result.note());
    }
    public SellerPage sellerPage(String id,int number){
        if(number<1||number>3)throw new Unavailable("超出本次巡店范围");
        return page(id,number,false);
    }
    private SellerPage page(String id,int number,boolean local){
        if(!id.matches("[A-Z0-9]{5,30}"))throw new Unavailable("卖家 ID 无效");
        var q=MarketQuery.parse(json.createObjectNode().put("kind","SEARCH").put("seller_id",id)
            .put("sort","generateDate").put("page",number),json);
        var result=local?pool.load(q,OalurPool.Mode.LOCAL,"WATCH",sync::marketAccess):load(q);
        if(!Set.of("UPDATED","HIT").contains(result.state())||result.data()==null)
            return new SellerPage(null,List.of(),0,0,0,0,result.note().isBlank()?"暂无店铺资料":result.note());
        var matches=new LinkedHashMap<String,JsonNode>();
        var data=result.data();
        var rows=data.path("rows");
        int received=data.path("sourceRows").asInt(rows.size());
        // Older cached searches cannot distinguish "exactly one page" from a missing total.
        int total=data.has("sourceRows")?data.path("sourceTotal").asInt():data.path("total").asInt();
        if(!data.has("sourceRows")&&total==rows.size())total=0;
        int unverified=0;
        for(var row:rows){
            String asin=row.path("asin").asText("");
            if(asin.matches("[A-Z0-9]{10}")&&"US".equals(row.path("site").asText())&&id.equals(row.path("buyBoxSellerId").asText(""))
                &&matches.size()<100)matches.putIfAbsent(asin,row);
            else unverified++;
        }
        return new SellerPage(Instant.parse(result.observedAt()),List.copyOf(matches.values()),
            received,total,unverified,Math.max(0,received-rows.size()),
            matches.isEmpty()?"没有可核实购物车卖家归属的商品":"");
    }
    public List<String> imageAsins(String url){
        if(!OalurSnapshots.allowedImage(url))return List.of();
        var ids=store.imageAsins(url);
        return local(ids).entrySet().stream().filter(e->url.equals(e.getValue().path("imageUrl").asText()))
            .map(Map.Entry::getKey).toList();
    }
    public Map<String,Set<String>> attempts(Collection<String> ids){
        return ids.isEmpty()?Map.of():store.watchAttempts(ids,pool.archive(ids.iterator().next()));
    }
    public void archive(String asin){load(pool.archive(asin));}
    public void detail(String asin,boolean profile){
        load(MarketQuery.product(profile?"PROFILE":"MARKET",asin));
    }
    /** No credentials or network. Do not return keywords, history or stale values as present observations. */
    public Map<String,JsonNode> local(Collection<String> ids){
        var result=new HashMap<String,JsonNode>();
        var keys=List.copyOf(new LinkedHashSet<>(ids));
        for(int i=0;i<keys.size();i+=500){
            var rows=store.products(keys.subList(i,Math.min(keys.size(),i+500)),Set.of("PROFILE","MARKET"));
            rows.forEach((asin,raw)->{
                ObjectNode item=json.createObjectNode();
                for(String k:List.of("title","imageUrl","price","rating","listedAt"))
                    if(raw.hasNonNull(k))item.set(k,raw.get(k));
                for(var stale:raw.path("stale"))item.remove(stale.asText());
                if(!OalurSnapshots.allowedImage(item.path("imageUrl").asText("")))item.remove("imageUrl");
                if(!item.isEmpty())result.put(asin,item);
            });
        }
        return result;
    }
}
