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
        int pages=0,unverified=0;
        String warning="";
        for(int page=1;page<=3;page++){
            OalurStorefront.SellerPage result;
            try{result=market.sellerPage(target.key(),page);}
            catch(OalurStorefront.Unavailable e){
                if(pages==0)throw new CollectionFailure(e.getMessage(),false,0);
                warning="后续页查询失败，已保留前页";break;
            }
            if(result.at()==null||!day.equals(result.at().atZone(CLOCK).toLocalDate())||result.products().isEmpty()){
                String note=result.note().isBlank()?"未取得今日可核实归属的商品":result.note();
                if(pages==0)throw new CollectionFailure(note,false,0);
                warning="后续页未核实，已保留前页";break;
            }
            if(at==null)at=result.at();
            pages++;
            var rows=result.products();
            unverified+=Math.max(0,result.received()-rows.size());
            int before=items.size();
            for(var item:rows)items.putIfAbsent(item.path("asin").asText(),item);
            if(before==items.size()){warning="多页内容重复，已停止翻页";break;}
            // The seller search is newest-first. Continue only while the trailing edge is unfamiliar.
            boolean full=result.received()>=100||result.total()>page*result.received();
            if(!full)break;
            if(known.isEmpty()){warning="首次仅建立最新页档案";break;}
            if(rows.stream().skip(Math.max(0,rows.size()-5)).allMatch(r->known.contains(r.path("asin").asText())))break;
            if(page==3)warning="已达 3 页上限，后续商品未核实";
        }
        if(unverified>0)warning+=(warning.isBlank()?"":"，")+unverified+" 条未核实店铺归属";
        var fields=json.createObjectNode().put("pageCount",pages).put("itemCount",items.size()).put("warning",warning);
        fields.putArray("products").addAll(items.values());
        return new Observation(at,"COMPLETE",true,fields);
    }
}
