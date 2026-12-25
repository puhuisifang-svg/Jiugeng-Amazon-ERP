package com.jiugeng.erp.oalur;

import com.jiugeng.erp.catalogmedia.ExternalImageSource;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Authorize only the latest, exact US image of an ASIN still visible in the caller's domain. */
@Configuration(proxyBeanMethods=false) @Profile("!mock")
class OalurImages {
    @Bean ExternalImageSource discoveryImages(JdbcClient db){
        return new ExternalImageSource(){
            public String permission(){return "selection.read";}
            public boolean contains(String url){
                return OalurSnapshots.allowedImage(url)&&db.sql("SELECT image_url FROM oalur_pool WHERE kind='PROFILE' AND image_url=:url")
                    .param("url",url).query(String.class).list().contains(url);
            }
            public List<String> page(String after,int limit){return List.of();}
        };
    }
    @Bean ExternalImageSource monitorOalurImages(JdbcClient db,OalurSnapshots snapshots,List<OalurTargets> targets){
        return new Source("monitoring.read",OalurTargets.MONITOR,db,snapshots,targets);
    }
    @Bean ExternalImageSource candidateOalurImages(JdbcClient db,OalurSnapshots snapshots,List<OalurTargets> targets){
        return new Source("selection.read",OalurTargets.CANDIDATE,db,snapshots,targets);
    }
    @Bean ExternalImageSource syncOalurImages(JdbcClient db,OalurSnapshots snapshots,List<OalurTargets> targets){
        return new Source("system.users.manage",OalurTargets.MONITOR|OalurTargets.CANDIDATE,db,snapshots,targets);
    }
    record Source(String permission,int scope,JdbcClient db,OalurSnapshots snapshots,List<OalurTargets> targets)
            implements ExternalImageSource {
        private List<String> images(Collection<String> ids){
            if(ids.isEmpty())return List.of();
            Set<String> visible=new TreeSet<>();
            for(var domain:targets)if((scope&domain.scope())!=0){
                for(var row:domain.matching(ids))if(ids.contains(row.asin()))visible.add(row.asin());
            }
            var data=snapshots.latestFor(visible);
            Set<String> urls=new LinkedHashSet<>();
            for(String asin:visible){
                var item=data.get(asin);
                if(item==null||!asin.equals(item.path("asin").asText())||!"US".equals(item.path("site").asText()))continue;
                String url=item.path("imageUrl").asText("");
                if(OalurSnapshots.allowedImage(url))urls.add(url);
            }
            return List.copyOf(urls);
        }
        public boolean contains(String url){
            if(!OalurSnapshots.allowedImage(url))return false;
            String pattern="%\""+url.replace("%","!%").replace("_","!_")+"\"%";
            var ids=db.sql("SELECT DISTINCT asin FROM oalur_snapshot WHERE payload LIKE :pattern ESCAPE '!' UNION SELECT asin FROM oalur_pool WHERE kind='PROFILE' AND image_url=:url").param("url",url)
                .param("pattern",pattern).query(String.class).list();
            return images(ids).contains(url);
        }
        public List<String> page(String after,int limit){return scan(after,limit).urls();}
        @Override public Batch scan(String after,int limit){
            // The union covers both modules. Schedule each mirror once, independent of viewer permissions.
            if(scope!=(OalurTargets.MONITOR|OalurTargets.CANDIDATE)||limit<=0)return new Batch(List.of(),"");
            var ids=db.sql("SELECT DISTINCT asin FROM oalur_snapshot WHERE asin>:after ORDER BY asin LIMIT :limit")
                .param("after",after).param("limit",limit).query(String.class).list();
            return new Batch(images(ids),ids.size()<limit?"":ids.getLast());
        }
    }
}
