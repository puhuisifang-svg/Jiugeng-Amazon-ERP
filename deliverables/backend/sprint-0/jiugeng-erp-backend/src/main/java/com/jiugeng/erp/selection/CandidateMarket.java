package com.jiugeng.erp.selection;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import com.jiugeng.erp.oalur.OalurTargets;
import java.util.Set;

/** Builds a read-only projection. Raw collections and candidate edits remain separate. */
final class CandidateMarket {
    private static final List<String> SALES=List.of("salesValue","monthlySales","purchasedLastMonth");
    private static final List<String> FIELDS=List.of("title","brand","imageUrl","listedAt","dimensions","weight",
        "price","rating","ratingCount","reviewCount","rank");
    private CandidateMarket(){}

    static boolean eligible(JsonNode doc){
        return "US".equalsIgnoreCase(doc.path("market").asText("US"))
            &&"Amazon".equalsIgnoreCase(doc.path("platform").asText("Amazon"));
    }
    private static boolean present(JsonNode value){
        if(value.isNumber())return true;
        if(!value.isTextual())return false;
        String s=value.asText().strip();
        return !Set.of("","—","-","--","未知","未观测","暂无数据","暂无","N/A").contains(s.toUpperCase(java.util.Locale.ROOT));
    }
    private static boolean hasBullets(JsonNode value){
        if(value.isArray())for(var point:value)if(point.isTextual()&&present(point))return true;
        return false;
    }
    private static void originalImages(ObjectNode row,JsonNode other){
        String image=OalurTargets.primaryImage(row);
        if(image.isEmpty()&&other!=null)image=OalurTargets.primaryImage(other);
        if(!image.isEmpty())row.put("imageUrl",image);
        else row.remove("imageUrl");
    }
    private static boolean sales(JsonNode row){
        return SALES.stream().anyMatch(k->present(row.path(k)));
    }
    static void mergeOriginal(ObjectNode target,JsonNode other,JsonNode monitor){
        originalImages(target,other);
        if(!hasBullets(target.path("bullets"))&&hasBullets(other.path("bullets")))target.set("bullets",other.get("bullets"));
        for(String key:FIELDS){
            if(key.equals("imageUrl")||present(target.path(key))||!present(other.path(key)))continue;
            target.set(key,other.get(key));
            if(key.equals("price")){
                target.remove("currency");
                if(present(other.path("currency")))target.set("currency",other.get("currency"));
            }
        }
        if(sales(target))return;
        target.remove(SALES);
        if(present(monitor.path("monitoredSales"))){
            target.set("salesValue",monitor.get("monitoredSales"));
            target.put("salesSource","产品监控 · 人工录入近30天销量").put("salesType","MANUAL").put("salesPeriod","近30天");
        }else if(sales(other)){
            for(String key:List.of("salesValue","monthlySales","purchasedLastMonth","salesSource","salesType","salesPeriod")){
                target.remove(key);
                if(present(other.path(key)))target.set(key,other.get(key));
            }
        }
    }
    static ObjectNode supplement(ObjectNode original,String asin,JsonNode data){
        if(data==null||!"US".equals(data.path("site").asText())||!data.path("asin").asText().equals(asin))return original;
        var out=original.deepCopy();
        var added=out.arrayNode();
        originalImages(out,null);
        String alternate=OalurTargets.primaryImage(data);
        if(!alternate.isEmpty()&&!alternate.equals(out.path("imageUrl").asText())&&out.has("imageUrl"))
            out.put("oalurImageUrl",alternate);
        if(!hasBullets(out.path("bullets"))&&hasBullets(data.path("bullets"))){
            out.set("bullets",data.get("bullets"));
            added.add("bullets");
        }
        for(String key:FIELDS){
            if(present(out.path(key)))continue;
            if(key.equals("imageUrl")){
                if(alternate.isEmpty())continue;
                out.put("imageUrl",alternate);
            }else if(key.equals("rank")){
                int sub=data.path("subBsr").asInt(),main=data.path("bsr").asInt();
                if(sub<=0&&main<=0)continue;
                out.put("rank",sub>0?"#"+sub+" 小类":"#"+main+" 大类");
            }else{
                if(!present(data.path(key)))continue;
                out.set(key,data.get(key));
                if(key.equals("price"))out.put("currency","USD");
            }
            added.add(key);
        }
        if(!sales(out)&&present(data.path("purchases"))){
            out.remove(SALES);
            out.put("salesValue",data.path("purchases").asText()).put("salesPeriod","近一个月")
                .put("salesType","PUBLIC_LOWER_BOUND").put("salesSource","鸥鹭 · 亚马逊子体公开购买量");
            added.add("salesValue");
        }
        if(!added.isEmpty()){
            out.set("oalurFields",added);
            out.put("oalurObservedAt",data.path("observedAt").asText());
            if(data.path("fieldTimes").isObject())out.set("oalurFieldTimes",data.get("fieldTimes"));
        }
        return out;
    }
}
