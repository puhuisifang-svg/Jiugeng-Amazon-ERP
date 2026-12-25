package com.jiugeng.erp.sample;

import com.jiugeng.erp.catalogmedia.CatalogImageGateway;
import com.jiugeng.erp.iam.AuthenticatedActor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service @Profile("!mock") @Transactional
public class SampleHandoverGateway {
    private final org.springframework.jdbc.core.simple.JdbcClient db;
    private final SampleController samples;
    SampleHandoverGateway(SampleController samples,org.springframework.jdbc.core.simple.JdbcClient db){
        this.samples=samples;
        this.db=db;
    }

    /** Only the live storage location is exposed to the development receipt projection. */
    @Transactional(readOnly=true)
    public java.util.Map<String,String> currentLocations(java.util.List<String> ids){
        if(ids.isEmpty())return java.util.Map.of();
        var locations=new java.util.HashMap<String,String>();
        db.sql("SELECT id,location_code FROM sample_location WHERE id IN (:ids) AND deletion_key=''")
            .param("ids",ids).query((rs,n)->locations.put(rs.getString(1),rs.getString(2))).list();
        return locations;
    }

    public String register(String reservedId,String productId,String skuId,String locationCode,String style,
                           String photoId,AuthenticatedActor actor) {
        var input=new SampleController.Input(productId,skuId,locationCode,null,null,null,style,
                "新品开发 · 定样入库",null,null,null);
        try {
            // Idempotency is guaranteed by locking the handover and using its UUID as sample primary key.
            return samples.createFinal(input,null,actor,reservedId,photoId).id();
        } catch(CatalogImageGateway.AttachmentException e){
            throw new ResponseStatusException(HttpStatusCode.valueOf(e.status()),e.getMessage());
        }
    }
}
