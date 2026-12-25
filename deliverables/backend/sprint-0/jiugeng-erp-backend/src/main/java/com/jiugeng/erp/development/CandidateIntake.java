package com.jiugeng.erp.development;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import static com.jiugeng.erp.development.VisualDevelopment.*;

/** Candidate evidence starts a draft, never a design or IP clearance. */
final class CandidateIntake {
    private CandidateIntake(){}
    static void configure(ObjectNode input, JsonNode options){
        if(options.isMissingNode()||options.isNull())return;
        for(String k:List.of("title","market","ownerId","endDate")){
            String v=text(options,k);
            if(!v.isEmpty())input.put(k,v);
        }
        check(text(input,"market").length()<=16,"请核对目标站点");
        if(options.path("styles").isEmpty())return;
        check(options.path("styles").isArray()&&options.path("styles").size()<=100,"款式数量无效");
        var seen=new HashSet<String>();
        var styles=input.putArray("styles");
        for(JsonNode row:options.path("styles")){
            String name=required(row,"name",120);
            check(seen.add(name.toLowerCase(Locale.ROOT)),"首批款式名称重复");
            var style=styles.addObject().put("id",UUID.randomUUID().toString()).put("name",name);
            for(String k:List.of("size","color")){
                String v=text(row,k);check(v.length()<=80,"款式属性过长");
                if(!v.isEmpty())style.put(k,v);
            }
        }
    }
    private static String first(String... values){
        return Arrays.stream(values).filter(v->!v.isBlank()).findFirst().orElse("");
    }
    private static String join(String... values){
        return String.join(" · ",Arrays.stream(values).filter(v->!v.isBlank()).distinct().toList());
    }
    private static String label(String key,String value){return value.isBlank()?"":key+" "+value;}
    private static String supplementLabel(JsonNode d,JsonNode o){
        var labels=Map.of("price","售价","rating","评分","ratingCount","评分数","reviewCount","评论数","rank","排名","salesValue","子体购买");
        List<String> used=new ArrayList<>();
        for(var field:o.path("oalurFields")){
            String key=field.asText();
            if(labels.containsKey(key)&&("reviewCount".equals(key)||text(d,"price".equals(key)?"referencePrice":key).isBlank()))
                used.add(labels.get(key));
        }
        List<String> adopted=new ArrayList<>();
        for(String key:List.of("price","rating","ratingCount","rank","salesValue")){
            String metric="price".equals(key)?"referencePrice":key;
            String date=text(d,"oalurDate_"+metric);
            if(!text(d,metric).isBlank()&&date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
                adopted.add(labels.get(key)+" "+date);
        }
        return join(used.isEmpty()?"":join("鸥鹭补充 "+String.join("、",used),text(o,"oalurObservedAt")),
            adopted.isEmpty()?"":"候选已采纳鸥鹭 "+String.join("、",adopted));
    }
    static void draft(ObjectNode doc,JsonNode snapshot){
        var d=snapshot.path("workspace");
        var o=snapshot.path("observation");
        String counts=first(text(d,"ratingCount"),text(o,"ratingCount"));
        var a=doc.putObject("analysis").put("confirmed","no").put("verdict","待判断");
        a.put("source",join(text(doc,"asin"),text(doc,"sourceUrl"),text(d,"idea"),text(d,"reason")));
        a.put("price",first(text(d,"referencePrice"),join(text(o,"price"),text(o,"currency"))));
        a.put("rating",first(text(d,"rating"),text(o,"rating")));
        a.put("reviews",text(o,"reviewCount"));
        // Keep the source and period with the selected value, even for a recorded zero.
        var salesRecord=text(d,"salesValue").isBlank()?o:d;
        String sales=first(text(d,"salesValue"),text(o,"salesValue"),text(o,"monthlySales"),text(o,"purchasedLastMonth"));
        a.put("monthlySales",sales);
        a.put("marketEvidence",join(text(salesRecord,"salesSource"),text(salesRecord,"salesPeriod"),supplementLabel(d,o),text(d,"directions"),label("评分数",counts),
            label("排名",first(text(d,"rank"),text(o,"rank"))),label("采集",text(o,"observedAt")),sales.isBlank()?text(d,"salesMissingReason"):"",text(d,"comparison")));
        a.put("decision",text(d,"reason")).put("improvement",text(doc,"goal"));
        a.put("risk",label("候选初判",text(d,"simpleRiskNote"))).put("proof","");
        List<String> expenses=new ArrayList<>();
        for(JsonNode c:d.path("costs"))if(!text(c,"amount").isBlank())
            expenses.add(join(text(c,"category"),text(c,"amount"),text(c,"currency"),text(c,"basis")));
        a.put("cost",join(label("目标价 USD",text(d,"price")),String.join("；",expenses),text(d,"costNote"),text(d,"costBasis")));
        for(var it=a.fieldNames();it.hasNext();){
            var k=it.next();String v=text(a,k);
            if(v.length()>4000)a.put(k,v.substring(0,3950)+"…（原文见候选评估）");
        }
    }
}
