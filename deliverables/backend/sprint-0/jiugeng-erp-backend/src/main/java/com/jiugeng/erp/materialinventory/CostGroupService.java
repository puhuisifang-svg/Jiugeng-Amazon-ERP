package com.jiugeng.erp.materialinventory;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Parent pagination for the cost workbench; the existing SKU API remains compatible. */
@Service
class CostGroupService {
    private final JdbcClient jdbc;
    private final CostService costs;

    CostGroupService(JdbcClient jdbc, CostService costs) { this.jdbc = jdbc; this.costs = costs; }

    record Parent(String id, String name, String imageId) {}
    record Group(Parent product, long skuCount, List<CostService.Row> children) {}
    record Page(List<Group> items, long totalCount, long matchingSkuCount, int page, int size) {}
    private record Candidate(CostService.Sku sku, String currentId, String draftId) {}
    private static final String NAME = "COALESCE(NULLIF(p.product_name,''),NULLIF(p.name_zh,''),p.name_en,'未命名产品')";
    private static final String ORDER = " ORDER BY p.updated_at DESC,p.id,v.sku_code_normalized,v.id";

    List<Parent> parents() {
        return jdbc.sql("SELECT p.id," + NAME + " name,p.main_image_asset_id FROM product p "
            + "WHERE p.deleted_at IS NULL AND EXISTS (SELECT 1 FROM product_variant v WHERE v.product_id=p.id AND v.deleted_at IS NULL) "
            + "ORDER BY p.updated_at DESC,p.id")
            .query((r,n) -> new Parent(r.getString("id"), r.getString("name"), r.getString("main_image_asset_id"))).list();
    }

    Page page(String q, String productId, String state, int page, int size) {
        if (!Set.of("", "MISSING", "DRAFT", "EFFECTIVE", "STALE", "INCOMPLETE").contains(state))
            throw CostService.invalid("成本状态无效");
        var params = new HashMap<String, Object>();
        params.put("q", "%" + q.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        params.put("parent", productId);
        String from = " FROM product_variant v JOIN product p ON p.id=v.product_id "
            + "LEFT JOIN sku_cost_state s ON s.variant_id=v.id WHERE v.deleted_at IS NULL AND p.deleted_at IS NULL "
            + "AND (:parent='' OR p.id=:parent) AND (v.variant_name LIKE :q ESCAPE '!' OR v.sku_code LIKE :q ESCAPE '!' OR "
            + NAME + " LIKE :q ESCAPE '!')";
        from += switch (state) {
            case "MISSING" -> " AND s.current_id IS NULL";
            case "DRAFT" -> " AND s.draft_id IS NOT NULL";
            case "EFFECTIVE" -> " AND s.current_id IS NOT NULL";
            default -> "";
        };
        List<String> ids;
        List<CostService.Row> rows;
        long total, matching;
        if (state.equals("STALE") || state.equals("INCOMPLETE")) {
            // These two existing filters require source checks, before grouping and pagination.
            var filtered = candidates(from + ORDER, params).stream().map(this::row).filter(r -> {
                if (state.equals("STALE")) return r.stale() || r.draft() != null && r.draft().stale();
                var input = r.draft() != null ? r.draft().input() : r.current() != null ? r.current().input() : costs.initial(r.sku().id());
                return !costs.preview(r.sku().id(), input).errors().isEmpty();
            }).toList();
            var allIds = filtered.stream().map(r -> r.sku().productId()).distinct().toList();
            total = allIds.size(); matching = filtered.size();
            ids = allIds.stream().skip((long) page * size).limit(size).toList();
            var selected = new HashSet<>(ids);
            rows = filtered.stream().filter(r -> selected.contains(r.sku().productId())).toList();
        } else {
            total = jdbc.sql("SELECT COUNT(DISTINCT p.id)" + from).params(params).query(Long.class).single();
            matching = jdbc.sql("SELECT COUNT(*)" + from).params(params).query(Long.class).single();
            params.put("limit", size); params.put("offset", (long) page * size);
            ids = jdbc.sql("SELECT DISTINCT p.id,p.updated_at" + from + " ORDER BY p.updated_at DESC,p.id LIMIT :limit OFFSET :offset")
                .params(params).query((r,n) -> r.getString("id")).list();
            if (ids.isEmpty()) return new Page(List.of(), total, matching, page, size);
            params.put("ids", ids);
            rows = candidates(from + " AND p.id IN (:ids)" + ORDER, params).stream().map(this::row).toList();
        }
        if (ids.isEmpty()) return new Page(List.of(), total, matching, page, size);
        var parents = jdbc.sql("SELECT p.id," + NAME + " name,p.main_image_asset_id FROM product p WHERE p.id IN (:ids)")
            .param("ids", ids).query((r,n) -> new Parent(r.getString("id"), r.getString("name"), r.getString("main_image_asset_id")))
            .list().stream().collect(Collectors.toMap(Parent::id, Function.identity()));
        var counts = jdbc.sql("SELECT product_id,COUNT(*) count FROM product_variant WHERE deleted_at IS NULL AND product_id IN (:ids) GROUP BY product_id")
            .param("ids", ids).query((r,n) -> Map.entry(r.getString("product_id"), r.getLong("count")))
            .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        var children = rows.stream().collect(Collectors.groupingBy(r -> r.sku().productId()));
        return new Page(ids.stream().map(id -> new Group(parents.get(id), counts.getOrDefault(id, 0L), children.getOrDefault(id, List.of()))).toList(), total, matching, page, size);
    }

    private List<Candidate> candidates(String from, Map<String, Object> params) {
        return jdbc.sql("SELECT v.id,v.product_id," + NAME + " product_name,v.variant_name,v.sku_code,v.main_image_asset_id,"
            + "v.status vs,p.status ps,s.current_id,s.draft_id" + from).params(params)
            .query((r,n) -> new Candidate(new CostService.Sku(r.getString("id"), r.getString("product_id"), r.getString("product_name"),
                r.getString("variant_name"), r.getString("sku_code"), r.getString("main_image_asset_id"),
                "ACTIVE".equals(r.getString("vs")) && "ACTIVE".equals(r.getString("ps"))), r.getString("current_id"), r.getString("draft_id"))).list();
    }

    private CostService.Row row(Candidate candidate) {
        var current = candidate.currentId() == null ? null : costs.version(candidate.currentId());
        var draft = candidate.draftId() == null ? null : costs.version(candidate.draftId());
        return new CostService.Row(candidate.sku(), current, draft, current != null && current.stale());
    }
}
