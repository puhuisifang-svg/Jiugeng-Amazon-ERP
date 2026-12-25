package com.jiugeng.erp.monitoring;

import com.jiugeng.erp.oalur.OalurTargets;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component @Profile("!mock")
record OalurMonitorTargets(JdbcClient db,com.fasterxml.jackson.databind.ObjectMapper json) implements OalurTargets {
    public int scope(){return MONITOR;}
    public List<Target> targets(){
        return matching(null);
    }
    public List<Target> matching(java.util.Collection<String> ids){
        String sql="SELECT asin,baseline_json FROM monitor_target WHERE marketplace='US' AND enabled=TRUE AND removed=FALSE";
        var rows=ids==null?db.sql(sql):db.sql(sql+" AND asin IN (:ids)").param("ids",ids);
        return rows.query((r,n)->{
                String asin=r.getString(1),source=r.getString(2);
                if(source!=null)try{
                    var fields=json.readTree(source);
                    return new Target(asin,fields.path("title").asText(""),OalurTargets.primaryImage(fields));
                }catch(java.io.IOException ignored){ /* keep the ASIN even if historical metadata is unavailable */ }
                return new Target(asin,"");
            }).list();
    }
}
