package com.jiugeng.erp.dashboard;

import static com.jiugeng.erp.dashboard.DashboardTypes.*;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.iam.AuditTrail;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FBA batches use the same shipment rows and lifecycle as domestic arrangements. */
@Service
class ShipmentBatchService {
    private final JdbcClient jdbc;
    private final DashboardRepository repository;
    private final DashboardService shipments;
    private final AuditTrail audit;
    ShipmentBatchService(JdbcClient jdbc,DashboardRepository repository,DashboardService shipments,AuditTrail audit){this.jdbc=jdbc;this.repository=repository;this.shipments=shipments;this.audit=audit;}

    @Transactional
    FbaBatch create(BatchDetails raw,String scope,List<DashboardController.ShipmentRequest> items,String key,AuthenticatedActor actor){
        validateItems(scope,items);key(key);var details=clean(raw);String hash=hash(List.of(details,scope,items));
        var prior=prior(actor,"FBA_BATCH_CREATE",key,hash);if(prior!=null)return repository.batch(prior.resourceId());
        String id=UUID.randomUUID().toString();
        jdbc.sql("INSERT INTO dashboard_fba_batch(id,customer_id,name,details,created_by) VALUES(:id,:customer,:name,:details,:actor)")
            .param("id",id).param("customer",details.customerId()).param("name",details.name()).param("details",repository.json(details)).param("actor",actor.userId()).update();
        createItems(id,scope,items,key,actor);
        var result=repository.batch(id);record(actor,id,null,result,"创建国外发货批次及商品");
        repository.insertCommand(new Command(actor.userId(),"FBA_BATCH_CREATE",key,hash,"FBA_SHIPMENT_BATCH",id));return result;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    FbaBatch add(String id,long version,String scope,List<DashboardController.ShipmentRequest> items,String key,AuthenticatedActor actor){
        validateItems(scope,items);key(key);String hash=hash(List.of(id,version,scope,items));
        lock(id);var prior=prior(actor,"FBA_BATCH_ADD",key,hash);if(prior!=null)return repository.batch(prior.resourceId());
        var before=repository.batch(id);if(before.version()!=version)throw conflict();
        createItems(id,scope,items,key,actor);
        if(jdbc.sql("UPDATE dashboard_fba_batch SET version=version+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id AND version=:version").param("id",id).param("version",version).update()!=1)throw conflict();
        var result=repository.batch(id);record(actor,id,before,result,"向国外批次添加发货商品");
        repository.insertCommand(new Command(actor.userId(),"FBA_BATCH_ADD",key,hash,"FBA_SHIPMENT_BATCH",id));return result;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    FbaBatch update(String id,BatchDetails raw,long version,AuthenticatedActor actor){
        lock(id);var before=repository.batch(id);var details=clean(raw);
        if(!before.details().customerId().equals(details.customerId()))throw invalid("已有批次不能更换备货主体");
        if(jdbc.sql("UPDATE dashboard_fba_batch SET name=:name,details=:details,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id AND version=:version")
            .param("name",details.name()).param("details",repository.json(details)).param("id",id).param("version",version).update()!=1)throw conflict();
        var result=repository.batch(id);record(actor,id,before,result,"更新国外批次信息，已确认发货快照保持");return result;
    }
    private void createItems(String id,String scope,List<DashboardController.ShipmentRequest> items,String key,AuthenticatedActor actor){
        for(int i=0;i<items.size();i++){
            var raw=items.get(i).input();var line=raw.fba();
            var input=new ShipmentInput(raw.date(),raw.productId(),raw.imageId(),raw.quantity(),raw.boxCount(),raw.remark(),raw.latestShipAt(),raw.variantId(),raw.customerProductId(),null,ShipmentType.FBA,new FbaLine(id,line==null?null:line.labelCode(),line==null?null:line.unitsPerBox()),raw.remarkFormat());
            String itemKey=hash(List.of(id,scope,key,i));
            if(scope.equals("today-shipments"))shipments.createToday(input,itemKey,actor);else shipments.createPendingShipment(input,itemKey,actor);
        }
    }
    private void validateItems(String scope,List<DashboardController.ShipmentRequest> items){
        if(!Set.of("today-shipments","pending-shipments").contains(scope))throw invalid("发货类型无效");
        if(items==null||items.isEmpty()||items.size()>200)throw invalid("每批请选择1至200个商品");
        Set<String> ids=new HashSet<>();for(var item:items){if(item==null||!ids.add(item.customerProductId()))throw invalid("同一次添加不能重复选择商品");}
    }
    private BatchDetails clean(BatchDetails d){
        if(d==null)throw invalid("请填写国外发货信息");
        return new BatchDetails(text(d.name(),128,false),text(d.customerId(),36,true),text(d.merchant(),128,false),text(d.market(),100,false),text(d.warehouse(),128,false),text(d.destination(),500,false),text(d.transport(),64,false),text(d.reference(),200,false));
    }
    private String text(String raw,int max,boolean required){String v=raw==null?"":raw.trim();if(v.length()>max||(required&&v.isEmpty()))throw invalid("发货信息缺失或内容过长");return v;}
    private void lock(String id){jdbc.sql("SELECT id FROM dashboard_fba_batch WHERE id=:id FOR UPDATE").param("id",id).query(String.class).optional().orElseThrow(()->new DashboardException(404,"FBA_BATCH_NOT_FOUND","国外批次不存在"));}
    private void key(String key){if(key==null||!key.matches("[A-Za-z0-9._:-]{1,128}"))throw invalid("请求标识无效");}
    private Command prior(AuthenticatedActor actor,String operation,String key,String hash){var prior=repository.command(actor.userId(),operation,key).orElse(null);if(prior!=null&&!prior.payloadHash().equals(hash))throw new DashboardException(409,"IDEMPOTENCY_KEY_CONFLICT","请求标识已用于不同内容");return prior;}
    private String hash(Object value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(repository.json(value).getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
    private void record(AuthenticatedActor actor,String id,FbaBatch before,FbaBatch after,String detail){audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),"FBA_SHIPMENT_BATCH_UPDATE","FBA_SHIPMENT_BATCH",id,true,before==null?null:Map.of("batch",before),Map.of("batch",after),detail));}
    private DashboardException invalid(String message){return new DashboardException(400,"FBA_BATCH_INVALID",message);}
    private DashboardException conflict(){return new DashboardException(409,"FBA_BATCH_VERSION_CONFLICT","批次已更新，请刷新后重新编辑");}
}
