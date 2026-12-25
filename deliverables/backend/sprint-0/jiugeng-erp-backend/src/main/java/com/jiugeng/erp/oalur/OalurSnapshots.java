package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service @Profile("!mock")
public class OalurSnapshots {
    private final JdbcClient db;
    private final ObjectMapper json;
    OalurSnapshots(JdbcClient db,ObjectMapper json,OalurStore store){this.db=db;this.json=json;this.store=store;}

    private final OalurStore store;
    public Optional<JsonNode> latest(String asin){
        if(asin==null||!asin.matches("[A-Z0-9]{10}"))return Optional.empty();
        if(store!=null){var hit=store.products(List.of(asin)).get(asin);if(hit!=null)return Optional.of(hit);}
        return db.sql("SELECT payload FROM oalur_snapshot WHERE asin=:a ORDER BY observed_at DESC,run_id DESC LIMIT 1")
            .param("a",asin).query((r,n)->decode(r.getString(1))).optional();
    }
    public Map<String,JsonNode> latestFor(Collection<String> asins){
        var result=new HashMap<String,JsonNode>();
        if(!asins.isEmpty())db.sql("""
            SELECT asin,payload FROM (
                SELECT asin,payload,ROW_NUMBER() OVER(PARTITION BY asin ORDER BY observed_at DESC,run_id DESC) AS seq
                FROM oalur_snapshot WHERE asin IN (:ids)
            ) ranked WHERE seq=1
            """).param("ids",asins).query((r,n)->{
                result.put(r.getString(1),decode(r.getString(2)));return n;
            }).list();
        result.putAll(store.products(asins));
        return result;
    }
    JsonNode decode(String raw){
        try{return json.readTree(raw);}catch(Exception e){throw new IllegalStateException("鸥鹭数据无法读取");}
    }
    static final int KEYWORD_LIMIT=100; // One official response page, no extra quota for paging.
    static boolean validTerm(JsonNode term){
        String text=term.asText("").strip();
        return term.isTextual()&&!text.isEmpty()&&text.length()<=150&&text.chars().noneMatch(Character::isISOControl);
    }
    static boolean allowedImage(String url){
        return url!=null&&url.length()<1024&&url.matches("https://m[.]media-amazon[.]com/images/I/[A-Za-z0-9+_.%-]+[.](jpe?g|png|webp)");
    }
    private static boolean units(JsonNode value){
        return value.isIntegralNumber()&&value.canConvertToInt()&&value.asInt()>=0;
    }
    private void series(ObjectNode dest,JsonNode input,String key,LocalDate day){
        ObjectNode points=json.createObjectNode();
        JsonNode data=input.path(key);
        if(!data.isObject())return;
        data.fields().forEachRemaining(e->{
            if(!units(e.getValue()))return;
            try{
                if(key.equals("daily")){
                    LocalDate d=LocalDate.parse(e.getKey());
                    if(!d.isBefore(day)||d.isBefore(day.minusDays(30)))return;
                }else{
                    YearMonth m=YearMonth.parse(e.getKey()),current=YearMonth.from(day);
                    if(!m.isBefore(current)||m.isBefore(current.minusMonths(12)))return;
                }
                points.set(e.getKey(),e.getValue());
            }catch(DateTimeException ignored){ /* no guessed dates */ }
        });
        if(!points.isEmpty())dest.set(key,points);
    }
    // Whitelist typed facts. Never persist raw page text, HTML, credentials or browser state.
    ObjectNode normalize(String asin,JsonNode raw,Instant now){
        if(!asin.equals(raw.path("asin").asText())||!"US".equals(raw.path("site").asText()))
            throw new OalurChannel.Halt(OalurChannel.Failure.LAYOUT);
        ObjectNode d=json.createObjectNode();
        LocalDate day=now.atZone(ZoneId.of("America/Los_Angeles")).toLocalDate();
        for(String k:List.of("sales30","last1","ratingCount","reviewCount","bsr","subBsr"))
            if(units(raw.path(k)))d.set(k,raw.get(k));
        for(String field:List.of("fbaFee","commission","growth","revenue","sellerCount","variants")){
            var value=raw.path(field);
            if(value.isNumber()&&Math.abs(value.asDouble())<1e12&&(value.asDouble()>=0||field.equals("growth")))d.set(field,value);
        }
        if(raw.path("price").isNumber()&&raw.path("price").asDouble()>=0&&raw.path("price").asDouble()<1e8)d.set("price",raw.get("price"));
        if(raw.path("rating").isNumber()&&raw.path("rating").asDouble()>=0&&raw.path("rating").asDouble()<=5)d.set("rating",raw.get("rating"));
        if(Set.of("AVAILABLE","UNAVAILABLE").contains(raw.path("availability").asText("")))d.set("availability",raw.get("availability"));
        if(raw.path("purchases").asText().matches("[0-9]{1,10}[+]?"))d.put("purchases",raw.get("purchases").asText());
        Map.of("title",500,"brand",160,"weight",80,"dimensions",120).forEach((k,max)->{
            var text=raw.path(k).asText("").strip();
            if(raw.path(k).isTextual()&&!text.isBlank()&&text.length()<=max&&text.chars().noneMatch(Character::isISOControl))d.put(k,text);
        });
        String url=raw.path("imageUrl").asText("");
        if(allowedImage(url))d.put("imageUrl",url);
        if(raw.hasNonNull("listedAt")){
            try{
                var listed=LocalDate.parse(raw.path("listedAt").asText());
                if(!listed.isAfter(day))d.put("listedAt",listed.toString());
            }catch(DateTimeException ignored){ /* Do not infer dates from listing age. */ }
        }
        ArrayNode bullets=json.createArrayNode();
        for(var line:raw.path("bullets")){
            if(line.isTextual()&&!line.asText().isBlank()&&line.asText().length()<=1500&&bullets.size()<5)
                bullets.add(line.asText().strip());
        }
        if(!bullets.isEmpty())d.set("bullets",bullets);
        series(d,raw,"daily",day);series(d,raw,"monthly",day);
        ArrayNode terms=json.createArrayNode();
        for(JsonNode word:raw.path("keywords")){
            String text=word.path("term").asText("").strip();
            if(terms.size()>=KEYWORD_LIMIT)break;
            if(!validTerm(word.path("term")))continue;
            var entry=json.createObjectNode().put("term",text);
            for(String k:List.of("searches30","avgDaily","searchVolume","organic","sponsored"))if(units(word.path(k)))entry.set(k,word.get(k));
            var cpc=word.path("cpc");
            if(cpc.isNumber()&&cpc.asDouble()>=0&&Double.isFinite(cpc.asDouble()))entry.set("cpc",cpc);
            if(word.path("change").isNumber()&&Double.isFinite(word.get("change").asDouble()))entry.set("change",word.get("change"));
            terms.add(entry);
        }
        if(!terms.isEmpty())d.set("keywords",terms);
        if(d.isEmpty())return d;
        if(raw.path("parent").asText().matches("[A-Z0-9]{10}"))d.put("parent",raw.get("parent").asText());
        d.put("asin",asin).put("site","US").put("observedAt",now.toString()).put("asOf",day.toString()).put("source","鸥鹭");
        return d;
    }
    String save(String run,String asin,JsonNode raw,Instant now){
        var d=normalize(asin,raw,now);
        if(d.isEmpty())return "EMPTY";
        d.put("channel","API");
        if(d.has("last1")){
            // last1 is a rolling observation. Preserve the date we observed it, never backdate a sale.
            LocalDate day=LocalDate.parse(d.path("asOf").asText());
            var series=d.putObject("daily");
            latest(asin).filter(x->"API".equals(x.path("channel").asText())).ifPresent(x->
                x.path("daily").fields().forEachRemaining(e->{
                    try{
                        LocalDate date=LocalDate.parse(e.getKey());
                        if(date.isAfter(day.minusDays(30))&&date.isBefore(day)&&units(e.getValue()))
                            series.set(e.getKey(),e.getValue());
                    }catch(DateTimeException ignored){ /* Ignore invalid legacy points. */ }
                }));
            series.set(day.toString(),d.get("last1"));
        }
        db.sql("INSERT INTO oalur_snapshot(asin,observed_at,run_id,payload) VALUES(:a,:t,:id,:p)")
            .param("a",asin).param("t",now.toString()).param("id",run).param("p",d.toString()).update();
        return d.has("sales30")?"DONE":"PARTIAL";
    }
}
