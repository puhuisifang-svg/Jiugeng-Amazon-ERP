package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import static com.jiugeng.erp.oalur.OalurChannel.*;

/** All remote reads terminate at this whitelist. Do not retain full provider responses. */
@Component @Profile("!mock")
class MarketGateway {
    private final ObjectMapper json;
    private final OalurApi api;
    private final OalurSnapshots snapshots;
    MarketGateway(ObjectMapper json,OalurApi api,OalurSnapshots snapshots){this.json=json;this.api=api;this.snapshots=snapshots;}
    private static final String V1="/v2/oalur/v1/", V2="/v2/oalur/v2/product/";
    private static final String PRODUCT=V2+"detail?platform=AMAZON&marketplace=US&asin=";
    private static void require(boolean ok){if(!ok)throw new Halt(Failure.LAYOUT);}
    private static void present(JsonNode value){
        if(value==null||value.isNull()||value.isEmpty())throw new Halt(Failure.EMPTY);
    }
    private static String enc(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8);}
    private static String clipped(String v,int n){return v.substring(0,Math.min(v.length(),n));}
    ObjectNode fetch(Access access,MarketQuery q,Instant now){
        String k=q.kind(),a=q.asin(),identity="?asin="+a+"&region=US";
        var p=q.params();
        var out=json.createObjectNode();
        if(a!=null)out.put("asin",a).put("site","US");
        JsonNode data;
        switch(k){
            case "MARKET","FEES","PROFILE","SIZE","ARCHIVE","DAILY" -> {
                String period=switch(k){case "ARCHIVE"->p.path("month").asText();case "DAILY"->"last1";default->"last30";};
                var product=api.get(access,PRODUCT+a+"&period="+period+(period.equals("last30")?"&cal_commission=true":""),k.equals("DAILY")?"近 1 天销量":k.equals("ARCHIVE")?"历史静态资料":"商品详情");
                present(product);OalurApi.match(a,product);
                if(k.equals("DAILY")){if(product.hasNonNull("sale_num"))out.set("last1",product.get("sale_num"));}
                else api.details(out,product);
                var clean=normalize(a,out,now);
                if(k.equals("ARCHIVE")){
                    clean.retain("title","brand","imageUrl","bullets","listedAt");
                    present(clean);clean.put("historicMonth",period);
                }
                return clean;
            }
            case "MONTHLY" -> {
                data=api.get(access,V1+"asin/sales"+identity,"月趋势");
                present(data);OalurApi.match(a,data);require(data.path("month_sales").isObject());
                out.set("monthly",data.get("month_sales"));
                return normalize(a,out,now);
            }
            case "REVERSE" -> {
                data=api.get(access,V1+"asin-keywords"+identity+"&page_no=1","关键词");
                present(data);api.words(out,data,a);
                return normalize(a,out,now);
            }
            case "SEARCH" -> data=api.search(access,V2+"search",p,"产品筛选");
            case "CATEGORY" -> data=api.get(access,V1+"category?region=US","类目查询");
            case "REVIEWS" -> data=api.get(access,"/v2/oalur/reviews/v1/list?asin="+a+"&platform=AMAZON&marketplace=US&page_no="+p.path("page").asInt()+"&pasin="+p.path("parent").asBoolean(),"评论");
            case "DISTRIBUTION","FREQUENCY" -> data=api.get(access,V1+"asin-keywords/"+(k.equals("FREQUENCY")?"keyword-frequency":"statistic")+identity,"流量结构");
            case "MONTH","WEEK" -> {
                boolean w=k.equals("WEEK");
                data=api.get(access,V1+"keyword/"+(w?"week":"month")+"?region=US&keyword="+enc(p.path("keyword").asText())+
                    "&page_no="+p.path("page_no").asInt()+(w?"&week_day=":"&month=")+p.path("period").asText(),"关键词挖掘");
            }
            case "EXACT_MONTH","EXACT_WEEK" -> {
                require(p.path("keywords").size()>=1&&p.path("keywords").size()<=MarketQuery.BATCH_SIZE);
                var body=json.createObjectNode().put("region","US").put("type",k.endsWith("WEEK")?"week":"month").put("time",p.path("period").asText());
                body.set("keywords",p.path("keywords"));
                data=api.search(access,V1+"keyword/query",body,"精准查词");
            }
            default -> throw new Halt(Failure.LAYOUT);
        }
        present(data);require(OalurApi.matchesMarket(data));
        var list=data.isArray()?data:data.path("records");
        require(list.isArray());present(list);
        var rows=out.putArray("rows");
        var expected=new HashSet<String>();
        if(q.exact())p.path("keywords").forEach(w->expected.add(MarketQuery.normalizeWord(w.asText())));
        for(var r:list){
            if(!r.isObject()||!OalurApi.matchesMarket(r))continue;
            var row=json.createObjectNode();
            switch(k){
                case "SEARCH" -> {
                    String asin=r.path("asin").asText("");
                    if(!asin.matches("[A-Z0-9]{10}"))continue;
                    api.details(row.put("asin",asin).put("site","US"),r);
                    row=snapshots.normalize(asin,row,now);
                    if(row.isEmpty())continue;
                    // Retain ownership evidence only on this search page, never as a permanent ASIN attribute.
                    String seller=r.path("buy_box_seller_id").asText("");
                    if(seller.matches("[A-Z0-9]{5,30}")&&seller.equals(p.path("seller_id").path(0).asText("")))
                        row.put("buyBoxSellerId",seller);
                }
                case "CATEGORY" -> {
                    String id=r.path("category_id").asText("");
                    if(id.isBlank()||id.length()>100)continue;
                    row.put("id",id).put("name",clipped(r.path("category_cn_name").asText(r.path("category_name").asText(id)),160));
                }
                case "REVIEWS" -> {
                    String child=r.path("asin").asText(a);
                    if(!child.matches("[A-Z0-9]{10}")||(!p.path("parent").asBoolean()&&!child.equals(a)))continue;
                    String content=r.path("content").asText("").strip(),title=r.path("title").asText("");
                    if(content.isBlank()&&title.isBlank())continue;
                    int star=r.path("star").asInt();
                    if(star<1||star>5)continue;
                    row.put("id",MarketQuery.hash(r.path("review_id").asText(child+title+content))).put("asin",child)
                        .put("title",clipped(title,200)).put("content",clipped(content,2000)).put("star",star)
                        .put("date",r.path("date").asLong(0)).put("helpful",r.path("helpful").asInt(0));
                }
                case "FREQUENCY","DISTRIBUTION" -> {
                    String word=r.path(k.equals("FREQUENCY")?"keyword":"title").asText("").strip();
                    if(k.equals("DISTRIBUTION")){
                        if(word.isBlank())word=r.path("amazon_title").asText("").strip();
                        if(word.isBlank())word=r.path("relation_type").asText("").strip();
                        if(word.isBlank())word="未命名流量类型 "+(rows.size()+1);
                    }
                    if(word.isBlank())continue;
                    numbers(row,r,"count","per");
                    if(row.isEmpty())continue;
                    row.put("term",clipped(word,150));
                }
                default -> {
                    if(!OalurSnapshots.validTerm(r.path("keyword")))continue;
                    String word=r.get("keyword").asText().strip();
                    if(q.exact())require(expected.remove(MarketQuery.normalizeWord(word))
                        &&(!r.hasNonNull("time")||r.path("time").asText().equals(p.path("period").asText())));
                    row.put("term",word).put("period",p.path("period").asText());
                    numbers(row,r,"searches","searches_ratio","top_click_ratio","top_convert_ratio","opp_index","cpc_price","searches_rank","purchase_ratio");
                    if(r.hasNonNull("time"))row.put("reported",clipped(r.path("time").asText(""),30));
                }
            }
            rows.add(row);
            // Frequency and traffic statistics are complete, unpaged lists.
            if(rows.size()>=100&&Set.of("SEARCH","REVIEWS","MONTH","WEEK").contains(k))break;
        }
        // Never turn malformed or truncated rows into per-word no-data records.
        if(q.exact())require(rows.size()==list.size()&&data.path("total").asInt()<=rows.size());
        require(!rows.isEmpty());
        if("SEARCH".equals(k)&&p.has("seller_id")){
            // Advance the seller cursor by source rows, before normalization or ASIN de-duplication.
            // The generic UI total below falls back to the page length when no total was supplied.
            out.put("sourceRows",list.size());
            if(data.path("total").asInt()>0)out.put("sourceTotal",data.path("total").asInt());
        }
        out.put("total",Math.max(rows.size(),data.path("total").asInt()));
        return out;
    }
    private ObjectNode normalize(String a,ObjectNode o,Instant now){
        var clean=snapshots.normalize(a,o,now);
        clean.remove(List.of("asin","site","observedAt","asOf","source"));present(clean);
        return clean;
    }
    static void numbers(ObjectNode dest,JsonNode from,String... keys){
        for(String k:keys){
            var parts=k.split("_");StringBuilder camel=new StringBuilder(parts[0]);
            for(int i=1;i<parts.length;i++)camel.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
            var v=from.has(k)?from.path(k):from.path(camel.toString());
            if((v.isNumber()||v.isTextual())&&Double.isFinite(v.asDouble(Double.NaN)))dest.put(camel.toString(),v.asDouble());
        }
    }
}
