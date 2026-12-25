package com.jiugeng.erp.selection;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiugeng.erp.oalur.OalurTargets;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component @Profile("!mock")
record OalurCandidateTargets(JdbcClient db,ObjectMapper json) implements OalurTargets {
    public int scope(){return CANDIDATE;}
    public List<Target> targets(){
        return matching(null);
    }
    public List<Target> matching(java.util.Collection<String> ids){
        String sql="""
            SELECT c.asin,c.title,w.document_json,o.observation_json FROM selection_candidate c
            LEFT JOIN launch_observation o ON o.entity_id=c.id
            LEFT JOIN launch_workspace w ON w.kind='CANDIDATE' AND w.entity_id=c.id
            WHERE c.deleted_at IS NULL AND c.asin IS NOT NULL
            """;
        var rows=ids==null?db.sql(sql):db.sql(sql+" AND c.asin IN (:ids)").param("ids",ids);
        return rows.query((r,n)->{
                String doc=r.getString(3),observed=r.getString(4),title=r.getString(2),image="";
                if(observed!=null)try{
                    var raw=json.readTree(observed);
                    image=OalurTargets.primaryImage(raw);
                    if(title==null||title.isBlank()||title.equalsIgnoreCase(r.getString(1)))title=raw.path("title").asText(title);
                }catch(java.io.IOException ignored){ /* Preserve the workspace fallback. */ }
                if(doc!=null){
                    try{
                        var d=json.readTree(doc);
                        if(!CandidateMarket.eligible(d))return null;
                        String manual=OalurTargets.primaryImage(d);
                        return new Target(r.getString(1),title,manual.isEmpty()?image:manual);
                    }catch(java.io.IOException e){return null;}
                }
                return new Target(r.getString(1),title,image);
            }).list().stream().filter(java.util.Objects::nonNull).toList();
    }
}
