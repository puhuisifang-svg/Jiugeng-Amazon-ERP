package com.jiugeng.erp.dashboard;

import com.jiugeng.erp.ShipmentQuantity;
import static com.jiugeng.erp.dashboard.DashboardTypes.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiugeng.erp.iam.AuditTrail;
import com.jiugeng.erp.iam.AuditHistoryLookup;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.product.ProductLookup;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DashboardService {
    static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private final com.jiugeng.erp.development.DevelopmentWorklist development;
    private final DashboardRepository repository;
    private final ProductLookup products;
    private final com.jiugeng.erp.customer.CustomerProductLookup customerProducts;
    private final DashboardImageStore images;
    private final AuditTrail audit;
    private final AuditHistoryLookup auditHistory;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final long orphanHours;
    private final OrderShipmentService orderShipments;

    DashboardService(DashboardRepository repository, ProductLookup products, com.jiugeng.erp.customer.CustomerProductLookup customerProducts, DashboardImageStore images,
            AuditTrail audit, AuditHistoryLookup auditHistory, ObjectMapper objectMapper, Clock clock,
            @Value("${app.dashboard.image-orphan-hours:24}") long orphanHours, OrderShipmentService orderShipments, com.jiugeng.erp.development.DevelopmentWorklist development) {
        this.development=development;
        this.orderShipments=orderShipments;
        this.repository=repository;this.products=products;this.customerProducts=customerProducts;this.images=images;this.audit=audit;this.auditHistory=auditHistory;
        this.objectMapper=objectMapper;this.clock=clock;this.orphanHours=orphanHours;
    }

    @Transactional(readOnly=true)
    HomeSlice<TodayShipment> homeToday(){var date=businessDate();return HomeSlice.of(repository.homeToday(date),
            repository.countHomeToday(date),date,clock.instant());}
    @Transactional(readOnly=true)
    HomeSlice<PendingShipment> homePendingShipments(){var date=businessDate();return HomeSlice.of(
            repository.homePendingShipments(),repository.countHomePendingShipments(),date,clock.instant());}
    @Transactional(readOnly=true)
    HomeSlice<HomePendingProduct> homePendingProducts(){
        var orders=development.factory();
        return HomeSlice.of(orders.stream().map(p->new HomePendingProduct(
            p.id(),p.name(),p.coverId(),null,null,p.remark(),p.endDate(),p.projectId(),p.number(),p.owner(),"ACTIVE",1
        )).toList(),orders.size(),businessDate(),clock.instant());
    }
    private HomePendingProduct productionItem(com.jiugeng.erp.development.DevelopmentWorklist.Item p){return new HomePendingProduct(p.id(),p.name(),p.coverId(),null,null,p.remark(),p.endDate(),p.id(),p.number(),p.owner(),p.state(),p.stage());}
    @Transactional(readOnly=true)
    Page<HomePendingProduct> productionProducts(String keyword,LocalDate from,LocalDate to,int page,int size){
        range(from,to);var projects=development.pending(keyword,from,to,page,size);
        return Page.of(projects.items().stream().map(this::productionItem).toList(),page,size,projects.total());
    }

    @Transactional(readOnly=true)
    Page<TodayShipment> todayPage(String keyword,TodayStatus status,LocalDate from,LocalDate to,int page,int size,String orderId,ShipmentType shipmentType,ShipmentPeriod period){
        range(from,to);
        if (period!=null && status!=TodayStatus.ACTIVE) throw invalid("今日和往日范围仅适用于未发货记录");
        return repository.todayPage(text(keyword,128),status,from,to,page,size,orderId,shipmentType,period,businessDate());}
    @Transactional(readOnly=true)
    Page<PendingShipment> pendingShipmentPage(String keyword,PendingShipmentStatus status,LocalDate from,LocalDate to,int page,int size,String orderId,ShipmentType shipmentType){
        range(from,to);return repository.pendingShipmentPage(text(keyword,128),status,from,to,page,size,orderId,shipmentType);}
    @Transactional(readOnly=true)
    Page<PendingProduct> pendingProductPage(String keyword,PendingProductStatus status,LocalDate from,LocalDate to,int page,int size){
        range(from,to);return repository.pendingProductPage(text(keyword,128),status,from,to,page,size);}

    @Transactional
    TodayShipment createToday(ShipmentInput raw,String key,AuthenticatedActor actor){
        ShipmentInput input=shipment(raw);String hash=hash(input);var prior=command(actor,"TODAY_CREATE",key,hash);
        if(prior!=null)return today(prior.resourceId());
        if(input.date().isAfter(businessDate()))throw invalid("今日发货只能登记当天或历史安排");
        var product=sku(input);String id=UUID.randomUUID().toString();
        repository.insertToday(id,input,product.productCode(),product.name(),null,actor.userId(),customerProducts.shippingUnit(input.customerProductId()));
        repository.shipmentContext("dashboard_today_shipment",id,input);
        attach(input.imageId(),ImagePurpose.SHIPMENT,"TODAY_SHIPMENT",id,actor);
        TodayShipment created=today(id);record(actor,"DASHBOARD_TODAY_CREATE","TODAY_SHIPMENT",id,null,snapshot(created),"新增当日发货安排");
        saveCommand(actor,"TODAY_CREATE",key,hash,"TODAY_SHIPMENT",id);return created;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    TodayShipment updateToday(String id,ShipmentInput raw,long version,String correctionReason,AuthenticatedActor actor){
        TodayShipment before=today(id);if(before.status()!=TodayStatus.ACTIVE)throw state();
        if(before.shipDate().isBefore(businessDate()))required(correctionReason,"历史更正原因",500);
        raw=retainContext(raw,before.shipmentType(),before.fba(),before.remark(),before.remarkFormat());
        ShipmentInput input=shipment(retainBinding(raw,before.customerProduct()));var product=sku(input);
        String unit=editedUnit(input,before.customerProduct(),before.quantityUnit());
        orderShipments.change("TODAY",id,input.quantity(),input.customerProductId(),"UPDATE",actor);
        if(input.customerProduct()==before.customerProduct()) product=new ProductLookup.ProductReference(before.productId(),before.productCode(),before.productName(),true);
        if(input.date().isAfter(businessDate()))throw invalid("今日发货只能登记当天或历史安排");
        if(repository.updateToday(id,input,product.productCode(),product.name(),version,actor.userId(),unit)!=1)throw conflict();
        repository.shipmentContext("dashboard_today_shipment",id,input);
        orderShipments.updatePlan("TODAY",id,input);
        attach(input.imageId(),ImagePurpose.SHIPMENT,"TODAY_SHIPMENT",id,actor);
        releaseReplaced(before.imageId(),input.imageId(),"TODAY_SHIPMENT",id);
        TodayShipment updated=today(id);record(actor,"DASHBOARD_TODAY_UPDATE","TODAY_SHIPMENT",id,snapshot(before),
                snapshot(updated),before.shipDate().isBefore(businessDate())?required(correctionReason,"历史更正原因",500):"更新当日发货安排");return updated;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    TodayShipment archiveToday(String id,long version,String reason,String key,AuthenticatedActor actor){
        String cleaned=required(reason,"归档原因",500);String hash=hash(new StateCommand(id,version,cleaned));
        var prior=command(actor,"TODAY_ARCHIVE",key,hash);if(prior!=null)return today(prior.resourceId());
        TodayShipment before=today(id);
        orderShipments.change("TODAY",id,before.quantity(),before.customerProduct()==null?null:before.customerProduct().id(),"DELETE",actor);
        if(repository.archiveToday(id,version,cleaned,actor.userId(),clock.instant())!=1)throw conflict();
        TodayShipment updated=today(id);record(actor,"DASHBOARD_TODAY_ARCHIVE","TODAY_SHIPMENT",id,snapshot(before),snapshot(updated),cleaned);
        saveCommand(actor,"TODAY_ARCHIVE",key,hash,"TODAY_SHIPMENT",id);return updated;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    PendingShipment transferToPending(String id,long version,String reason,String key,AuthenticatedActor actor){
        String cleaned=required(reason,"转为待发货原因",500);
        String hash=hash(new StateCommand(id,version,cleaned));
        var prior=command(actor,"TODAY_TRANSFER_PENDING",key,hash);
        if(prior!=null)return pendingShipment(prior.resourceId());
        TodayShipment source=today(id);
        if(source.status()!=TodayStatus.ACTIVE)throw state();
        checkStoredAmounts(source.quantity(),source.boxCount(),source.fba());
        // The optimistic update and insert share one transaction: a stale click cannot duplicate a shipment.
        if(repository.archiveToday(id,version,cleaned,actor.userId(),clock.instant())!=1)throw conflict();
        var previous=source.sourcePendingShipmentId()==null?null:pendingShipment(source.sourcePendingShipmentId());
        String targetId=previous==null?UUID.randomUUID().toString():previous.id();
        var input=new ShipmentInput(previous==null?source.shipDate():previous.plannedShipDate(),source.productId(),source.imageId(),source.quantity(),
                source.boxCount(),source.remark(),previous==null?source.latestShipAt():previous.latestShipAt(),source.variantId(),source.customerProduct()==null?null:source.customerProduct().id(),source.customerProduct(),source.shipmentType(),source.fba()==null?null:source.fba().input(),source.remarkFormat());
        if(previous==null){
            repository.insertPendingShipment(targetId,input,source.productCode(),source.productName(),actor.userId(),source.quantityUnit());
            repository.linkTodayToPending(id,targetId);
        }else{
            if(repository.reopenPending(targetId,previous.version())!=1)throw conflict();
            if(repository.updatePendingShipment(targetId,input,source.productCode(),source.productName(),previous.version(),actor.userId(),source.quantityUnit())!=1)throw conflict();
        }
        repository.shipmentContext("dashboard_pending_shipment",targetId,input);
        if(source.imageId()!=null&&repository.transferTodayImage(source.imageId(),id,targetId,clock.instant())!=1)throw conflict();
        orderShipments.transfer("TODAY",id,targetId,actor);
        orderShipments.updatePlan("PENDING",targetId,input);
        var target=pendingShipment(targetId);
        record(actor,"DASHBOARD_TODAY_TRANSFER_PENDING","TODAY_SHIPMENT",id,snapshot(source),snapshot(today(id)),"转为待发货："+cleaned+"；目标记录："+targetId);
        record(actor,previous==null?"DASHBOARD_PENDING_SHIPMENT_CREATE":"DASHBOARD_PENDING_SHIPMENT_RETURN","PENDING_SHIPMENT",targetId,previous==null?null:snapshot(previous),snapshot(target),"转回待发货；原因："+cleaned);
        saveCommand(actor,"TODAY_TRANSFER_PENDING",key,hash,"PENDING_SHIPMENT",targetId);return target;
    }

    @Transactional
    PendingShipment createPendingShipment(ShipmentInput raw,String key,AuthenticatedActor actor){
        ShipmentInput input=shipment(raw,true);String hash=hash(input);var prior=command(actor,"PENDING_SHIPMENT_CREATE",key,hash);
        if(prior!=null)return pendingShipment(prior.resourceId());
        var product=sku(input);String id=UUID.randomUUID().toString();
        repository.insertPendingShipment(id,input,product.productCode(),product.name(),actor.userId(),customerProducts.shippingUnit(input.customerProductId()));
        repository.shipmentContext("dashboard_pending_shipment",id,input);
        attach(input.imageId(),ImagePurpose.SHIPMENT,"PENDING_SHIPMENT",id,actor);
        var created=pendingShipment(id);record(actor,"DASHBOARD_PENDING_SHIPMENT_CREATE","PENDING_SHIPMENT",id,null,snapshot(created),"新增待发货安排");
        saveCommand(actor,"PENDING_SHIPMENT_CREATE",key,hash,"PENDING_SHIPMENT",id);return created;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    PendingShipment updatePendingShipment(String id,ShipmentInput raw,long version,AuthenticatedActor actor){
        PendingShipment before=pendingShipment(id);if(before.status()!=PendingShipmentStatus.PENDING)throw state();
        raw=retainContext(raw,before.shipmentType(),before.fba(),before.remark(),before.remarkFormat());
        ShipmentInput input=shipment(retainBinding(raw,before.customerProduct()),true);var product=sku(input);
        String unit=editedUnit(input,before.customerProduct(),before.quantityUnit());
        orderShipments.change("PENDING",id,input.quantity(),input.customerProductId(),"UPDATE",actor);
        if(input.customerProduct()==before.customerProduct()) product=new ProductLookup.ProductReference(before.productId(),before.productCode(),before.productName(),true);
        if(repository.updatePendingShipment(id,input,product.productCode(),product.name(),version,actor.userId(),unit)!=1)throw conflict();
        repository.shipmentContext("dashboard_pending_shipment",id,input);
        orderShipments.updatePlan("PENDING",id,input);
        attach(input.imageId(),ImagePurpose.SHIPMENT,"PENDING_SHIPMENT",id,actor);
        releaseReplaced(before.imageId(),input.imageId(),"PENDING_SHIPMENT",id);
        var updated=pendingShipment(id);record(actor,"DASHBOARD_PENDING_SHIPMENT_UPDATE","PENDING_SHIPMENT",id,snapshot(before),snapshot(updated),"更新待发货安排");return updated;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    PendingShipment archivePendingShipment(String id,long version,String reason,String key,AuthenticatedActor actor){
        String cleaned=required(reason,"归档原因",500);String hash=hash(new StateCommand(id,version,cleaned));
        var prior=command(actor,"PENDING_SHIPMENT_ARCHIVE",key,hash);if(prior!=null)return pendingShipment(prior.resourceId());
        var before=pendingShipment(id);
        orderShipments.change("PENDING",id,before.quantity(),before.customerProduct()==null?null:before.customerProduct().id(),"DELETE",actor);
        if(repository.archivePendingShipment(id,version,cleaned,actor.userId(),clock.instant())!=1)throw conflict();
        var updated=pendingShipment(id);record(actor,"DASHBOARD_PENDING_SHIPMENT_ARCHIVE","PENDING_SHIPMENT",id,snapshot(before),snapshot(updated),cleaned);
        saveCommand(actor,"PENDING_SHIPMENT_ARCHIVE",key,hash,"PENDING_SHIPMENT",id);return updated;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    TodayShipment transfer(String id,java.math.BigDecimal quantity,int boxes,String remark,Instant latest,String imageId,long version,
                           String key,AuthenticatedActor actor){
        ShipmentInput raw=new ShipmentInput(businessDate(),"source",imageId,quantity,boxes,remark,latest,null,null,null);
        String hash=hash(new TransferCommand(id,quantity,boxes,remark==null?"":remark,latest.toString(),
                imageId==null?"":imageId,version));
        var prior=command(actor,"PENDING_SHIPMENT_TRANSFER",key,hash);if(prior!=null)return today(prior.resourceId());
        var source=repository.pendingShipmentForUpdate(id).orElseThrow(()->missing("PENDING_SHIPMENT_NOT_FOUND","待发货记录不存在"));
        // A concurrent retry can have committed while this request waited for the row lock.
        prior=command(actor,"PENDING_SHIPMENT_TRANSFER",key,hash);
        if(prior!=null)return today(prior.resourceId());
        if(source.status()!=PendingShipmentStatus.PENDING)throw state();
        if(source.version()!=version)throw conflict();
        checkStoredAmounts(source.quantity(),source.boxCount(),source.fba());
        if(!ShipmentQuantity.valid(quantity))throw invalid("发货数量须为不超过 9 位的正整数");
        boolean partial=source.shipmentType()==ShipmentType.FBA && boxes<source.boxCount();
        if(source.shipmentType()==ShipmentType.FBA) validateBoxes(source,boxes,quantity);
        if(!partial)orderShipments.change("PENDING",id,quantity,source.customerProduct()==null?null:source.customerProduct().id(),"UPDATE",actor);
        ShipmentInput input=shipment(new ShipmentInput(raw.date(),source.productId(),raw.imageId()==null?source.imageId():raw.imageId(),
                raw.quantity(),raw.boxCount(),raw.remark(),raw.latestShipAt(),source.variantId(),source.customerProduct()==null?null:source.customerProduct().id(),source.customerProduct(),source.shipmentType(),source.fba()==null?null:source.fba().input(),retainedFormat(raw.remark(),null,source.remark(),source.remarkFormat())));
        sku(input);
        if(partial) return splitToToday(source,input,key,hash,actor);
        orderShipments.updatePlan("PENDING",id,input);
        var previousToday=repository.todayByPending(id).orElse(null);
        String todayId=previousToday==null?UUID.randomUUID().toString():previousToday.id();
        if(previousToday==null)repository.insertToday(todayId,input,source.productCode(),source.productName(),id,actor.userId(),source.quantityUnit());
        else{
            if(repository.reopenToday(todayId,previousToday.version())!=1)throw conflict();
            if(repository.updateToday(todayId,input,source.productCode(),source.productName(),previousToday.version(),actor.userId(),source.quantityUnit())!=1)throw conflict();
        }
        repository.shipmentContext("dashboard_today_shipment",todayId,input);
        if(repository.markTransferred(id,version,actor.userId(),clock.instant())!=1)throw conflict();
        orderShipments.transfer("PENDING",id,todayId,actor);
        attachTransferred(input.imageId(),todayId,id,actor);
        var today=today(todayId);record(actor,"DASHBOARD_PENDING_SHIPMENT_TRANSFER","PENDING_SHIPMENT",id,snapshot(source),snapshot(today),"转入当日发货安排");
        record(actor,"DASHBOARD_TODAY_RECEIVE","TODAY_SHIPMENT",todayId,previousToday==null?null:snapshot(previousToday),snapshot(today),"由待发货转入");
        saveCommand(actor,"PENDING_SHIPMENT_TRANSFER",key,hash,"TODAY_SHIPMENT",todayId);return today;
    }

    private void validateBoxes(PendingShipment source,int boxes,BigDecimal quantity) {
        if(boxes<=0 || boxes>source.boxCount())throw invalid("发货箱数不能超过剩余待发箱数，且必须大于零");
        if(boxes==source.boxCount()){
            // The last box may be short. Always move the exact remaining balance.
            if(source.quantity().compareTo(quantity)!=0)throw invalid("整单转入的发货数量必须等于剩余待发数量");
            return;
        }
        if(source.orderAllocation()!=null || source.fba()==null)throw invalid("此记录不支持分箱转入");
        BigDecimal perBox=source.fba().unitsPerBox();
        if(perBox==null){
            try{perBox=source.quantity().divide(BigDecimal.valueOf(source.boxCount()),0,RoundingMode.UNNECESSARY);}
            catch(ArithmeticException ex){throw invalid("请先填写每箱装量再分箱发货");}
        }
        if(perBox.signum()<=0 || perBox.multiply(BigDecimal.valueOf(source.boxCount()-1)).compareTo(source.quantity())>=0
            || perBox.multiply(BigDecimal.valueOf(source.boxCount())).compareTo(source.quantity())<0)
            throw invalid("每箱装量与待发数量、箱数不匹配，请核对后再分箱");
        if(perBox.multiply(BigDecimal.valueOf(boxes)).compareTo(quantity)!=0)
            throw invalid("本次发货数量须等于发货箱数乘以每箱装量");
    }

    private TodayShipment splitToToday(PendingShipment source,ShipmentInput input,String key,String hash,AuthenticatedActor actor) {
        String child=UUID.randomUUID().toString(),todayId=UUID.randomUUID().toString();
        Instant now=clock.instant();
        if(repository.reducePending(source.id(),source.version(),input.quantity(),input.boxCount(),actor.userId(),now)!=1)throw conflict();

        // Keep the one-to-one pending/today link. Returning this split reopens only
        // its own snapshot, never overwriting a subsequently edited or shipped balance.
        String imageId=copySplitImage(source,actor);
        var split=new ShipmentInput(source.plannedShipDate(),source.productId(),imageId,input.quantity(),input.boxCount(),
                source.remark(),source.latestShipAt(),source.variantId(),source.customerProduct().id(),source.customerProduct(),
                source.shipmentType(),source.fba().input(),source.remarkFormat());
        repository.insertPendingShipment(child,split,source.productCode(),source.productName(),actor.userId(),source.quantityUnit());
        repository.shipmentContext("dashboard_pending_shipment",child,split);
        if(repository.markTransferred(child,0,actor.userId(),now)!=1)throw conflict();
        var moved=new ShipmentInput(input.date(),input.productId(),imageId,input.quantity(),input.boxCount(),split.remark(),
                input.latestShipAt(),input.variantId(),input.customerProductId(),input.customerProduct(),input.shipmentType(),input.fba(),split.remarkFormat());
        repository.insertToday(todayId,moved,source.productCode(),source.productName(),child,actor.userId(),source.quantityUnit());
        repository.shipmentContext("dashboard_today_shipment",todayId,moved);
        attach(imageId,ImagePurpose.SHIPMENT,"TODAY_SHIPMENT",todayId,actor);

        var result=today(todayId);
        String description="本次转入 "+input.boxCount()+" 箱，剩余 "+(source.boxCount()-input.boxCount())+" 箱";
        record(actor,"DASHBOARD_PENDING_SHIPMENT_SPLIT","PENDING_SHIPMENT",source.id(),snapshot(source),
                snapshot(pendingShipment(source.id())),description+"；目标记录："+todayId);
        record(actor,"DASHBOARD_PENDING_SHIPMENT_TRANSFER","PENDING_SHIPMENT",child,null,
                snapshot(result),"分箱转入今日发货；来源记录："+source.id());
        record(actor,"DASHBOARD_TODAY_RECEIVE","TODAY_SHIPMENT",todayId,null,snapshot(result),
                "由待发货分箱转入；来源记录："+source.id());
        saveCommand(actor,"PENDING_SHIPMENT_TRANSFER",key,hash,"TODAY_SHIPMENT",todayId);
        return result;
    }

    private String copySplitImage(PendingShipment source,AuthenticatedActor actor){
        if(source.imageId()==null)return null;
        var original=repository.image(source.imageId()).orElseThrow(()->missing("DASHBOARD_IMAGE_NOT_FOUND","图片不存在"));
        if(original.status()!=ImageStatus.ACTIVE || original.purpose()!=ImagePurpose.SHIPMENT
                || !"PENDING_SHIPMENT".equals(original.attachedResourceType()) || !source.id().equals(original.attachedResourceId()))
            throw conflict();
        String id=UUID.randomUUID().toString(),full=id+"-original.png",thumb=id+"-thumbnail.png";
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
            @Override public void afterCompletion(int status){
                if(status==STATUS_ROLLED_BACK){bestEffortDelete(full);bestEffortDelete(thumb);}
            }
        });
        try{
            images.copy(original.originalStorageKey(),full);
            images.copy(original.thumbnailStorageKey(),thumb);
        }catch(IOException e){throw new DashboardException(503,"SHIPMENT_IMAGE_COPY_FAILED","分箱图片复制失败，请重试");}
        repository.insertImage(new ImageAsset(id,ImagePurpose.SHIPMENT,ImageStatus.PENDING,full,thumb,original.sourceFileName(),
                original.sourceMediaType(),original.storedMediaType(),original.byteSize(),original.sha256(),original.width(),original.height(),
                actor.userId(),null,null,clock.instant(),null));
        return id;
    }

    @Transactional
    PendingProduct createPendingProduct(PendingProductInput raw,String key,AuthenticatedActor actor){
        var input=pendingProductInput(raw);String hash=hash(input);var prior=command(actor,"PENDING_PRODUCT_CREATE",key,hash);
        if(prior!=null)return pendingProduct(prior.resourceId());String id=UUID.randomUUID().toString();
        repository.insertPendingProduct(id,input,actor.userId());attach(input.imageId(),ImagePurpose.PENDING_PRODUCT,"PENDING_PRODUCT",id,actor);
        var created=pendingProduct(id);record(actor,"DASHBOARD_PENDING_PRODUCT_CREATE","PENDING_PRODUCT",id,null,snapshot(created),"新增待开发新品");
        saveCommand(actor,"PENDING_PRODUCT_CREATE",key,hash,"PENDING_PRODUCT",id);return created;
    }

    @Transactional
    PendingProduct updatePendingProduct(String id,PendingProductInput raw,long version,AuthenticatedActor actor){
        var before=pendingProduct(id);if(before.status()!=PendingProductStatus.PENDING)throw state();var input=pendingProductInput(raw);
        if(repository.updatePendingProduct(id,input,version,actor.userId())!=1)throw conflict();
        attach(input.imageId(),ImagePurpose.PENDING_PRODUCT,"PENDING_PRODUCT",id,actor);
        releaseReplaced(before.imageId(),input.imageId(),"PENDING_PRODUCT",id);var updated=pendingProduct(id);
        record(actor,"DASHBOARD_PENDING_PRODUCT_UPDATE","PENDING_PRODUCT",id,snapshot(before),snapshot(updated),"更新待开发新品");return updated;
    }

    @Transactional
    PendingProduct completePendingProduct(String id,long version,String key,AuthenticatedActor actor){
        String hash=hash(new VersionCommand(id,version));var prior=command(actor,"PENDING_PRODUCT_COMPLETE",key,hash);
        if(prior!=null)return pendingProduct(prior.resourceId());var before=pendingProduct(id);
        if(repository.completePendingProduct(id,version,actor.userId(),clock.instant())!=1)throw conflict();var updated=pendingProduct(id);
        record(actor,"DASHBOARD_PENDING_PRODUCT_COMPLETE","PENDING_PRODUCT",id,snapshot(before),snapshot(updated),"标记新品开发完成");
        saveCommand(actor,"PENDING_PRODUCT_COMPLETE",key,hash,"PENDING_PRODUCT",id);return updated;
    }

    @Transactional
    PendingProduct archivePendingProduct(String id,long version,String reason,String key,AuthenticatedActor actor){
        String cleaned=required(reason,"归档原因",500);String hash=hash(new StateCommand(id,version,cleaned));
        var prior=command(actor,"PENDING_PRODUCT_ARCHIVE",key,hash);if(prior!=null)return pendingProduct(prior.resourceId());var before=pendingProduct(id);
        if(repository.archivePendingProduct(id,version,cleaned,actor.userId(),clock.instant())!=1)throw conflict();var updated=pendingProduct(id);
        record(actor,"DASHBOARD_PENDING_PRODUCT_ARCHIVE","PENDING_PRODUCT",id,snapshot(before),snapshot(updated),cleaned);
        saveCommand(actor,"PENDING_PRODUCT_ARCHIVE",key,hash,"PENDING_PRODUCT",id);return updated;
    }

    @Transactional
    ImageReceipt uploadImage(ImagePurpose purpose,String fileName,byte[] bytes,AuthenticatedActor actor) throws IOException {
        String safeName=required(fileName,"文件名",255);DashboardImageStore.StoredImage stored=images.store(bytes);String id=UUID.randomUUID().toString();
        var asset=new ImageAsset(id,purpose,ImageStatus.PENDING,stored.originalKey(),stored.thumbnailKey(),safeName,
                stored.sourceMediaType(),stored.storedMediaType(),stored.sourceSize(),stored.sha256(),stored.width(),stored.height(),
                actor.userId(),null,null,clock.instant(),null);
        try { repository.insertImage(asset); }
        catch(RuntimeException exception){bestEffortDelete(stored.originalKey());bestEffortDelete(stored.thumbnailKey());throw exception;}
        record(actor,"DASHBOARD_IMAGE_UPLOAD","DASHBOARD_IMAGE",id,null,Map.of("id",id,"purpose",purpose,
                "mediaType",stored.sourceMediaType(),"byteSize",stored.sourceSize(),"sha256",stored.sha256()),"上传产品图案");
        return new ImageReceipt(id,purpose,safeName,stored.storedMediaType(),stored.sourceSize(),stored.width(),stored.height(),stored.sha256());
    }

    @Transactional(readOnly=true)
    ImageContent image(String id,boolean thumbnail,AuthenticatedActor actor,boolean shipmentManager,
                       boolean productManager) throws IOException {
        var image=repository.image(id).orElseThrow(()->missing("DASHBOARD_IMAGE_NOT_FOUND","图片不存在"));
        if(image.status()==ImageStatus.PENDING&&!image.uploadedBy().equals(actor.userId()))throw missing("DASHBOARD_IMAGE_NOT_FOUND","图片不存在");
        if(image.status()==ImageStatus.ACTIVE&&!repository.imageVisible(image,businessDate(),shipmentManager,productManager))
            throw missing("DASHBOARD_IMAGE_NOT_FOUND","图片不存在");
        return new ImageContent(images.read(thumbnail?image.thumbnailStorageKey():image.originalStorageKey()),image.storedMediaType());
    }

    @Transactional(readOnly=true)
    java.util.List<AuditHistoryLookup.HistoryEvent> history(String type,String id){
        switch(type){case "TODAY_SHIPMENT"->today(id);case "PENDING_SHIPMENT"->pendingShipment(id);
            case "PENDING_PRODUCT"->pendingProduct(id);default->throw invalid("历史资源类型不正确");}
        return auditHistory.find(type,id);
    }

    @Scheduled(cron="${app.dashboard.image-cleanup-cron:0 15 4 * * *}")
    @Transactional
    public void cleanupOrphans(){Instant cutoff=clock.instant().minus(java.time.Duration.ofHours(orphanHours));
        for(var image:repository.orphanImages(cutoff)){try{images.delete(image.originalStorageKey());images.delete(image.thumbnailStorageKey());repository.deletePendingImage(image.id());}
            catch(IOException exception){/* retain metadata so a later run can retry safely */}}}

    record ImageContent(byte[] bytes,String mediaType){}

    // One digit per UTF-16 code unit, matching browser selection offsets. Only bold (1)
    // and red (2) are allowed. Empty explicitly clears formatting, null is a legacy request.
    private String retainedFormat(String remark,String format,String original,String previous) {
        return format == null && java.util.Objects.equals(remark,original) ? previous : format;
    }
    private String remarkFormat(String remark,String format) {
        if (format == null || format.isEmpty()) return null;
        if (remark == null || format.length() != remark.length() || !format.matches("[0-3]{1,500}"))
            throw invalid("备注格式与内容不匹配，请重新设置");
        for (int i=1;i<remark.length();i++) {
            if (Character.isSurrogatePair(remark.charAt(i-1),remark.charAt(i)) && format.charAt(i-1)!=format.charAt(i))
                throw invalid("备注格式不能拆分字符");
        }
        String trimmed=blank(remark);
        if (trimmed==null) return null;
        int start=remark.indexOf(trimmed);
        String result=format.substring(start,start+trimmed.length());
        return result.matches("0+") ? null : result;
    }
    private ShipmentInput retainContext(ShipmentInput raw,ShipmentType type,FbaShipment original,String remark,String format){
        if(raw.shipmentType()!=null&&raw.shipmentType()!=type)throw invalid("已有记录不能更改国内/国外类型");
        if(type==ShipmentType.DOMESTIC&&raw.fba()!=null)throw invalid("国内发货不能指定国外关联");
        var line=raw.fba()==null?(original==null?null:original.input()):raw.fba();
        if(original!=null&&!original.batch().id().equals(line.batchId()))throw invalid("已有记录不能更换国外发货关联");
        if(original!=null&&line.details()==null&&original.details()!=null)line=new FbaLine(line.batchId(),line.labelCode(),line.unitsPerBox(),original.details());
        return new ShipmentInput(raw.date(),raw.productId(),raw.imageId(),raw.quantity(),raw.boxCount(),raw.remark(),raw.latestShipAt(),raw.variantId(),raw.customerProductId(),raw.customerProduct(),type,line,
            retainedFormat(raw.remark(),raw.remarkFormat(),remark,format));
    }
    static void checkStoredAmounts(BigDecimal quantity,int boxes,FbaShipment fba) {
        if(boxes<=0 || !ShipmentQuantity.valid(quantity) ||
                (fba!=null && fba.unitsPerBox()!=null && !ShipmentQuantity.valid(fba.unitsPerBox())))
            throw new DashboardException(400,"DASHBOARD_FIELD_INVALID","原记录数量、箱数或每箱装量无效，请先在完整编辑中更正");
    }

    private String editedUnit(ShipmentInput input,com.jiugeng.erp.customer.CustomerProductLookup.ShippingProduct original,String unit) {
        return original!=null && original.id().equals(input.customerProductId())
            ? unit : customerProducts.shippingUnit(input.customerProductId());
    }
    private ShipmentInput retainBinding(ShipmentInput raw,com.jiugeng.erp.customer.CustomerProductLookup.ShippingProduct original) {
        if(original==null || !original.id().equals(raw.customerProductId())) return raw;
        return new ShipmentInput(raw.date(),raw.productId(),raw.imageId(),raw.quantity(),raw.boxCount(),raw.remark(),
            raw.latestShipAt(),raw.variantId(),raw.customerProductId(),original,raw.shipmentType(),raw.fba(),raw.remarkFormat());
    }
    private ShipmentInput shipment(ShipmentInput input){return shipment(input,false);}
    private ShipmentInput shipment(ShipmentInput input,boolean pending){if(input==null||input.date()==null||input.latestShipAt()==null)throw invalid("发货日期和最晚发货时间必填");
        String productId=required(input.productId(),"产品",36);
        if(!ShipmentQuantity.valid(input.quantity()))throw invalid("发货数量须为不超过 9 位的正整数");
        if(input.boxCount()<=0)throw invalid("箱数须为正整数");
        LocalDate latestDate=input.latestShipAt().atZone(BUSINESS_ZONE).toLocalDate();
        if(pending ? latestDate.isBefore(input.date()) : !latestDate.equals(input.date()))throw invalid(pending ? "最晚发货日期不能早于计划发货日期" : "最晚发货时间必须落在发货日期当天");
        String customerProductId=required(input.customerProductId(),"客户商品（历史记录请先编辑补选）",36);
        var binding=(input.customerProduct()==null?customerProducts.active(customerProductId):customerProducts.forExisting(customerProductId))
            .orElseThrow(()->invalid("客户、客户商品或 SKU 已停用或不存在，请重新选择"));
        if(!binding.productId().equals(productId)||!binding.variantId().equals(input.variantId()))throw invalid("客户商品与所选 SKU 不匹配");
        // Transfers retain the original customer code/requirements snapshot rather than silently refreshing it.
        var snapshot=input.customerProduct()==null?binding:input.customerProduct();
        var type=input.shipmentType()==null?ShipmentType.DOMESTIC:input.shipmentType();
        FbaLine line=null;
        if(type==ShipmentType.FBA){
            if(input.fba()==null)throw invalid("国外发货关联缺失，请重新添加商品");
            var batch=repository.batch(required(input.fba().batchId(),"国外发货关联",36));
            if(!batch.details().customerId().equals(binding.customerId()))throw invalid("商品与备货主体不一致");
            var perBox=input.fba().unitsPerBox();
            if(perBox!=null&&!ShipmentQuantity.valid(perBox))throw invalid("每箱装量须为不超过 9 位的正整数");
            BatchDetails details=null;
            if(input.fba().details()!=null){
                var raw=input.fba().details();
                if(!batch.details().customerId().equals(raw.customerId()))throw invalid("商品与备货主体不一致");
                details=new BatchDetails(batch.details().name(),raw.customerId(),text(raw.merchant(),128),batch.details().market(),text(raw.warehouse(),128),text(raw.destination(),500),text(raw.transport(),64),text(raw.reference(),200));
            }
            line=new FbaLine(batch.id(),text(input.fba().labelCode(),128),perBox,details);
        }else if(input.fba()!=null)throw invalid("国内发货不能指定国外关联");
        return new ShipmentInput(input.date(),productId,blank(input.imageId()),input.quantity(),input.boxCount(),text(input.remark(),500),input.latestShipAt(),required(input.variantId(),"SKU（旧记录请先编辑补选）",36),binding.id(),snapshot,type,line,remarkFormat(input.remark(),input.remarkFormat()));}
    private PendingProductInput pendingProductInput(PendingProductInput input){if(input==null||input.expectedCompletionDate()==null||input.expectedQuantity()<=0)throw invalid("预计数量必须大于 0且预计完成日期必填");
        return new PendingProductInput(required(input.productName(),"产品名称",128),blank(input.imageId()),input.expectedQuantity(),text(input.remark(),500),input.expectedCompletionDate());}
    private ProductLookup.ProductReference sku(ShipmentInput input) {
        var sku=(input.customerProduct()==null?products.findSku(input.productId(),input.variantId()):products.findExistingSku(input.productId(),input.variantId())).orElseThrow(()->invalid("所选 SKU 不属于该产品或已不存在，请重新选择"));
        if(!sku.active())throw invalid("只能选择启用产品下的启用 SKU");
        return new ProductLookup.ProductReference(input.productId(),input.customerProduct()!=null&&input.customerProduct().skuCode()!=null?input.customerProduct().skuCode():sku.skuCode(),sku.name(),true);
    }
    private ProductLookup.ProductReference product(String id){var product=products.findById(id).orElseThrow(()->missing("PRODUCT_NOT_FOUND","产品不存在"));
        if(!product.active())throw new DashboardException(409,"PRODUCT_DISABLED","不允许引用停用产品");if(product.name().length()>128)throw invalid("产品名称超过工作台快照上限 128 字符");return product;}
    private void attach(String imageId,ImagePurpose purpose,String type,String resourceId,AuthenticatedActor actor){if(imageId==null)return;var image=repository.image(imageId).orElseThrow(()->missing("DASHBOARD_IMAGE_NOT_FOUND","图片不存在"));
        if(image.purpose()!=purpose)throw invalid("图片用途与业务记录不匹配");if(image.status()==ImageStatus.ACTIVE){if(!type.equals(image.attachedResourceType())||!resourceId.equals(image.attachedResourceId()))throw new DashboardException(409,"DASHBOARD_IMAGE_ALREADY_ATTACHED","图片已被其他记录使用");return;}
        if(repository.attachImage(imageId,purpose,actor.userId(),type,resourceId,clock.instant())!=1)throw new DashboardException(409,"DASHBOARD_IMAGE_ATTACH_CONFLICT","图片确认引用冲突");}
    private void attachTransferred(String imageId,String targetId,String sourceId,AuthenticatedActor actor){if(imageId==null)return;
        var image=repository.image(imageId).orElseThrow(()->missing("DASHBOARD_IMAGE_NOT_FOUND","图片不存在"));
        if(image.status()==ImageStatus.ACTIVE&&"PENDING_SHIPMENT".equals(image.attachedResourceType())
                &&sourceId.equals(image.attachedResourceId())){if(repository.transferImage(imageId,sourceId,targetId,clock.instant())!=1)throw conflict();return;}
        attach(imageId,ImagePurpose.SHIPMENT,"TODAY_SHIPMENT",targetId,actor);}
    private void releaseReplaced(String oldId,String newId,String type,String resourceId){
        if(oldId!=null&&!oldId.equals(newId))repository.releaseImage(oldId,type,resourceId,clock.instant());}
    private void bestEffortDelete(String key){try{images.delete(key);}catch(IOException ignored){}}
    private TodayShipment today(String id){return repository.today(id).orElseThrow(()->missing("TODAY_SHIPMENT_NOT_FOUND","当日发货安排不存在"));}
    private PendingShipment pendingShipment(String id){return repository.pendingShipment(id).orElseThrow(()->missing("PENDING_SHIPMENT_NOT_FOUND","待发货记录不存在"));}
    private PendingProduct pendingProduct(String id){return repository.pendingProduct(id).orElseThrow(()->missing("PENDING_PRODUCT_NOT_FOUND","待开发新品不存在"));}
    private Command command(AuthenticatedActor actor,String operation,String key,String payload){String cleanKey=key(key);var command=repository.command(actor.userId(),operation,cleanKey).orElse(null);if(command!=null&&!command.payloadHash().equals(payload))throw new DashboardException(409,"IDEMPOTENCY_KEY_CONFLICT","幂等键已用于不同请求");return command;}
    private void saveCommand(AuthenticatedActor actor,String operation,String key,String payload,String type,String id){repository.insertCommand(new Command(actor.userId(),operation,key(key),payload,type,id));}
    private String key(String key){if(key==null||!key.matches("[A-Za-z0-9._:-]{1,128}"))throw invalid("Idempotency-Key 格式不正确");return key;}
    private String hash(Object value){try{return sha(objectMapper.writeValueAsString(value));}catch(JsonProcessingException e){throw new IllegalStateException(e);}}
    private String sha(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
    private void record(AuthenticatedActor actor,String action,String type,String id,Map<String,?> before,Map<String,?> after,String detail){audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),action,type,id,true,before,after,detail));}
    private Map<String,Object> snapshot(Object value){@SuppressWarnings("unchecked") Map<String,Object> result=objectMapper.convertValue(value,LinkedHashMap.class);return result;}
    private void range(LocalDate from,LocalDate to){if(from!=null&&to!=null&&from.isAfter(to))throw invalid("开始日期不能晚于结束日期");}
    private LocalDate businessDate(){return LocalDate.now(clock.withZone(BUSINESS_ZONE));}
    private String required(String value,String label,int max){String result=blank(value);if(result==null||result.length()>max)throw invalid(label+"不能为空且长度不能超过 "+max);return result;}
    private String text(String value,int max){String result=blank(value);if(result!=null&&result.length()>max)throw invalid("字段长度不能超过 "+max);return result;}
    private String blank(String value){if(value==null)return null;String result=value.trim();return result.isEmpty()?null:result;}
    private DashboardException invalid(String message){return new DashboardException(400,"DASHBOARD_FIELD_INVALID",message);}
    private DashboardException missing(String code,String message){return new DashboardException(404,code,message);}
    private DashboardException conflict(){return new DashboardException(409,"DASHBOARD_VERSION_CONFLICT","记录已被更新或状态不允许当前操作");}
    private DashboardException state(){return new DashboardException(409,"DASHBOARD_STATE_INVALID","当前状态不允许此操作");}
    private record StateCommand(String id,long version,String reason){}
    private record VersionCommand(String id,long version){}
    private record TransferCommand(String source,java.math.BigDecimal quantity,int boxes,String remark,String latest,String image,long version){}
}
