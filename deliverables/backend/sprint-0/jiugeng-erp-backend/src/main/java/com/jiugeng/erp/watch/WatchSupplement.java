package com.jiugeng.erp.watch;

import com.fasterxml.jackson.databind.*;
import java.time.*;
import com.jiugeng.erp.collection.CollectionAdapter;
import com.jiugeng.erp.collection.CollectionAdapter.*;

import com.jiugeng.erp.oalur.OalurStorefront;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Network work lives entirely outside the scheduler's lease-checked write transaction. */
@Component @Profile("!mock")
class WatchSupplement implements CollectionAdapter {
    static final String SOURCE="oalur-us";
    private static final ZoneId CLOCK=ZoneId.of("Asia/Shanghai");
    static final List<String> FIELDS=List.of("title","imageUrl","price","rating");
    private final OalurStorefront market;
    private final ObjectMapper json;
    private final WatchRepository repository;
    WatchSupplement(OalurStorefront market,ObjectMapper json,WatchRepository repository){
        this.market=market;this.json=json;this.repository=repository;
    }
    public Set<String> kinds(){return Set.of("STORE");}
    public boolean approved(){return market.ready();}
    public String provider(){return SOURCE;}

    static boolean missing(String asin,String field,Object value){
        if(value==null)return true;
        String text=value.toString().strip();
        return text.isEmpty()||text.matches("(?i)-+|—+|N/A|未知|未观测|暂无数据|暂无")
            ||field.equals("title")&&(text.equalsIgnoreCase(asin)||text.equals("监控新品 "+asin));
    }
    static String title(String asin,String text){
        return missing(asin,"title",text)?asin:text.substring(0,Math.min(300,text.length()));
    }
    public Observation collect(Target target){
        if(!"STORE".equals(target.kind())||!approved())throw new CollectionFailure("鸥鹭未连接，未巡店",false,0);
        var known=repository.knownAsins(target.id());
        var items=new LinkedHashMap<String,JsonNode>();
        var day=LocalDate.now(CLOCK);
        Instant at=null;
        int pages=0,received=0,unverified=0,discarded=0;
        String warning="";
        for(int page=1;page<=3;page++){
            OalurStorefront.SellerPage result;
            try{result=market.sellerPage(target.key(),page);}
            catch(OalurStorefront.Unavailable e){
                if(items.isEmpty())throw new CollectionFailure(e.getMessage(),false,0);
                warning="后续页查询失败，已保留前页";break;
            }
            if(result.at()==null||!day.equals(result.at().atZone(CLOCK).toLocalDate())||result.received()==0){
                String note=result.note().isBlank()?"未取得今日可核实归属的商品":result.note();
                if(items.isEmpty())throw new CollectionFailure(note,false,0);
                warning="后续页未核实，已保留前页";break;
            }
            if(at==null)at=result.at();
            pages++;
            var rows=result.products();
            received+=result.received();
            unverified+=result.unverified();
            discarded+=result.discarded();
            int before=items.size();
            for(var item:rows)items.putIfAbsent(item.path("asin").asText(),item);
            // A matching subset can repeat even when the underlying pages are different.
            boolean completeRows=rows.size()==result.received();
            if(completeRows&&before==items.size()){warning="多页内容重复，已停止翻页";break;}
            // The last page can be shorter. Compare the cumulative source count with the reported total.
            boolean more=result.total()>0?received<result.total():result.received()>=100;
            if(!more)break;
            if(known.isEmpty()){warning="首次仅建立最新页档案";break;}
            // A sparse page (even zero verified sellers) does not prove we reached the historical tail.
            if(completeRows && rows.size()>=5 && rows.subList(rows.size()-5,rows.size()).stream()
                .allMatch(r->known.contains(r.path("asin").asText())))break;
            if(page==3)warning="已达 3 页上限，后续商品未核实";
        }
        if(items.isEmpty())throw new CollectionFailure("没有可核实购物车卖家归属的商品",false,0);
        if(unverified>0)warning+=(warning.isBlank()?"":"，")+unverified+" 条未核实店铺归属";
        if(discarded>0)warning+=(warning.isBlank()?"":"，")+discarded+" 条未通过商品校验";
        var fields=json.createObjectNode().put("pageCount",pages).put("itemCount",items.size()).put("warning",warning)
            .put("received",received).put("unverified",unverified).put("discarded",discarded)
            .put("duplicates",received-unverified-discarded-items.size());
        fields.putArray("products").addAll(items.values());
        return new Observation(at,"COMPLETE",true,fields);
    }
}
