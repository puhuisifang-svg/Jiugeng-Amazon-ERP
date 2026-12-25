package com.jiugeng.erp.watch;

import com.jiugeng.erp.catalogmedia.ExternalImageSource;
import com.jiugeng.erp.oalur.OalurStorefront;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component @Profile("!mock")
record WatchMarketImages(JdbcClient db,OalurStorefront market) implements ExternalImageSource {
    public String permission(){return "watch.read";}
    public List<String> page(String after,int limit){return List.of();}
    public boolean contains(String url){
        var ids=market.imageAsins(url);
        return !ids.isEmpty()&&db.sql("""
            SELECT 1 FROM watch_presence p JOIN watch_store s ON s.id=p.store_id
            WHERE s.removed=FALSE AND p.asin IN (:ids) LIMIT 1
            """).param("ids",ids).query(Integer.class).optional().isPresent();
    }
}
