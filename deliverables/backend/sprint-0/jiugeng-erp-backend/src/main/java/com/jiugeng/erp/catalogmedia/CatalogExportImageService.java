package com.jiugeng.erp.catalogmedia;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
class CatalogExportImageService implements CatalogExportImages {
    private final JdbcClient jdbc;
    private final CatalogImageStore store;
    CatalogExportImageService(JdbcClient jdbc,CatalogImageStore store){this.jdbc=jdbc;this.store=store;}
    public Optional<byte[]> thumbnail(String imageId,String cachedUrl){
        Optional<String> key=Optional.empty();
        if(imageId!=null&&!imageId.isBlank())key=jdbc.sql("SELECT thumbnail_storage_key FROM catalog_image_asset WHERE id=:id AND status='ACTIVE' AND purpose IN ('SKU_MAIN','PRODUCT_MAIN')").param("id",imageId).query(String.class).optional();
        else if(cachedUrl!=null&&!cachedUrl.isBlank())key=jdbc.sql("SELECT thumbnail_key FROM catalog_external_image WHERE source_url=:url AND thumbnail_key IS NOT NULL").param("url",cachedUrl).query(String.class).optional();
        if(key.isEmpty())return Optional.empty();
        try{return Optional.of(store.read(key.get()));}catch(java.io.IOException e){return Optional.empty();}
    }
}
