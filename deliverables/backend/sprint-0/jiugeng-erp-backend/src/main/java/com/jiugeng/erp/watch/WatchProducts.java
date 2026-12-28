package com.jiugeng.erp.watch;

import com.fasterxml.jackson.databind.JsonNode;
import com.jiugeng.erp.oalur.OalurStorefront;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import static com.jiugeng.erp.watch.WatchSupplement.*;

/** Join by store + ASIN. Keep provider observations separate so a market fallback never becomes an Apify fact. */
@Component
class WatchProducts {
    private final JdbcClient db;
    private final Optional<OalurStorefront> market;
    WatchProducts(JdbcClient db,Optional<OalurStorefront> market){this.db=db;this.market=market;}

    List<Map<String,Object>> list(String store,String filter){
        var rows=db.sql("""
            SELECT provider,asin,title,listing_date AS oalurListedAt,parent_asin AS parentAsin,discovery,image_url AS imageUrl,price,price_type AS priceType,rating,rating_count AS ratingCount,
                   MIN(first_at) OVER(PARTITION BY asin) AS firstAt,last_at AS lastAt,
                   missing_count AS missingCount,missing_at AS missingAt
            FROM watch_presence WHERE store_id=:id
            """+(filter==null?"":" AND asin=:asin ")+
            " ORDER BY firstAt DESC,asin,last_at DESC,provider DESC").param("id",store);
        if(filter!=null)rows.param("asin",filter);
        var grouped=new LinkedHashMap<String,List<Map<String,Object>>>();
        for(var row:rows.query().listOfRows())
            grouped.computeIfAbsent((String)row.get("asin"),k->new ArrayList<>()).add(row);
        var local=market.map(m->m.local(grouped.keySet())).orElseGet(Map::of);
        var result=new ArrayList<Map<String,Object>>();
        grouped.forEach((asin,history)->result.add(merge(asin,history,local.get(asin))));
        return result;
    }

    private Map<String,Object> merge(String asin,List<Map<String,Object>> history,JsonNode data){
        var visible=history.getFirst();
        if(visible.get("discovery")!=null)return visible;
        var supplied=new ArrayList<String>();
        for(String key:FIELDS){
            if(key.equals("rating")){
                var ratingSource=history.stream().filter(r->!SOURCE.equals(r.get("provider"))
                    &&(r.get("ratingCount")!=null||!missing(asin,"rating",r.get("rating")))).findFirst().orElse(null);
                if(ratingSource!=null&&Integer.valueOf(0).equals(ratingSource.get("ratingCount"))){
                    visible.put("ratingCount",0);
                    visible.put("rating",null);
                    continue;
                }
            }
            var primary=history.stream().filter(r->!SOURCE.equals(r.get("provider"))&&!missing(asin,key,r.get(key)))
                .findFirst().orElse(null);
            if(primary!=null){
                visible.put(key,primary.get(key));
                if(key.equals("price"))visible.put("priceType",primary.get("priceType"));
                continue;
            }
            var prior=history.stream().filter(r->SOURCE.equals(r.get("provider"))&&!missing(asin,key,r.get(key)))
                .findFirst().orElse(null);
            Object value=null;
            if(data!=null&&!missing(asin,key,data.path(key).asText(""))){
                value=key.equals("price")?data.get(key).decimalValue():data.get(key).asText();
            }else if(prior!=null)value=prior.get(key);
            if(value==null)continue;
            visible.put(key,key.equals("title")?title(asin,value.toString()):value);
            if(key.equals("price"))visible.put("priceType","MARKET");
            supplied.add(key);
        }
        if(!supplied.isEmpty())visible.put("oalurFields",supplied);
        if(data!=null){
            if(data.hasNonNull("listedAt"))visible.put("oalurListedAt",data.get("listedAt").asText());
            if(data.hasNonNull("imageUrl")&&!data.get("imageUrl").asText().equals(visible.get("imageUrl")))
                visible.put("fallbackImageUrl",data.get("imageUrl").asText());
        }
        return visible;
    }
    String eventTitle(WatchTypes.EventView event){
        if(!missing(event.asin(),"title",event.title()))return event.title();
        return list(event.storeId(),event.asin()).stream().map(p->(String)p.get("title")).findFirst().orElse(event.title());
    }
}
