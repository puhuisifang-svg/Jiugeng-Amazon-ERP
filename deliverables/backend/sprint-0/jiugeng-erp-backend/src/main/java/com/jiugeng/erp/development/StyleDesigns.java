package com.jiugeng.erp.development;

import static com.jiugeng.erp.development.VisualDevelopment.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;

/** The latest public drawing is a template. Each issued style pins its own immutable version. */
final class StyleDesigns {
    private StyleDesigns() {}

    static String effective(JsonNode project, String style, String latest) {
        String pinned = text(project.path("styleDesignIds"), style);
        return pinned.isEmpty() ? latest : pinned;
    }

    static void pin(ObjectNode project, String style, String design) {
        ObjectNode bindings = project.path("styleDesignIds") instanceof ObjectNode obj ? obj : project.putObject("styleDesignIds");
        bindings.put(style, design);
    }

    static boolean applies(JsonNode project, String style, Entry design) {
        return Set.of("CONFIRMED","HISTORICAL").contains(design.state())
                && design.id().equals(effective(project, style, "CONFIRMED".equals(design.state()) ? design.id() : ""));
    }

    static Entry forStyle(VisualDevelopment work, Project p, String style) {
        String id = text(p.document().path("styleDesignIds"), style);
        Entry design = id.isEmpty() ? work.current(p.id()) : work.entry(p.id(),id,"DESIGN");
        check(applies(p.document(),style,design),"本款图纸已变更，请重新核对");
        return design;
    }

    /** Protect work created before explicit bindings as well as new orders. No database migration. */
    static void preserve(VisualDevelopment work, Project p, ObjectNode project, JsonNode next) {
        var names = new HashMap<String,String>();
        for(JsonNode row:next.path("styles"))names.put(text(row,"id"),text(row,"name"));
        var orders=work.records(p.id(),"SAMPLE");
        for(Entry order:orders) {
            for(JsonNode row:order.document().path("results")){
                String style=text(row,"styleId");
                boolean accepted=order.id().equals(text(project.path("finalSamples"),style));
                if(accepted || (Set.of("PENDING","SENT","RECEIVED").contains(order.state())
                        && text(project.path("styleDesignIds"),style).isBlank()))
                    pin(project,style,text(order.document(),"designId"));
            }
        }
        for(Entry exemption:work.records(p.id(),"EXEMPTION"))
            for(String style:strings(exemption.document().path("styleIds")))
                if(text(project.path("styleDesignIds"),style).isBlank())
                    pin(project,style,text(exemption.document(),"designId"));
        for(var binding:work.database().sql("SELECT style_id,design_id FROM development_style_handover WHERE project_id=:p")
                .param("p",p.id()).query().listOfRows())
            pin(project,binding.get("style_id").toString(),binding.get("design_id").toString());
        for(JsonNode row:p.document().path("styles")){
            String style=text(row,"id");
            if(project.path("styleDesignIds").has(style))
                check(text(row,"name").equals(names.get(style)),"新版图纸须保留已下发、验收或交接的款式及名称");
        }
    }

    static void validateDimensions(JsonNode design,List<Map<String,Object>> files) {
        if(!design.has("dimensionIds"))return;
        var dimensions=strings(design.path("dimensionIds"));
        check(design.path("dimensionIds").isArray() && new HashSet<>(dimensions).size()==dimensions.size()
                && strings(design.path("previewIds")).containsAll(dimensions),"请从本版设计预览中选择尺寸图");
        for(String id:dimensions)
            check(files.stream().anyMatch(f->id.equals(f.get("id")) && "DESIGN".equals(f.get("category"))
                    && f.get("mediaType").toString().startsWith("image/")),"尺寸图必须是已上传的正式设计图片");
    }

    static List<String> drawings(JsonNode design,String style) {
        var allowed=new HashSet<String>();
        for(JsonNode f:design.path("files"))
            if("DESIGN".equals(text(f,"category")) && (text(f,"styleId").isBlank() || style.equals(text(f,"styleId"))))
                allowed.add(text(f,"id"));
        return strings(design.path("previewIds")).stream().filter(allowed::contains).distinct().toList();
    }

    static List<String> dimensions(JsonNode design,String style) {
        var available=drawings(design,style);
        var ids=strings(design.path("dimensionIds"));
        // Existing designs did not label drawing roles. Only a real, applicable design preview can be used.
        if(!design.has("dimensionIds"))return available.stream().limit(1).toList();
        return ids.stream().filter(available::contains).distinct().toList();
    }
}
