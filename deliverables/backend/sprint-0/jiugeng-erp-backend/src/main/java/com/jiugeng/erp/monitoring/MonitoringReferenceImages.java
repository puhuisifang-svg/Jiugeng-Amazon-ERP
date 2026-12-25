package com.jiugeng.erp.monitoring;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.simple.JdbcClient;
/** Public read-only boundary for already collected product reference images. */
@Service
public class MonitoringReferenceImages {
 private final JdbcClient jdbc;private final ObjectMapper json;
 public MonitoringReferenceImages(JdbcClient jdbc,ObjectMapper json){this.jdbc=jdbc;this.json=json;}
 /** Only public marketplace facts. Never expose tags, owners or private monitoring notes. */
 public Map<String,com.fasterxml.jackson.databind.node.ObjectNode> observations(Set<String> asins){
  Map<String,com.fasterxml.jackson.databind.node.ObjectNode> result=new HashMap<>();
  if(!asins.isEmpty())jdbc.sql("SELECT asin,baseline_json,baseline_at,sales_30_days FROM monitor_target WHERE marketplace='US' AND removed=FALSE AND asin IN (:asins) AND (baseline_json IS NOT NULL OR sales_30_days IS NOT NULL)")
   .param("asins",asins).query((r,n)->{
    try{
     var raw=json.readTree(Objects.toString(r.getString(2),"{}"));
     var out=json.createObjectNode();
     for(String key:List.of("price","rating","ratingCount","reviewCount","imageUrl","salesValue","monthlySales","purchasedLastMonth","rank","listedAt","brand","currency","title","dimensions","weight"))
      if(raw.hasNonNull(key)&&raw.get(key).isValueNode())out.set(key,raw.get(key));
     String image=com.jiugeng.erp.oalur.OalurTargets.primaryImage(raw);
     if(!image.isEmpty())out.put("imageUrl",image);
     if(raw.path("bullets").isArray()){
      var points=out.putArray("bullets");
      for(var point:raw.path("bullets"))if(point.isTextual()&&!point.asText().isBlank()&&points.size()<5)points.add(point);
     }
     if(r.getObject(4)!=null)out.put("monitoredSales",r.getLong(4));
     if(raw.hasNonNull("smallCategoryRank"))out.set("rank",raw.get("smallCategoryRank"));
     else if(raw.hasNonNull("largeCategoryRank"))out.set("rank",raw.get("largeCategoryRank"));
     if(r.getTimestamp(3)!=null)out.put("observedAt",r.getTimestamp(3).toInstant().toString());
     result.put(r.getString(1),out.put("provider","产品监控"));
    }catch(java.io.IOException ignored){ /* Ignore an unreadable historical observation. */ }
    return n;
   }).list();
  return result;
 }
 public Map<String,String> images(Set<String> asins){
  if(asins.isEmpty())return Map.of();Map<String,String> result=new HashMap<>();
  jdbc.sql("SELECT asin,baseline_json FROM monitor_target WHERE marketplace='US' AND removed=FALSE AND asin IN (:asins) AND baseline_json IS NOT NULL").param("asins",asins).query((r,n)->{try{String url=com.jiugeng.erp.oalur.OalurTargets.primaryImage(json.readTree(r.getString(2)));if(url.startsWith("https://"))result.put(r.getString(1),url);}catch(java.io.IOException ignored){}return true;}).list();return result;
 }
}
