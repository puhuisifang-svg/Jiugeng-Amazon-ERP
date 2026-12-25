package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Fixed upstream operations. Neither URLs, credentials nor arbitrary upstream params come from the browser. */
record MarketQuery(String kind,String asin,String subject,ObjectNode params) {
    static final Set<String> PRODUCT=Set.of("MARKET","PROFILE","SIZE","FEES","MONTHLY","DAILY","REVERSE");
    static final Set<String> DETAIL=Set.of("MARKET","PROFILE","SIZE","FEES");
    static final ZoneId US=ZoneId.of("America/Los_Angeles");
    static String hash(String s){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
    String id(){return hash("AMAZON/US/"+kind+"/"+(asin==null?"":asin)+"/"+params);}
    static void valid(boolean value,String message){if(!value)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    static String text(JsonNode q,String field,int max){
        var s=q.path(field).asText("").strip().replaceAll(" +"," ");
        valid(s.length()<=max&&s.chars().noneMatch(Character::isISOControl),"查询值过长或含无效字符");
        return s;
    }
    static MarketQuery product(String kind,String asin){
        valid(asin!=null&&asin.matches("[A-Z0-9]{10}"),"请填写正确的美国站 ASIN");
        return new MarketQuery(kind,asin,asin,com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode());
    }
    static final int EXACT_LIMIT=500, BATCH_SIZE=100;
    boolean exact(){return kind.equals("EXACT_WEEK")||kind.equals("EXACT_MONTH");}
    static String normalizeWord(String s){return s.strip().replaceAll(" +"," ").toLowerCase(Locale.ROOT);}
    static MarketQuery exactQuery(String kind,String period,List<String> words,ObjectMapper json){
        var params=json.createObjectNode().put("period",period);
        params.set("keywords",json.valueToTree(words));
        String title=period+" · "+String.join(",",words);
        if(title.length()>180)title=period+" · "+words.getFirst()+" 等 "+words.size()+" 词";
        valid(params.toString().getBytes(StandardCharsets.UTF_8).length<=65000,"词组过长，请拆分后查询");
        return new MarketQuery(kind,null,title,params);
    }
    private static List<String> filters(JsonNode q,String key){
        valid(!q.hasNonNull(key)||q.path(key).isTextual(),"筛选条件应使用逗号或换行分隔");
        String raw=q.path(key).asText("");
        valid(raw.length()<=3000,"筛选条件过长");
        var values=new TreeSet<String>();
        for(var entry:raw.split("[,，\\r\\n\\t]")){
            String s=entry.strip().replaceAll(" +"," ");
            if(s.isEmpty())continue;
            valid(s.length()<=(key.equals("term")?140:100)&&s.chars().noneMatch(Character::isISOControl),"请检查筛选值长度和字符");
            if(key.equals("pasins")||key.equals("seller_id"))s=s.toUpperCase(Locale.ROOT);
            if(key.equals("pasins"))product("SEARCH",s);
            if(key.equals("seller_id"))valid(s.matches("[A-Z0-9]{5,30}"),"请核对卖家 ID");
            values.add(s);
        }
        valid(raw.isBlank()||!values.isEmpty(),"请填写筛选条件");
        valid(values.size()<=20,"每个筛选条件最多输入 20 项");
        return List.copyOf(values);
    }
    static MarketQuery parse(JsonNode q,ObjectMapper json){
        valid(q!=null&&q.isObject()&&"US".equals(q.path("site").asText("US")),"仅支持美国站");
        var kind=text(q,"kind",20);
        var a=text(q,"asin",10).toUpperCase(Locale.ROOT);
        var term=switch(kind){
            case "EXACT_WEEK","EXACT_MONTH","SEARCH" -> q.path("term").asText("");
            default -> text(q,"term",140);
        };
        int page=q.path("page").asInt(1);
        valid(page>=1&&page<=100,"页码应为 1–100");
        ObjectNode p=json.createObjectNode();
        if(PRODUCT.contains(kind))return product(kind,a);
        switch(kind){
            case "ARCHIVE","REVIEWS","FREQUENCY","DISTRIBUTION" -> {
                product(kind,a);
                if(kind.equals("ARCHIVE"))p.put("month",YearMonth.now(US).minusMonths(1).toString().replace("-",""));
                if(kind.equals("REVIEWS"))p.put("page",page).put("parent",q.path("parent").asBoolean(false));
                return new MarketQuery(kind,a,a,p);
            }
            case "CATEGORY" -> {return new MarketQuery(kind,null,"美国站类目",p);}
            case "SEARCH" -> {
                p.put("platform","AMAZON").put("marketplace","US").put("period","last30").put("page_no",page);
                String title="组合筛选";
                for(var k:List.of("term","brands","shop_name","seller_id","category_ids","pasins")){
                    var values=filters(q,k);
                    if(values.isEmpty())continue;
                    if(title.equals("组合筛选"))title=values.getFirst()+(values.size()>1?" 等 "+values.size()+" 项":"");
                    p.set(k.equals("term")?"keywords":k,json.valueToTree(values));
                }
                String age=text(q,"age",16);
                if(!age.isEmpty()){
                    valid(Set.of("RECENT_30_DAY","RECENT_90_DAY","RECENT_6_MONTH","RECENT_1_YEAR").contains(age),"上架区间不正确");
                    p.put("generate_date_range",age);
                }
                for(String k:List.of("ratings_range","sales_num_range","rank_range")){
                    if(!q.hasNonNull(k))continue;
                    var bounds=q.path(k);
                    double min=bounds.path(0).asDouble(-1),max=bounds.path(1).asDouble(-1);
                    valid(bounds.isArray()&&bounds.size()==2&&min>=0&&max>=min&&max<=100000000,"请核对筛选区间");
                    p.putObject(k).put("min_value",(long)min).put("max_value",(long)max);
                }
                String sort=text(q,"sort",28);
                if(!sort.isEmpty()){
                    valid(Set.of("saleNum","salesVolume","price","topPathBsr.bsr","generateDate").contains(sort),"排序字段无效");
                    p.put("sort_field",sort);
                }
                return new MarketQuery(kind,null,title+" · 第 "+page+" 页",p);
            }
            case "MONTH","WEEK","EXACT_MONTH","EXACT_WEEK" -> {
                boolean weekly=kind.endsWith("WEEK");
                String period=text(q,"period",10);
                try{
                    if(period.isEmpty())period=weekly?LocalDate.now(US).with(java.time.temporal.TemporalAdjusters.previous(DayOfWeek.SATURDAY)).toString():YearMonth.now(US).minusMonths(1).toString();
                    if(weekly)valid(LocalDate.parse(period).getDayOfWeek()==DayOfWeek.SATURDAY,"周查询请选择周六");
                    else YearMonth.parse(period);
                }catch(DateTimeException e){valid(false,"请核对统计周期");}
                valid(!term.isBlank(),"请输入关键词");
                p.put("period",period);
                if(kind.startsWith("EXACT")){
                    valid(term.length()<=16000,"输入过长，请拆分后查询");
                    var words=Arrays.stream(term.split("[,，\\r\\n\\t]")).map(MarketQuery::normalizeWord)
                        .filter(s->!s.isEmpty()).distinct().sorted().toList();
                    valid(!words.isEmpty()&&words.size()<=EXACT_LIMIT,"一次可提交 1–500 个不同的词");
                    valid(words.stream().allMatch(w->w.length()<=140&&w.chars().noneMatch(Character::isISOControl)),"每个词最多 140 个字符，请检查输入");
                    return exactQuery(kind,period,words,json);
                }else p.put("keyword",term).put("page_no",page);
                return new MarketQuery(kind,null,period+" · "+term,p);
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"不支持的鸥鹭操作");
        }
    }
}
