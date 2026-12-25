package com.jiugeng.erp.product;

import static com.jiugeng.erp.product.ProductTypes.*;
import com.jiugeng.erp.catalogmedia.CatalogImageGateway;
import com.jiugeng.erp.iam.AuditTrail;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Only exposes the two writes needed by development. Never replaces sibling SKUs or purchasing data. */
@Service @Profile("!mock") @Transactional
public class ProductHandoverGateway {
    private final ProductRepository repo;
    private final ProductService service;
    private final JdbcClient jdbc;
    private final CatalogImageGateway images;
    private final AuditTrail audit;
    ProductHandoverGateway(ProductRepository repo, ProductService service, JdbcClient jdbc, CatalogImageGateway images, AuditTrail audit) {
        this.repo=repo;this.service=service;this.jdbc=jdbc;this.images=images;this.audit=audit;
    }

    public record Result(String productId,String productName,String skuId,String skuName,String skuCode) {}

    public void lock(String productId){
        try{repo.lockProduct(productId);}
        catch(ProductException e){throw new ResponseStatusException(HttpStatusCode.valueOf(e.status()),e.getMessage());}
    }

    public Result receive(String productId,String productName,String skuId,String skuName,String skuCode,
                          String imageAssetId,AuthenticatedActor actor) {
        try {
            if(skuId!=null&&!skuId.isBlank()) {
                if(productId==null||productId.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"关联 SKU 必须选择对应父体");
                var parent=active(productId);
                var sku=activeSku(parent,skuId);
                if(imageAssetId!=null)replaceImage(parent,sku,imageAssetId,actor);
                return result(parent,sku);
            }
            var input=new VariantInput(null,skuCode,skuName,null,null,null,null,null,null,null,null,null,
                    VariantStatus.ACTIVE,imageAssetId,null,null,List.of(),List.of());
            if(productId==null||productId.isBlank()) {
                var parent=service.create(new ProductInput(null,productName,null,null,ProductStatus.ACTIVE,null,List.of(input),null),actor,false);
                return result(parent,parent.variants().getFirst());
            }
            var parent=active(productId);
            return result(parent,service.appendForHandover(productId,input,actor));
        } catch(ProductException e){throw new ResponseStatusException(HttpStatusCode.valueOf(e.status()),e.getMessage());}
    }

    public void setCover(String productId,String skuId,String imageAssetId,AuthenticatedActor actor) {
        try {
            var parent=active(productId);
            replaceImage(parent,activeSku(parent,skuId),imageAssetId,actor);
        } catch(ProductException e){throw new ResponseStatusException(HttpStatusCode.valueOf(e.status()),e.getMessage());}
    }
    private void replaceImage(ProductView parent,VariantView sku,String imageId,AuthenticatedActor actor) {
        if(imageId==null||imageId.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"请选择识别图");
        if(imageId.equals(sku.imageAssetId()))return;
        try {
            images.attach(imageId,CatalogImageGateway.Purpose.SKU_MAIN,"PRODUCT_VARIANT",sku.id(),actor);
            int count=jdbc.sql("""
                    UPDATE product_variant SET main_image_asset_id=:image,main_image_url=NULL,
                        version=version+1,updated_at=CURRENT_TIMESTAMP
                    WHERE product_id=:parent AND id=:sku AND version=:version AND deleted_at IS NULL
                    """).param("image",imageId).param("parent",parent.id()).param("sku",sku.id()).param("version",sku.version()).update();
            if(count!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"SKU 已更新，请刷新后重试");
            images.releaseReplaced(sku.imageAssetId(),imageId,"PRODUCT_VARIANT",sku.id());
            repo.touchProduct(parent.id(),actor.userId());
            audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),
                    "PRODUCT_SKU_UPDATE","PRODUCT_VARIANT",sku.id(),true,Map.of("主图",java.util.Objects.toString(sku.imageAssetId(),"")),
                    Map.of("主图",imageId),"更新 SKU 识别主图"));
        } catch(CatalogImageGateway.AttachmentException e){throw new ResponseStatusException(HttpStatusCode.valueOf(e.status()),e.getMessage());}
    }
    private ProductView active(String id){
        repo.lockProduct(id);
        var parent=service.product(id,false);
        if(parent.status()!=ProductStatus.ACTIVE)throw new ResponseStatusException(HttpStatus.CONFLICT,"父体未启用，请重新选择");
        return parent;
    }
    private VariantView activeSku(ProductView parent,String skuId) {
        return parent.variants().stream().filter(s->s.id().equals(skuId)&&s.status()==VariantStatus.ACTIVE)
                .findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"请选择该父体下启用的 SKU"));
    }
    private Result result(ProductView p,VariantView v){return new Result(p.id(),p.productName(),v.id(),v.variantName(),v.skuCode());}
}
