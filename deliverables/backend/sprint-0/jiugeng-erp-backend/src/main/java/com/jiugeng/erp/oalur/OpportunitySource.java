package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service @Profile("!mock")
public class OpportunitySource {
    private final JdbcClient db;
    private final OalurStore store;
    private final OalurSnapshots snapshots;
    private final ObjectMapper json;
    OpportunitySource(JdbcClient db,OalurStore store,OalurSnapshots snapshots,ObjectMapper json){
        this.db=db;this.store=store;this.snapshots=snapshots;this.json=json;
    }
    private boolean same(JsonNode field,JsonNode saved){
        if(field.isNumber()&&saved.isNumber())return field.decimalValue().compareTo(saved.decimalValue())==0;
        if(field.isObject()&&saved.isObject())return field.size()==saved.size()&&field.properties().stream()
            .allMatch(e->same(e.getValue(),saved.path(e.getKey())));
        if(field.isArray()&&saved.isArray()){
            if(field.size()!=saved.size())return false;
            for(int i=0;i<field.size();i++)if(!same(field.path(i),saved.path(i)))return false;
            return true;
        }
        return field.equals(saved);
    }
    private boolean contains(JsonNode rows,JsonNode term){
        if(!term.isObject()||term.path("term").asText("").isBlank())return false;
        for(var row:rows)if(same(term,row))return true;
        return false;
    }
    // Validate supplier facts against their source, leaving the user's cost assumptions editable.
    public boolean current(String query,String input,String expectedAsin,JsonNode frozen){
        JsonNode doc;
        try{doc=json.readTree(input);}catch(Exception malformed){return false;}
        if(doc==null||!doc.isObject())return false;
        var proof=query==null?doc:doc.path("资料");
        var product=proof.path("product");
        if(query!=null){
            var data=db.sql("SELECT kind,payload,received,empty_at,query_json FROM oalur_pool WHERE cache_id LIKE :id AND payload IS NOT NULL")
                .param("id",query+"%").query((r,n)->{
                    var kind=r.getString(1);
                    var value=store.decode(r.getString(2));
                    if(r.getObject(4)!=null||OalurWords.expiry(kind,value,r.getLong(3),store.policy())<=Instant.now().getEpochSecond())return false;
                    var rows=value.path(kind.equals("REVERSE")?"keywords":"rows");
                    if(!contains(rows,proof.path("term")))return false;
                    for(var item:doc.path("同批对照"))if(!contains(rows,item))return false;
                    if(kind.startsWith("EXACT")){
                        var evidence=new java.util.ArrayList<JsonNode>();
                        for(var row:rows)if(same(proof.path("term"),row)||contains(doc.path("同批对照"),row))evidence.add(row);
                        return store.words.current(kind,proof.path("term").path("period").asText(),evidence,r.getString(5)==null&&!value.has("_sources"));
                    }
                    return true;
                }).optional().orElse(false);
            if(!data)return false;
        }
        if(product.isMissingNode())return query!=null||proof.has("assumptions")||!proof.path("reviews").isEmpty();
        var asin=product.path("asin").asText("");
        if(!"US".equals(product.path("site").asText())||!asin.matches("[A-Z0-9]{10}")||(query==null&&!asin.equals(expectedAsin)))return false;
        boolean snapshot="转入快照".equals(proof.path("商品来源").asText());
        JsonNode saved=snapshot?frozen:snapshots.latest(asin).orElse(null);
        if(saved==null||!asin.equals(saved.path("asin").asText()))return false;
        for(var entry:product.properties()){
            String key=entry.getKey();var field=entry.getValue();var actual=saved.path(key);
            if(key.equals("keywords")&&field.isArray()&&field.size()<=12){
                for(int i=0;i<field.size();i++)if(!same(field.path(i),actual.path(i)))return false;
            }else if(key.equals("title")&&actual.isTextual()){
                if(!field.asText().equals(actual.asText().substring(0,Math.min(230,actual.asText().length()))))return false;
            }else if(!same(field,actual))return false;
        }
        return true;
    }
    public record Evidence(String title,long version){}
    public Evidence get(String id,boolean lock){
        if(!id.matches("[0-9a-f]{36}"))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"无效的市场资料");
        return db.sql("SELECT subject,received FROM oalur_pool WHERE cache_id LIKE :id AND payload IS NOT NULL AND kind IN ('SEARCH','EXACT_WEEK','EXACT_MONTH','WEEK','MONTH','MARKET','REVERSE')"+(lock?" FOR UPDATE":""))
            .param("id",id+"%").query((r,n)->new Evidence(r.getString(1),r.getLong(2))).optional()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"市场资料不存在"));
    }
}
