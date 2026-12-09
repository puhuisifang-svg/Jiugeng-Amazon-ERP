package com.jiugeng.erp.dashboard;

import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.iam.AuditTrail;
import com.jiugeng.erp.objectstorage.PrivateObjectStorage;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** Attach one shipment's generated PDF in the caller's export transaction. */
@Service
public class ShipmentGeneratedDocuments {
    private final JdbcClient jdbc;private final PrivateObjectStorage objects;private final AuditTrail audit;
    ShipmentGeneratedDocuments(JdbcClient jdbc,PrivateObjectStorage objects,AuditTrail audit){this.jdbc=jdbc;this.objects=objects;this.audit=audit;}
    @Transactional(propagation=Propagation.MANDATORY)
    public void attachCartonLabel(String exportId,String shipmentId,String customerProductId,String name,byte[] content,java.util.List<String> previousExportIds,AuthenticatedActor actor){
        var row=jdbc.sql("SELECT product_id,variant_id,customer_product_id,status FROM dashboard_today_shipment WHERE id=:id FOR UPDATE")
            .param("id",shipmentId).query((r,n)->new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4)}).optional()
            .orElseThrow(()->new DashboardException(404,"SHIPMENT_DOCUMENT_NOT_FOUND","发货记录不存在"));
        if(row[1]==null||!java.util.Objects.equals(row[2],customerProductId)||"ARCHIVED".equals(row[3]))throw new DashboardException(409,"SHIPMENT_STATE_INVALID","发货记录已变化，请重新生成外箱标");
        String id=UUID.nameUUIDFromBytes(("carton:"+exportId+":"+shipmentId).getBytes(StandardCharsets.UTF_8)).toString();
        if(jdbc.sql("SELECT COUNT(*) FROM dashboard_shipment_document WHERE id=:id").param("id",id).query(Long.class).single()>0)return;
        objects.putDocument("shipment-documents",id,content);
        int replaced=0;
        if(!previousExportIds.isEmpty()) {
            var previousIds=previousExportIds.stream().map(export->UUID.nameUUIDFromBytes(("carton:"+export+":"+shipmentId).getBytes(StandardCharsets.UTF_8)).toString()).toList();
            // IDs identify generated files exactly. Uploaded files and immutable export PDFs are retained.
            replaced=jdbc.sql("DELETE FROM dashboard_shipment_document WHERE today_shipment_id=:shipment AND product_id=:product AND variant_id=:variant AND customer_product_id=:customerProduct AND kind='CARTON_LABEL' AND id IN (:ids)")
                .param("shipment",shipmentId).param("product",row[0]).param("variant",row[1]).param("customerProduct",customerProductId).param("ids",previousIds).update();
        }
        jdbc.sql("INSERT INTO dashboard_shipment_document(id,today_shipment_id,product_id,kind,file_name,byte_size,content,uploaded_by,variant_id,customer_product_id) VALUES(:id,:shipment,:product,'CARTON_LABEL',:name,:size,:content,:actor,:variant,:customerProduct)")
            .param("id",id).param("shipment",shipmentId).param("product",row[0]).param("name",name).param("size",content.length).param("content",content)
            .param("actor",actor.userId()).param("variant",row[1]).param("customerProduct",customerProductId).update();
        audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),"SHIPMENT_DOCUMENT_GENERATE","TODAY_SHIPMENT",shipmentId,true,null,Map.of("documentId",id,"exportId",exportId,"kind","CARTON_LABEL","replacedDocuments",replaced),"生成并更新外箱标签"));
    }
}
