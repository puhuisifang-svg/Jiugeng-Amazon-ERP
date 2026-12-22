package com.jiugeng.erp.customer;

import com.jiugeng.erp.product.CustomsProfiles;

import static com.jiugeng.erp.customer.CustomerTypes.*;
import com.jiugeng.erp.iam.AuditTrail;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.product.ProductLookup;
import com.jiugeng.erp.catalogmedia.CatalogImageGateway;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CustomerService implements CustomerProductLookup {
    private final JdbcClient jdbc;
    private final ProductLookup catalog;
    private final AuditTrail audit;
    private final CatalogImageGateway images;
    CustomerService(JdbcClient jdbc, ProductLookup catalog, AuditTrail audit, CatalogImageGateway images) {
        this.jdbc=jdbc; this.catalog=catalog; this.audit=audit; this.images=images;
    }
    private static final String CUSTOMER_FILTER = """
        FROM customer WHERE (:status='' OR status=:status) AND (:q='' OR
        LOWER(name) LIKE :term OR LOWER(account_1688) LIKE :term OR LOWER(contact_person) LIKE :term
        OR LOWER(phone) LIKE :term OR LOWER(wechat_id) LIKE :term)
        """;
    private static final String PRODUCT_FROM = " FROM customer_product p JOIN customer c ON c.id=p.customer_id ";
    private static final String PRODUCT_FILTER = """
        WHERE p.deleted_at IS NULL AND (:status='' OR p.status=:status) AND (:customer='' OR p.customer_id=:customer) AND
        (:q='' OR LOWER(c.name) LIKE :term OR LOWER(p.sku_code) LIKE :term OR LOWER(p.product_name) LIKE :term
        OR LOWER(p.customer_product_code) LIKE :term OR LOWER(p.requirements) LIKE :term)
        """;
    @Transactional(readOnly=true)
    Page<CustomerView> customers(String q,Status status,int page,int size) {
        var params=filters(q,status); params.put("size",size); params.put("offset",page*size);
        long count=jdbc.sql("SELECT COUNT(*) "+CUSTOMER_FILTER).params(params).query(Long.class).single();
        var items=jdbc.sql("SELECT *, (id=(SELECT default_customer_id FROM customer_preferences WHERE id=1)) default_customer "+CUSTOMER_FILTER+" ORDER BY updated_at DESC,id LIMIT :size OFFSET :offset")
            .params(params).query(this::customer).list();
        return new Page<>(items,count,page,size);
    }
    @Transactional(readOnly=true)
    Page<ProductView> products(String q,String customerId,Status status,int page,int size) {
        var params=filters(q,status); params.put("customer",customerId); params.put("size",size); params.put("offset",page*size);
        long count=jdbc.sql("SELECT COUNT(*) "+PRODUCT_FROM+PRODUCT_FILTER).params(params).query(Long.class).single();
        var items=jdbc.sql("SELECT p.*,c.name customer_name,c.status customer_status "+PRODUCT_FROM+PRODUCT_FILTER+
            " ORDER BY p.updated_at DESC,p.id LIMIT :size OFFSET :offset").params(params).query(this::product).list();
        return new Page<>(items,count,page,size);
    }
    private static final com.fasterxml.jackson.databind.ObjectReader OPTION_READER =
        new com.fasterxml.jackson.databind.ObjectMapper().readerFor(CustomsOption.class);

    @Transactional(readOnly=true)
    List<CustomsOption> customsOptions() {
        // The snapshot is TEXT on both H2 and MySQL. Read only the two top-level fields,
        // keeping the most recently used pair first, without loading product entities.
        var options = new LinkedHashSet<CustomsOption>();
        jdbc.sql("""
            SELECT customs_data FROM customer_product
            WHERE deleted_at IS NULL AND customs_data IS NOT NULL AND customs_data <> ''
            ORDER BY updated_at DESC, id DESC
            """).query((ResultSet row) -> {
                var pair = customsOption(row.getString(1));
                if (pair != null) options.add(pair);
            });
        return List.copyOf(options);
    }

    private static CustomsOption customsOption(String snapshot) {
        try {
            CustomsOption pair = OPTION_READER.readValue(snapshot);
            if (pair == null || pair.chinaCode() == null || pair.nameZh() == null) return null;
            String code = pair.chinaCode().strip(), name = pair.nameZh().strip();
            return code.matches("[0-9]{10}") && !name.isBlank() && name.length() <= 200
                ? new CustomsOption(code, name) : null;
        } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
            // A malformed legacy snapshot cannot be offered as a reference.
            return null;
        }
    }

    @Transactional(readOnly=true)
    Page<CustomsHistoryView> customsHistory(String hsCode, String excludeId, String nameZh, int page, int size) {
        if (!hsCode.matches("[0-9]{10}")) throw new CustomerException(400,"HS_CODE_INVALID","请输入10位HS编码");
        String pattern = "\"chinaCode\"\\s*:\\s*\"\\s*" + hsCode + "\\s*\"";
        String from = PRODUCT_FROM + " WHERE p.deleted_at IS NULL AND p.id<>:exclude AND REGEXP_LIKE(p.customs_data,:pattern) ";
        String query = "SELECT p.id,p.product_name,p.sku_code,p.status,p.version,p.updated_at,p.customs_data,c.name customer_name "
            + from + " ORDER BY p.updated_at DESC,p.id DESC";
        var params = Map.of("exclude", excludeId, "pattern", pattern);
        if (!nameZh.isBlank()) {
            // Compare decoded names before paging. A name may contain quotes, whitespace or regex characters.
            var selected = new CustomsOption(hsCode, nameZh.strip());
            return jdbc.sql(query).params(params).query((ResultSet rs) -> {
                long count = 0;
                var items = new ArrayList<CustomsHistoryView>();
                while (rs.next()) {
                    if (!selected.equals(customsOption(rs.getString("customs_data")))) continue;
                    if (count++ >= (long) page * size && items.size() < size) items.add(historyItem(rs));
                }
                return new Page<>(items, count, page, size);
            });
        }
        long count = jdbc.sql("SELECT COUNT(*) " + from).params(params).query(Long.class).single();
        var items = jdbc.sql(query + " LIMIT :size OFFSET :offset").params(params)
            .param("size", size).param("offset", page * size).query((rs, n) -> historyItem(rs)).list();
        return new Page<>(items, count, page, size);
    }

    private static CustomsHistoryView historyItem(ResultSet r) throws SQLException {
        return new CustomsHistoryView(
            r.getString("id"), r.getString("customer_name"), r.getString("product_name"), r.getString("sku_code"),
            Status.valueOf(r.getString("status")), r.getTimestamp("updated_at").toInstant(),
            CustomsProfiles.decode(r.getString("customs_data"), r.getLong("version")));
    }
    private Map<String,Object> filters(String q,Status status) {
        var params=new HashMap<String,Object>(); String term=q.trim().toLowerCase(Locale.ROOT);
        params.put("q",term); params.put("term","%"+term+"%"); params.put("status",status==null?"":status.name()); return params;
    }
    @Transactional(readOnly=true)
    CustomerView getCustomer(String id) {
        return jdbc.sql("SELECT *, (id=(SELECT default_customer_id FROM customer_preferences WHERE id=1)) default_customer FROM customer WHERE id=:id").param("id",id).query(this::customer).optional()
            .orElseThrow(()->new CustomerException(404,"CUSTOMER_NOT_FOUND","客户不存在"));
    }
    private ProductView getProduct(String id) {
        return jdbc.sql("SELECT p.*,c.name customer_name,c.status customer_status "+PRODUCT_FROM+" WHERE p.id=:id AND p.deleted_at IS NULL")
            .param("id",id).query(this::product).optional()
            .orElseThrow(()->new CustomerException(404,"CUSTOMER_PRODUCT_NOT_FOUND","客户商品不存在"));
    }
    @Transactional
    CustomerView addAddress(String id,Address input,AuthenticatedActor actor) {
        jdbc.sql("SELECT id FROM customer WHERE id=:id FOR UPDATE").param("id",id).query(String.class).optional()
            .orElseThrow(()->new CustomerException(404,"CUSTOMER_NOT_FOUND","客户不存在"));
        var before=getCustomer(id);
        if(before.status()!=Status.ACTIVE)throw new CustomerException(409,"CUSTOMER_DISABLED","客户已停用，不能新增收货地址");
        var value=CustomerAddresses.normalize(List.of(input)).getFirst();
        // Exact duplicates are safe retries, including a lost success response.
        if(before.addresses().stream().anyMatch(a->Objects.equals(a.contactPerson(),value.contactPerson())&&Objects.equals(a.phone(),value.phone())&&Objects.equals(a.address(),value.address())))return before;
        if(before.addresses().size()>=50)throw new CustomerException(400,"CUSTOMER_ADDRESS_LIMIT","每个客户最多50个收货地址");
        var entries=new ArrayList<Address>();
        for(var a:before.addresses())entries.add(new Address(a.contactPerson(),a.phone(),a.address(),a.defaultAddress()&&!input.defaultAddress()));
        entries.add(new Address(value.contactPerson(),value.phone(),value.address(),input.defaultAddress()||entries.isEmpty()));
        var normalized=CustomerAddresses.normalize(entries);
        jdbc.sql("UPDATE customer SET addresses=:addresses,address=:address,version=version+1,updated_by=:actor,updated_at=CURRENT_TIMESTAMP WHERE id=:id")
            .param("addresses",CustomerAddresses.encode(normalized)).param("address",normalized.stream().filter(Address::defaultAddress).findFirst().orElseThrow().address())
            .param("actor",actor.userId()).param("id",id).update();
        var after=getCustomer(id);audit(actor,"CUSTOMER_ADDRESS_ADD","CUSTOMER",id,customerAudit(before),customerAudit(after));return after;
    }
    @Transactional
    CustomerView saveCustomer(String id,CustomerInput input,AuthenticatedActor actor) {
        if(!com.jiugeng.erp.ChinaPhone.mobile(input.phone()))throw new CustomerException(400,"PHONE_INVALID","请填写有效的中国大陆手机号");
        if(!com.jiugeng.erp.ChinaPhone.contact(input.registeredPhone()))throw new CustomerException(400,"PHONE_INVALID",com.jiugeng.erp.ChinaPhone.MESSAGE);
        var addresses=input.addresses()==null?null:CustomerAddresses.normalize(input.addresses());
        String encodedTitles=input.invoiceTitles()==null?null:CustomerInvoiceTitles.encode(input.invoiceTitles());
        String oldDefault=jdbc.sql("SELECT COALESCE(default_customer_id,'') FROM customer_preferences WHERE id=1 FOR UPDATE").query(String.class).single();
        boolean create=id==null; CustomerView before=create?null:getCustomer(id);
        if(input.status()==Status.DISABLED && (Boolean.TRUE.equals(input.defaultCustomer()) || Objects.equals(id,oldDefault)))
            throw new CustomerException(409,"DEFAULT_CUSTOMER_DISABLED","默认客户不能停用，请先将其他启用客户设为默认");
        if(Boolean.FALSE.equals(input.defaultCustomer()) && Objects.equals(id,oldDefault))
            throw new CustomerException(409,"DEFAULT_CUSTOMER_REQUIRED","请通过设置其他默认客户进行切换");

        boolean exportEnabled=input.exportEnabled()==null?(before!=null&&before.exportEnabled()):input.exportEnabled();
        ExportProfile profile=input.exportProfile()!=null?input.exportProfile():before!=null?before.exportProfile():new ExportProfile("","","","","");
        String prefix=text(profile.prefix()).toUpperCase(Locale.ROOT),company=text(profile.name());
        if(exportEnabled&&(company.isBlank()||!prefix.matches("[A-Z]{1,20}")))throw new CustomerException(400,"EXPORT_PROFILE_REQUIRED","境外出口客户须填写公司名称及1至20位英文字母的公司简称");
        if(exportEnabled&&(text(profile.address()).isBlank()||text(profile.phone()).isBlank()))throw new CustomerException(400,"EXPORT_PROFILE_REQUIRED","境外出口客户须填写公司地址和联系电话");
        if(!com.jiugeng.erp.ChinaPhone.contact(profile.phone()))throw new CustomerException(400,"PHONE_INVALID",com.jiugeng.erp.ChinaPhone.MESSAGE);
        for(String value:List.of(company,prefix,text(profile.address()),text(profile.phone()),text(profile.fax())))
            if(value.chars().anyMatch(Character::isISOControl))throw new CustomerException(400,"EXPORT_PROFILE_INVALID","境内发货人信息不能包含控制字符");

        if(create) id=UUID.randomUUID().toString();
        var params=new HashMap<String,Object>(); params.put("id",id); params.put("actor",actor.userId());
        params.put("name",required(input.name(),"客户名称")); params.put("account",text(input.account1688()));
        params.put("contact",text(input.contactPerson())); params.put("phone",text(input.phone()));
        params.put("wechat",text(input.wechatId())); params.put("address",text(input.address())); params.put("remark",text(input.remark()));
        params.put("status",input.status().name()); params.put("version",input.version());
        params.put("invoice",text(input.invoiceTitle())); params.put("tax",text(input.taxNumber()));
        params.put("registeredAddress",text(input.registeredAddress())); params.put("registeredPhone",text(input.registeredPhone()));
        params.put("bank",text(input.bankName())); params.put("accountNumber",text(input.bankAccount()));
        if(input.invoiceTitles()!=null) {
            var first=input.invoiceTitles().isEmpty()?new InvoiceTitle("","","","","",""):input.invoiceTitles().get(0);
            params.put("invoice",text(first.invoiceTitle()));params.put("tax",text(first.taxNumber()));
            params.put("registeredAddress",text(first.registeredAddress()));params.put("registeredPhone",text(first.registeredPhone()));
            params.put("bank",text(first.bankName()));params.put("accountNumber",text(first.bankAccount()));
        }
        if(addresses!=null) params.put("address",addresses.stream().filter(Address::defaultAddress).findFirst().map(Address::address).orElse(""));
        if(create) {
            jdbc.sql("""
                INSERT INTO customer(id,name,account_1688,contact_person,phone,wechat_id,address,remark,status,created_by,updated_by,invoice_title,tax_number,registered_address,registered_phone,bank_name,bank_account)
                VALUES(:id,:name,:account,:contact,:phone,:wechat,:address,:remark,:status,:actor,:actor,:invoice,:tax,:registeredAddress,:registeredPhone,:bank,:accountNumber)
                """).params(params).update();
        } else if(jdbc.sql("""
            UPDATE customer SET name=:name,account_1688=:account,contact_person=:contact,phone=:phone,wechat_id=:wechat,
            address=:address,remark=:remark,status=:status,invoice_title=:invoice,tax_number=:tax,registered_address=:registeredAddress,registered_phone=:registeredPhone,bank_name=:bank,bank_account=:accountNumber,version=version+1,updated_by=:actor,updated_at=CURRENT_TIMESTAMP
            WHERE id=:id AND version=:version
            """).params(params).update()!=1) throw conflict();
        if(Boolean.TRUE.equals(input.defaultCustomer()) && !id.equals(oldDefault)) {
            jdbc.sql("UPDATE customer_preferences SET default_customer_id=:id WHERE id=1").param("id",id).update();
            if(!oldDefault.isBlank()) jdbc.sql("UPDATE customer SET version=version+1 WHERE id=:id").param("id",oldDefault).update();
            audit(actor,"CUSTOMER_DEFAULT_CHANGE","CUSTOMER",id,Map.of("defaultCustomerId",oldDefault),Map.of("defaultCustomerId",id));
        }
        if(input.invoiceTitles()!=null)
            jdbc.sql("UPDATE customer SET invoice_titles=:titles WHERE id=:id")
                .param("titles",encodedTitles).param("id",id).update();
        if(addresses!=null) jdbc.sql("UPDATE customer SET addresses=:addresses WHERE id=:id")
            .param("addresses",CustomerAddresses.encode(addresses)).param("id",id).update();
        String image=input.wechatImageId()==null?(before==null?null:before.wechatImageId()):input.wechatImageId().isBlank()?null:input.wechatImageId();
        try { images.attach(image,CatalogImageGateway.Purpose.CUSTOMER_WECHAT,"CUSTOMER",id,actor); }
        catch(CatalogImageGateway.AttachmentException e) { throw new CustomerException(e.status(),e.code(),e.getMessage()); }
        if(before!=null)images.releaseReplaced(before.wechatImageId(),image,"CUSTOMER",id);
        jdbc.sql("UPDATE customer SET wechat_image_id=:image WHERE id=:id").param("image",image,java.sql.Types.VARCHAR).param("id",id).update();
        jdbc.sql("UPDATE customer SET export_enabled=:enabled,export_company_name=:name,export_company_prefix=:prefix,export_company_address=:address,export_company_phone=:phone,export_company_fax=:fax WHERE id=:id")
            .param("id",id).param("enabled",exportEnabled).param("name",company).param("prefix",prefix).param("address",text(profile.address())).param("phone",text(profile.phone())).param("fax",text(profile.fax())).update();
        var after=getCustomer(id);
        // Contact details and free text never enter audit logs.
        audit(actor,create?"CUSTOMER_CREATE":"CUSTOMER_UPDATE","CUSTOMER",id,
            before==null?null:customerAudit(before),customerAudit(after));
        return after;
    }
    @Transactional
    ProductView saveProduct(String id,ProductInput input,AuthenticatedActor actor) {
        boolean create=id==null; ProductView before=create?null:getProduct(id);
        if(before!=null && (!before.customerId().equals(input.customerId()) || !before.productId().equals(input.productId()) || !before.variantId().equals(input.variantId())))
            throw new CustomerException(400,"CUSTOMER_PRODUCT_IDENTITY_IMMUTABLE","已建档商品不能更换客户或 SKU，请另行新增");
        // Serialize customer status updates with quotation creation/update.
        jdbc.sql("SELECT id FROM customer WHERE id=:id FOR UPDATE").param("id",input.customerId()).query(String.class).optional()
            .orElseThrow(()->new CustomerException(404,"CUSTOMER_NOT_FOUND","客户不存在"));
        jdbc.sql("SELECT id FROM product WHERE id=:id AND deleted_at IS NULL FOR UPDATE").param("id",input.productId()).query(String.class).optional()
            .orElseThrow(()->new CustomerException(400,"CUSTOMER_SKU_INVALID","产品已删除或不存在"));
        jdbc.sql("SELECT id FROM product_variant WHERE id=:id AND deleted_at IS NULL FOR UPDATE").param("id",input.variantId()).query(String.class).optional()
            .orElseThrow(()->new CustomerException(400,"CUSTOMER_SKU_INVALID","SKU 已删除或不存在"));
        var customer=getCustomer(input.customerId());
        String skuCode=before==null?"":before.skuCode(), productName=before==null?"":before.productName();
        if(create || input.status()==Status.ACTIVE) {
            if(customer.status()!=Status.ACTIVE) throw new CustomerException(409,"CUSTOMER_DISABLED","客户已停用，请先启用客户");
            var sku=catalog.findSku(input.productId(),input.variantId())
                .orElseThrow(()->new CustomerException(400,"CUSTOMER_SKU_INVALID","请选择有效的产品 SKU"));
            if(!sku.active()) throw new CustomerException(409,"CUSTOMER_SKU_DISABLED","SKU 或所属产品已停用");
            if(create && input.skuCode()==null && !sku.skuCode().startsWith("SYS-SKU-"))skuCode=sku.skuCode(); productName=sku.name();
        }
        if(input.skuCode()!=null)skuCode=text(input.skuCode());
        if(!skuCode.isBlank() && jdbc.sql("SELECT COUNT(*) FROM customer_product WHERE customer_id=:customer AND UPPER(TRIM(sku_code))=:code AND variant_id<>:variant AND deleted_at IS NULL AND (:id IS NULL OR id<>:id)").param("customer",input.customerId()).param("code",skuCode.toUpperCase(Locale.ROOT)).param("variant",input.variantId()).param("id",id,java.sql.Types.VARCHAR).query(Long.class).single()>0)
            throw new CustomerException(409,"CUSTOMER_SKU_CODE_DUPLICATE","该客户的 SKU 编码已存在，请使用其他编码");
        String customsData=before==null||before.customs()==null?null:CustomsProfiles.encode(before.customs());
        if(input.customs()!=null)try { customsData=CustomsProfiles.encode(CustomsProfiles.normalize(input.customs())); }
        catch(CustomsProfiles.ValidationException e){throw new CustomerException(400,e.code(),e.getMessage());}
        if(create) id=UUID.randomUUID().toString();
        var params=new HashMap<String,Object>(); params.put("id",id); params.put("actor",actor.userId());
        params.put("customer",input.customerId()); params.put("product",input.productId()); params.put("variant",input.variantId());
        params.put("customs",customsData); params.put("sku",skuCode); params.put("name",productName); params.put("price",input.supplyPrice());
        params.put("unit",required(input.priceUnit(),"计价单位")); params.put("code",text(input.customerProductCode()));
        params.put("requirements",text(input.requirements())); params.put("status",input.status().name()); params.put("version",input.version());
        try {
            if(create) jdbc.sql("""
                INSERT INTO customer_product(id,customer_id,product_id,variant_id,sku_code,product_name,supply_price,price_unit,
                customer_product_code,requirements,status,created_by,updated_by,customs_data)
                VALUES(:id,:customer,:product,:variant,:sku,:name,:price,:unit,:code,:requirements,:status,:actor,:actor,:customs)
                """).params(params).update();
            else if(jdbc.sql("""
                UPDATE customer_product SET sku_code=:sku,product_name=:name,supply_price=:price,price_unit=:unit,
                customer_product_code=:code,requirements=:requirements,status=:status,customs_data=:customs,version=version+1,
                updated_by=:actor,updated_at=CURRENT_TIMESTAMP WHERE id=:id AND version=:version AND deleted_at IS NULL
                """).params(params).update()!=1) throw conflict();
        } catch(DuplicateKeyException error) {
            throw new CustomerException(409,"CUSTOMER_SKU_DUPLICATE","该客户已维护此 SKU，请编辑现有记录（含停用记录）");
        }
        var after=getProduct(id);
        audit(actor,create?"CUSTOMER_PRODUCT_CREATE":"CUSTOMER_PRODUCT_UPDATE","CUSTOMER_PRODUCT",id,
            before==null?null:productAudit(before),productAudit(after));
        return after;
    }
    @Transactional(readOnly=true)
    CustomerView defaultCustomer() {
        return jdbc.sql("SELECT default_customer_id FROM customer_preferences WHERE id=1").query(String.class).optional()
            .map(this::getCustomer).orElse(null);
    }
    @Override @Transactional
    public String shippingUnit(String customerProductId) {
        String unit=jdbc.sql("SELECT price_unit FROM customer_product WHERE id=:id")
            .param("id",customerProductId).query(String.class).single().trim();
        if (unit.isEmpty()) throw new CustomerException(400,"CUSTOMER_FIELD_INVALID","客户商品缺少计价单位");
        return unit.equals("套") ? "SET" : unit;
    }
    @Override @Transactional
    public Optional<ShippingProduct> active(String id) { return lookup(id,false); }
    @Override @Transactional
    public Optional<ShippingProduct> forExisting(String id) { return lookup(id,true); }
    private Optional<ShippingProduct> lookup(String id,boolean existing) {
        if(id==null || id.isBlank()) return Optional.empty();
        return jdbc.sql("SELECT p.*,c.name customer_name FROM customer_product p JOIN customer c ON c.id=p.customer_id WHERE p.id=:id AND (p.deleted_at IS NULL AND p.status='ACTIVE' OR :existing=TRUE AND p.deleted_at IS NOT NULL) AND c.status='ACTIVE' FOR UPDATE").param("existing",existing)
            .param("id",id).query((r,n)->new ShippingProduct(r.getString("id"),r.getString("customer_id"),r.getString("customer_name"),
                r.getString("product_id"),r.getString("variant_id"),r.getString("customer_product_code"),r.getString("requirements"),r.getString("sku_code"))).optional()
            .filter(value->(existing?catalog.findExistingSku(value.productId(),value.variantId()):catalog.findSku(value.productId(),value.variantId())).map(ProductLookup.SkuReference::active).orElse(false));
    }
    private String text(String value) {
        String result=value==null?"":value.trim();
        if(result.chars().anyMatch(c->c<32 && c!='\n' && c!='\t'))
            throw new CustomerException(400,"CUSTOMER_FIELD_INVALID","字段包含无效字符");
        return result;
    }
    private String required(String value,String label) {
        String result=text(value); if(result.isBlank()) throw new CustomerException(400,"CUSTOMER_FIELD_INVALID",label+"不能为空"); return result;
    }
    private CustomerException conflict() { return new CustomerException(409,"CUSTOMER_VERSION_CONFLICT","记录已被其他用户修改，请刷新后重新编辑"); }
    private Map<String,?> customerAudit(CustomerView v) { return Map.of("status",v.status(),"version",v.version(),"defaultCustomer",v.defaultCustomer(),"exportEnabled",v.exportEnabled()); }
    private Map<String,?> productAudit(ProductView v) {
        return Map.of("customerId",v.customerId(),"variantId",v.variantId(),"supplyPrice",v.supplyPrice()==null?"未定价":v.supplyPrice(),"priceUnit",v.priceUnit(),
            "status",v.status(),"version",v.version());
    }
    private void audit(AuthenticatedActor actor,String action,String type,String id,Map<String,?> before,Map<String,?> after) {
        audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),action,type,id,true,before,after,"客户档案或客户报价变更"));
    }
    private CustomerView customer(ResultSet r,int row) throws SQLException {
        return new CustomerView(r.getString("id"),r.getString("name"),r.getString("account_1688"),r.getString("contact_person"),
            r.getString("phone"),r.getString("wechat_id"),r.getString("address"),r.getString("remark"),Status.valueOf(r.getString("status")),
            r.getLong("version"),r.getTimestamp("updated_at").toInstant(),r.getString("invoice_title"),r.getString("tax_number"),r.getString("registered_address"),r.getString("registered_phone"),r.getString("bank_name"),r.getString("bank_account"),r.getBoolean("default_customer"),CustomerInvoiceTitles.read(r),CustomerAddresses.read(r),r.getString("wechat_image_id"),r.getBoolean("export_enabled"),new ExportProfile(r.getString("export_company_name"),r.getString("export_company_prefix"),r.getString("export_company_address"),r.getString("export_company_phone"),r.getString("export_company_fax")));
    }
    private ProductView product(ResultSet r,int row) throws SQLException {
        return product(r,catalog.skuSpecification(r.getString("product_id"),r.getString("variant_id")));
    }
    ProductView product(ResultSet r,String specification) throws SQLException {
        return new ProductView(r.getString("id"),r.getString("customer_id"),r.getString("customer_name"),Status.valueOf(r.getString("customer_status")),
            r.getString("product_id"),r.getString("variant_id"),r.getString("sku_code"),r.getString("product_name"),r.getBigDecimal("supply_price"),
            r.getString("price_unit"),r.getString("customer_product_code"),r.getString("requirements"),Status.valueOf(r.getString("status")),
            r.getLong("version"),r.getTimestamp("updated_at").toInstant(),specification,CustomsProfiles.decode(r.getString("customs_data"),r.getLong("version")));
    }
}
