package com.jiugeng.erp.customer;

import static com.jiugeng.erp.customer.CustomerTypes.*;
import com.jiugeng.erp.product.ProductLookup;
import com.jiugeng.erp.product.ProductLookup.CustomerPresentation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Parent pagination is scoped to one customer; the flat picker API remains unchanged. */
@Service
class CustomerProductGroups {
    record Item(ProductView product, String sourceStatus, String imageId, String imageUrl, ProductLookup.NamePresentation namePresentation) {}
    record Group(String productId, String parentName, String imageId, long totalChildCount, List<Item> items) {}
    record GroupPage(List<Group> items, long totalCount, long totalChildCount, int page, int size) {}
    record Selection(@NotBlank @Size(max=36) String customerId,
        @NotEmpty @Size(max=100) List<@NotBlank @Size(max=36) String> ids) {}
    private final JdbcClient jdbc;
    private final ProductLookup catalog;
    private final CustomerService customers;
    CustomerProductGroups(JdbcClient jdbc, ProductLookup catalog, CustomerService customers) {
        this.jdbc=jdbc;this.catalog=catalog;this.customers=customers;
    }
    private static final String FROM=" FROM customer_product p JOIN customer c ON c.id=p.customer_id ";
    private static final String FILTER="""
        WHERE p.deleted_at IS NULL AND p.customer_id=:customer AND (:status='' OR p.status=:status)
        AND (:q='' OR LOWER(p.product_name) LIKE :term OR LOWER(p.sku_code) LIKE :term
            OR LOWER(p.customer_product_code) LIKE :term OR LOWER(p.requirements) LIKE :term)
        """;

    @Transactional(readOnly=true)
    GroupPage groups(String customer, String q, Status status, int page, int size) {
        var params=new HashMap<String,Object>();String query=q.trim().toLowerCase(Locale.ROOT);
        params.put("customer",customer);params.put("q",query);params.put("term","%"+query+"%");params.put("status",status==null?"":status.name());
        params.put("size",size);params.put("offset",page*size);
        long count=jdbc.sql("SELECT COUNT(DISTINCT p.product_id)"+FROM+FILTER).params(params).query(Long.class).single();
        long children=jdbc.sql("SELECT COUNT(*)"+FROM+FILTER).params(params).query(Long.class).single();
        var ids=jdbc.sql("SELECT p.product_id"+FROM+FILTER+" GROUP BY p.product_id ORDER BY MAX(p.updated_at) DESC,p.product_id LIMIT :size OFFSET :offset")
            .params(params).query(String.class).list();
        if(ids.isEmpty())return new GroupPage(List.of(),count,children,page,size);
        params.put("parents",ids);
        String scope=FROM+FILTER+" AND p.product_id IN (:parents)";
        var variants=jdbc.sql("SELECT p.variant_id"+scope).params(params).query(String.class).list();
        var presentations=presentations(variants);
        var items=jdbc.sql("SELECT p.*,c.name customer_name,c.status customer_status"+scope+" ORDER BY p.product_name,p.sku_code,p.id")
            .params(params).query((r,n)-> {
                var display=presentations.get(r.getString("variant_id"));
                var product=customers.product(r,display==null?"":display.specification());
                return new Item(product,display==null?"DELETED":display.status(),display==null?null:display.imageId(),display==null?null:display.imageUrl(),
                    display!=null&&Objects.equals(display.skuName(),product.productName())?display.namePresentation():null);
            }).list();
        var totals=jdbc.sql("SELECT product_id,COUNT(*) total FROM customer_product WHERE customer_id=:customer AND deleted_at IS NULL AND product_id IN (:parents) GROUP BY product_id")
            .params(params).query((r,n)->Map.entry(r.getString("product_id"),r.getLong("total"))).list().stream().collect(Collectors.toMap(Map.Entry::getKey,Map.Entry::getValue));
        var grouped=items.stream().collect(Collectors.groupingBy(i->i.product().productId()));
        var groups=ids.stream().map(id->{
            var rows=grouped.getOrDefault(id,List.of());
            var display=rows.stream().map(i->presentations.get(i.product().variantId())).filter(Objects::nonNull).findFirst().orElse(null);
            return new Group(id,display==null?"原父体已删除":display.parentName(),display==null?null:display.parentImageId(),totals.getOrDefault(id,0L),rows);
        }).toList();
        return new GroupPage(groups,count,children,page,size);
    }

    @Transactional(readOnly=true)
    List<ProductView> selection(Selection input) {
        var ids=new LinkedHashSet<>(input.ids());
        if(ids.size()!=input.ids().size())throw new CustomerException(400,"DUPLICATE_SELECTION","请勿重复选择同一客户商品");
        var params=Map.of("ids",ids,"customer",input.customerId());
        String scope=FROM+" WHERE p.customer_id=:customer AND p.id IN (:ids) AND p.deleted_at IS NULL AND p.status='ACTIVE' AND c.status='ACTIVE'";
        var variants=jdbc.sql("SELECT p.variant_id"+scope).params(params).query(String.class).list();
        if(variants.size()!=ids.size())throw new CustomerException(409,"SELECTION_UNAVAILABLE","部分商品已停用、删除或不属于当前客户，请重新勾选");
        var displays=presentations(variants);
        if(variants.stream().anyMatch(id->!displays.containsKey(id)||!"ACTIVE".equals(displays.get(id).status())))
            throw new CustomerException(409,"SELECTION_UNAVAILABLE","部分源产品或子体已停用、删除，请重新勾选");
        var products=jdbc.sql("SELECT p.*,c.name customer_name,c.status customer_status"+scope).params(params)
            .query((r,n)->customers.product(r,displays.get(r.getString("variant_id")).specification())).list()
            .stream().collect(Collectors.toMap(ProductView::id,Function.identity()));
        return ids.stream().map(products::get).toList();
    }

    private Map<String,CustomerPresentation> presentations(List<String> ids) {
        return catalog.customerPresentations(ids).stream().collect(Collectors.toMap(CustomerPresentation::variantId,Function.identity()));
    }
}

@RestController @Profile("!mock") @RequestMapping("/api/v1/customers/products")
class CustomerProductGroupsController {
    private final CustomerProductGroups service;
    CustomerProductGroupsController(CustomerProductGroups service) {this.service=service;}
    @GetMapping("/groups") @PreAuthorize("hasAuthority('customers.read')")
    CustomerProductGroups.GroupPage groups(@RequestParam @NotBlank @Size(max=36) String customerId,
        @RequestParam(defaultValue="") @Size(max=128) String q,@RequestParam(required=false) Status status,
        @RequestParam(defaultValue="0") @Min(0) @Max(100000) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.groups(customerId,q,status,page,size);
    }
    @PostMapping("/order-selection") @PreAuthorize("hasAuthority('customers.read') and hasAuthority('orders.write')")
    List<ProductView> selection(@Valid @RequestBody CustomerProductGroups.Selection input) {return service.selection(input);}
}
