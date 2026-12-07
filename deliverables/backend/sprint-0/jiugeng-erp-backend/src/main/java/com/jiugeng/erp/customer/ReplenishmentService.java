package com.jiugeng.erp.customer;

import static com.jiugeng.erp.customer.ReplenishmentTypes.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiugeng.erp.iam.*;
import com.jiugeng.erp.product.ProductLookup;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReplenishmentService {
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final ProductLookup catalog;
    private final AuditTrail audit;
    ReplenishmentService(JdbcClient jdbc,ObjectMapper mapper,ProductLookup catalog,AuditTrail audit) {
        this.jdbc=jdbc;this.mapper=mapper;this.catalog=catalog;this.audit=audit;
    }
    static CustomerException invalid(String text){return new CustomerException(400,"PLAN_INVALID",text);}
    static CustomerException conflict(String text){return new CustomerException(409,"PLAN_CONFLICT",text);}
    static String text(String value){return value==null?"":value.trim();}
    String json(Object value){try{return mapper.writeValueAsString(value);}catch(Exception e){throw new IllegalStateException(e);}}
    Details read(String value){try{var d=mapper.readValue(value,Details.class);return new Details(d.name(),d.customerId(),d.market(),d.planDate(),d.months(),d.remark(),d.items().stream().map(i->new Item(i.product(),i.monthlySales(),i.fbaStock(),i.awdStock(),i.quantity(),i.remark(),quantity(i.monthlySales(),d.months(),i.fbaStock(),i.awdStock()),i.cartons())).toList());}catch(Exception e){throw new IllegalStateException(e);}}
    View map(ResultSet r,int n)throws SQLException{return new View(r.getString("id"),r.getString("plan_number"),r.getString("customer_name"),read(r.getString("payload")),r.getLong("version"),r.getTimestamp("updated_at").toInstant());}
    @Transactional(readOnly=true)
    View get(String id){return jdbc.sql("SELECT * FROM fba_replenishment_plan WHERE id=:id AND deleted=FALSE").param("id",id).query(this::map).optional().orElseThrow(()->new CustomerException(404,"PLAN_NOT_FOUND","备货计划不存在或已删除"));}
    @Transactional(readOnly=true)
    CustomerTypes.Page<Summary> list(String q,String customerId,LocalDate from,LocalDate to,int page,int size){
        if(from!=null&&to!=null&&from.isAfter(to))throw invalid("开始日期不能晚于结束日期");
        String filter=" FROM fba_replenishment_plan WHERE deleted=FALSE AND (:customer='' OR customer_id=:customer) AND (:from IS NULL OR plan_date>=:from) AND (:to IS NULL OR plan_date<=:to) AND (search_text LIKE :q ESCAPE '!' OR plan_number LIKE :q ESCAPE '!')";
        var p=new HashMap<String,Object>();p.put("customer",text(customerId));p.put("from",from);p.put("to",to);p.put("q","%"+text(q).replace("!","!!").replace("%","!%").replace("_","!_")+"%");
        long total=jdbc.sql("SELECT COUNT(*)"+filter).params(p).query(Long.class).single();p.put("limit",size);p.put("offset",page*size);
        return new CustomerTypes.Page<>(jdbc.sql("SELECT *"+filter+" ORDER BY updated_at DESC,id LIMIT :limit OFFSET :offset").params(p).query(this::map).list().stream().map(this::summary).toList(),total,page,size);
    }
    private Summary summary(View view){var d=view.details();var totals=new LinkedHashMap<String,Long>();for(var i:d.items())totals.merge(i.product().unit(),i.quantity(),Long::sum);return new Summary(view.id(),view.number(),view.customerName(),d.name(),d.market(),d.planDate(),d.months(),d.remark(),d.items().isEmpty()?null:d.items().getFirst().product(),d.items().size(),d.items().stream().filter(i->i.quantity()>0).count(),totals,view.version(),view.updatedAt());}
    // Read customer identities in one query, then resolve catalog presentations through its public batch boundary.
    private List<Product> products(List<Map<String,Object>> rows){
        if(rows.isEmpty())return List.of();
        var presentations=catalog.samplePresentations(rows.stream().map(r->(String)r.get("variant_id")).distinct().toList()).stream().collect(Collectors.toMap(ProductLookup.SamplePresentation::variantId,p->p));
        return rows.stream().map(r->{var p=presentations.get(r.get("variant_id"));return new Product((String)r.get("id"),(String)r.get("customer_id"),(String)r.get("product_id"),(String)r.get("variant_id"),p==null?"未找到父体":text(p.productName()),text((String)r.get("product_name")),text((String)r.get("sku_code")),text((String)r.get("price_unit")),p==null?null:p.imageId(),p==null?null:p.imageUrl(),p!=null&&p.status().equals("ACTIVE")&&"ACTIVE".equals(r.get("status"))&&r.get("deleted_at")==null,text((String)r.get("customer_product_code")));}).toList();
    }
    @Transactional(readOnly=true)
    CustomerTypes.Page<Product> choices(String customerId,String q,int page,int size){
        String filter=" FROM customer_product WHERE customer_id=:customer AND deleted_at IS NULL AND status='ACTIVE' AND (product_name LIKE :q ESCAPE '!' OR sku_code LIKE :q ESCAPE '!' OR customer_product_code LIKE :q ESCAPE '!')";
        var p=new HashMap<String,Object>();p.put("customer",customerId);p.put("q","%"+text(q).replace("!","!!").replace("%","!%").replace("_","!_")+"%");
        long total=jdbc.sql("SELECT COUNT(*)"+filter).params(p).query(Long.class).single();p.put("limit",size);p.put("offset",page*size);
        return new CustomerTypes.Page<>(products(jdbc.sql("SELECT *"+filter+" ORDER BY product_id,sku_code,id LIMIT :limit OFFSET :offset").params(p).query().listOfRows()),total,page,size);
    }
    @Transactional(readOnly=true)
    List<Related> related(String customerId,List<String> ids,String exclude){
        if(ids.isEmpty())return List.of();if(ids.size()>200)throw invalid("最多选择200项商品");
        return jdbc.sql("SELECT p.id,p.name,p.plan_date,COUNT(*) matches FROM fba_replenishment_plan p JOIN fba_replenishment_item i ON i.plan_id=p.id WHERE p.deleted=FALSE AND p.customer_id=:customer AND p.id<>:exclude AND i.customer_product_id IN (:ids) GROUP BY p.id,p.name,p.plan_date,p.updated_at ORDER BY p.updated_at DESC LIMIT 5")
            .param("customer",customerId).param("exclude",text(exclude)).param("ids",ids).query((r,n)->new Related(r.getString(1),r.getString(2),r.getDate(3).toLocalDate(),r.getInt(4))).list();
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    View save(String id,Input input,AuthenticatedActor actor,String key){
        // Serializes commands for the same customer, including retries of an in-flight create.
        String customerName=jdbc.sql("SELECT name FROM customer WHERE id=:id AND status='ACTIVE' FOR UPDATE").param("id",input.customerId()).query(String.class).optional().orElseThrow(()->invalid("请选择启用客户"));
        var canonical=new Input(text(input.name()),input.customerId(),text(input.market()),input.planDate(),input.months(),text(input.remark()),input.items().stream().map(i->new ItemInput(i.customerProductId(),i.monthlySales(),i.fbaStock(),i.awdStock(),text(i.remark()),i.quantity(),i.cartons())).toList(),null);
        String hash;try{hash=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(json(canonical).getBytes(java.nio.charset.StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}
        if(id==null){
            if(key==null||!key.matches("[A-Za-z0-9._:-]{1,128}"))throw invalid("请求标识无效，请重新打开表单");
            var prior=jdbc.sql("SELECT id,request_hash FROM fba_replenishment_plan WHERE created_by=:actor AND request_key=:key").param("actor",actor.userId()).param("key",key).query((r,n)->Map.entry(r.getString(1),r.getString(2))).optional();
            if(prior.isPresent()){if(!prior.get().getValue().equals(hash))throw conflict("上次保存内容已接收，请查看计划列表后再编辑");return get(prior.get().getKey());}
        }
        View before=null;
        if(id!=null){jdbc.sql("SELECT id FROM fba_replenishment_plan WHERE id=:id AND deleted=FALSE FOR UPDATE").param("id",id).query(String.class).optional().orElseThrow(()->new CustomerException(404,"PLAN_NOT_FOUND","备货计划已删除"));before=get(id);}
        var unique=new HashSet<String>();for(var i:canonical.items())if(!unique.add(i.customerProductId()))throw invalid("同一客户商品不能重复添加");
        var current=products(jdbc.sql("SELECT * FROM customer_product WHERE id IN (:ids)").param("ids",unique).query().listOfRows()).stream().collect(Collectors.toMap(Product::id,p->p));
        var saved=before==null?Map.<String,Product>of():before.details().items().stream().collect(Collectors.toMap(i->i.product().id(),Item::product));
        var items=new ArrayList<Item>();
        for(var i:canonical.items()){
            var p=saved.get(i.customerProductId());if(p!=null&&!p.customerId().equals(input.customerId()))p=null;
            if(p==null){p=current.get(i.customerProductId());if(p==null||!p.available())throw invalid("所选商品已停用或不存在，请移除后重新选择");}
            if(!p.customerId().equals(input.customerId()))throw invalid("所选商品不属于当前客户");
            long suggested=quantity(i.monthlySales(),input.months(),i.fbaStock(),i.awdStock());
            items.add(new Item(p,i.monthlySales(),i.fbaStock(),i.awdStock(),i.quantity()==null?suggested:i.quantity(),i.remark(),suggested,i.cartons()));
        }
        var details=new Details(canonical.name(),input.customerId(),canonical.market(),input.planDate(),input.months(),canonical.remark(),items);
        if(before!=null&&before.details().equals(details))return before; // No-op and lost-response retry create no audit/version churn.
        if(before!=null&&(input.version()==null||before.version()!=input.version()))throw conflict("计划已被其他人修改，当前输入已保留，请关闭后重新打开核对");
        String planId=id==null?UUID.randomUUID().toString():id;
        var p=new HashMap<String,Object>();p.put("id",planId);p.put("name",details.name());p.put("customer",details.customerId());p.put("customerName",before!=null&&before.details().customerId().equals(input.customerId())?before.customerName():customerName);p.put("date",details.planDate());p.put("payload",json(details));
        p.put("search",details.name()+" "+customerName+" "+details.market()+" "+items.stream().map(i->i.product().name()+" "+i.product().sku()).collect(Collectors.joining(" ")));
        if(before==null){
            p.put("number","RP-"+input.planDate().toString().replace("-","")+"-"+planId.substring(0,8).toUpperCase(Locale.ROOT));p.put("actor",actor.userId());p.put("key",key);p.put("hash",hash);
            try{jdbc.sql("INSERT INTO fba_replenishment_plan(id,plan_number,name,customer_id,customer_name,plan_date,payload,search_text,created_by,request_key,request_hash) VALUES(:id,:number,:name,:customer,:customerName,:date,:payload,:search,:actor,:key,:hash)").params(p).update();}catch(org.springframework.dao.DuplicateKeyException e){throw conflict("此保存请求正在处理，请用原请求重试");}
        }else{jdbc.sql("UPDATE fba_replenishment_plan SET name=:name,customer_id=:customer,customer_name=:customerName,plan_date=:date,payload=:payload,search_text=:search,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id").params(p).update();jdbc.sql("DELETE FROM fba_replenishment_item WHERE plan_id=:id").param("id",planId).update();}
        for(var item:items)jdbc.sql("INSERT INTO fba_replenishment_item(plan_id,customer_product_id) VALUES(:id,:product)").param("id",planId).param("product",item.product().id()).update();
        var after=get(planId);record(actor,before==null?"REPLENISHMENT_CREATE":"REPLENISHMENT_UPDATE",planId,before,after,before==null?"创建备货计划":"修改备货计划");return after;
    }
    @Transactional
    void delete(String id,long version,AuthenticatedActor actor){
        jdbc.sql("SELECT id FROM fba_replenishment_plan WHERE id=:id FOR UPDATE").param("id",id).query(String.class).optional();var before=get(id);
        if(before.version()!=version)throw conflict("计划已更新，请重新打开后删除");
        jdbc.sql("UPDATE fba_replenishment_plan SET deleted=TRUE,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id").param("id",id).update();record(actor,"REPLENISHMENT_DELETE",id,before,null,"删除备货计划");
    }
    private void record(AuthenticatedActor actor,String action,String id,View before,View after,String detail){audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),action,"FBA_REPLENISHMENT_PLAN",id,true,snapshot(before),snapshot(after),detail));}
    private Map<String,?> snapshot(View value){
        if(value==null)return Map.of();var d=value.details();var result=new LinkedHashMap<String,Object>();result.put("批次名称",d.name());result.put("客户",value.customerName());result.put("店铺/站点",d.market());result.put("计划日期",d.planDate().toString());result.put("备货月数",d.months());result.put("备注",d.remark());
        for(var i:d.items()){String label=i.product().name()+"（"+i.product().sku()+"）",key=label;int occurrence=2;while(result.containsKey(key))key=label+" · "+occurrence++;result.put(key,"月销 "+i.monthlySales()+" · FBA "+i.fbaStock()+" · AWD "+i.awdStock()+" · 建议 "+i.suggestedQuantity()+" · 备货 "+i.quantity()+" "+i.product().unit()+" · 箱数 "+(i.cartons()==null?"未填写":i.cartons())+(i.remark().isEmpty()?"":" · 备注："+i.remark()));}return result;
    }
}
