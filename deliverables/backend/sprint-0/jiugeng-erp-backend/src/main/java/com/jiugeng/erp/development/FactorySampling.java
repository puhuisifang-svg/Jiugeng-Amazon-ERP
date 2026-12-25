package com.jiugeng.erp.development;

import static com.jiugeng.erp.development.VisualDevelopment.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Runs inside the same locked, idempotent project command as design and acceptance. */
final class FactorySampling {
    private FactorySampling() {}
    private static String today() {return LocalDate.now(ZoneId.of("Asia/Shanghai")).toString();}

    static boolean order(Entry e) {return e.document().path("factoryOrder").asBoolean(false);}

    static String issue(VisualDevelopment work, Project project, ObjectNode doc, ObjectNode input, AuthenticatedActor actor) {
        Entry design = work.current(project.id());
        check(design.id().equals(text(input,"designId")), "设计版本已变化，请重新核对");
        return issueVersion(work,project,doc,input,actor,design);
    }

    static String reissue(VisualDevelopment work,Project p,ObjectNode doc,Entry sample,Entry design,
                          JsonNode result,AuthenticatedActor actor) {
        check(order(sample)&&"FIX".equals(text(result,"conclusion")),"只有待修改的工厂样品可以直接退回重打");
        String style=text(sample.document(),"styleId");
        check(style.equals(text(result,"styleId")) && StyleDesigns.applies(doc,style,design),"退回款式或图纸已变更");
        ObjectNode input=work.json.createObjectNode().put("workNote",required(result,"reason",2000));
        input.putArray("styleIds").add(style);
        return issueVersion(work,p,doc,input,actor,design);
    }

    private static String issueVersion(VisualDevelopment work,Project project,ObjectNode doc,ObjectNode input,
                                       AuthenticatedActor actor,Entry design) {
        String id = project.id();
        check("ACTIVE".equals(project.state()), "仅开发中的项目可以下发打样");
        List<String> ids = strings(input.path("styleIds"));
        check(!ids.isEmpty() && ids.size() <= 100 && new HashSet<>(ids).size() == ids.size(), "请选择不重复的款式");
        String memo = text(input,"workNote");
        check(memo.length()<=2000, "本轮说明最多 2000 字");
        var records = work.records(id,"SAMPLE");
        var source = design.document();
        var notes = work.records(id,"ANNOTATION");
        Map<String,String> styles = new LinkedHashMap<>();
        for(JsonNode style:source.path("styles"))styles.put(text(style,"id"),text(style,"name"));
        var archived = new HashSet<>(work.jdbc.sql("SELECT style_id FROM development_style_handover WHERE project_id=:id")
                .param("id",id).query(String.class).list());
        List<String> names = new ArrayList<>();
        for(String style:ids) {
            check(styles.containsKey(style), "下发款式不属于确认版图纸");
            check(!archived.contains(style), "已交接款式不可重复下发");
            check(text(doc.path("finalSamples"),style).isBlank(), "已定样的款式不能再下发");
            List<Entry> history=records.stream().filter(FactorySampling::order)
                    .filter(e->style.equals(text(e.document(),"styleId"))).toList();
            for(Entry prior:history) {
                if(!Set.of("SENT","RECEIVED").contains(prior.state()))continue;
                check(!design.id().equals(text(prior.document(),"designId")), "此款已有进行中或待验收的打样单");
                check(input.path("replaceEarlier").asBoolean(), "请先确认替换此款未完成的旧版打样单");
                work.update(prior,"SUPERSEDED",prior.document().deepCopy().put("status","SUPERSEDED"));
                for(Entry note:notes)if("OPEN".equals(note.state()) && prior.id().equals(text(note.document(),"sampleId")))
                    work.update(note,"SUPERSEDED",note.document().deepCopy().put("replacedByDesignId",design.id()));
            }
            int round=history.stream().mapToInt(x->x.document().path("round").asInt()).max().orElse(0)+1;
            List<String> previews=StyleDesigns.drawings(source,style);
            check(!StyleDesigns.dimensions(source,style).isEmpty(),styles.get(style)+" 缺少适用的确认尺寸图");
            ObjectNode data=work.json.createObjectNode().put("factoryOrder",true).put("styleId",style)
                    .put("styleName",styles.get(style)).put("round",round).put("supplier","本厂")
                    .put("designId",design.id()).put("designVersion",design.sequence()).put("status","SENT")
                    .put("sentDate",today()).put("workNote",memo).put("issuedBy",actor.displayName());
            data.set("previewIds",work.json.valueToTree(previews));
            data.putArray("results").addObject().put("styleId",style).putArray("photoIds");
            work.insert(id,"SAMPLE","SENT",data);
            StyleDesigns.pin(doc,style,design.id());
            names.add(styles.get(style));
        }
        return "下发图纸 V"+design.sequence()+" · "+String.join("、",names);
    }

    static String handle(VisualDevelopment work, Project project, String action, ObjectNode input, AuthenticatedActor actor) {
        String id=project.id();
        check("ACTIVE".equals(project.state()),"项目未处于开发中");
        Entry sample=work.entry(id,required(input,"sampleId",36),"SAMPLE");
        check(order(sample)&&"SENT".equals(sample.state()),"打样单已变更，请刷新核对");
        ObjectNode data=sample.document().deepCopy();
        check(StyleDesigns.forStyle(work,project,text(data,"styleId")).id().equals(text(data,"designId")),
                "本款图纸已更新，请打开新下发的打样单");
        String style=text(data,"styleId"),name=text(data,"styleName");
        String label=name+" · 第"+data.path("round").asInt()+"轮";
        List<Entry> notes=work.records(id,"ANNOTATION").stream()
                .filter(a->sample.id().equals(text(a.document(),"sampleId"))).toList();
        boolean waiting=notes.stream().anyMatch(a->"OPEN".equals(a.state()));
        boolean pending=notes.stream().anyMatch(a->"RESOLVED".equals(a.state())&&text(a.document(),"acknowledgedAt").isBlank());
        if("ACK_SAMPLE_REPLY".equals(action)){
            Entry note=work.entry(id,required(input,"id",36),"ANNOTATION");
            check(notes.stream().anyMatch(x->x.id().equals(note.id()))&&"RESOLVED".equals(note.state())&&text(note.document(),"acknowledgedAt").isBlank(),"答复已处理或不属于当前打样单");
            work.update(note,"RESOLVED",note.document().deepCopy().put("acknowledgedAt", Instant.now().toString()).put("acknowledgedBy",actor.displayName()));
            return label+" · 工厂确认答复";
        }
        check(!waiting,"请等待设计答复");
        if("SAMPLE_QUESTION".equals(action)){
            String file=required(input,"fileId",36);
            check(strings(data.path("previewIds")).contains(file),"请在本轮下发的图纸上提问");
            check(input.path("x").isNumber()&&input.path("y").isNumber()&&input.path("x").asDouble()>=0&&input.path("x").asDouble()<=1&&input.path("y").asDouble()>=0&&input.path("y").asDouble()<=1,"请在图纸上标记问题位置");
            ObjectNode note=work.json.createObjectNode().put("fileId",file).put("x",input.path("x").asDouble()).put("y",input.path("y").asDouble())
                    .put("sampleId",sample.id()).put("designId",text(data,"designId")).put("styleId",style)
                    .put("required",true).put("ownerId",project.ownerId()).put("askedBy",actor.displayName())
                    .put("description",required(input,"description",2000));
            List<String> pictures=photos(work,id,style,input);
            note.set("photoIds",work.json.valueToTree(pictures));
            work.insert(id,"ANNOTATION","OPEN",note);
            return label+" · 图纸问题待答复";
        }
        check(!pending,"请先确认设计答复");
        if("START_SAMPLE".equals(action)){
            check(text(data,"startedAt").isBlank(),"打样已开始");
            data.put("startedAt",Instant.now().toString()).put("startedBy",actor.displayName());
            work.update(sample,"SENT",data);
            return label+" · 开始制作";
        }
        check("RETURN_SAMPLE".equals(action)&&!text(data,"startedAt").isBlank(),"请先开始制作");
        List<String> pictures=photos(work,id,style,input);
        check(!pictures.isEmpty(),"请先上传本轮样品实拍");
        data.put("status","RECEIVED").put("receivedDate",today()).put("returnedBy",actor.displayName());
        ((ObjectNode)data.path("results").get(0)).set("photoIds",work.json.valueToTree(pictures));
        work.update(sample,"RECEIVED",data);
        return label+" · 已回传样品实拍";
    }

    static void reply(VisualDevelopment work,Project p,ObjectNode doc,ObjectNode input,AuthenticatedActor actor,boolean reviewer){
        String id=p.id();
        Entry ticket=work.entry(id,required(input,"id",36),"ANNOTATION");
        check("OPEN".equals(ticket.state()),"该标注已处理，原处理结论不可覆盖");
        String answer=required(input,"reply",2000);
        var photos=strings(input.path("photoIds"));
        work.assertFiles(id,photos,true);
        ObjectNode note=ticket.document().deepCopy().put("reply",answer).put("resolvedBy",actor.displayName());
        note.set("replyPhotoIds",work.json.valueToTree(photos));
        boolean revise=input.path("reviseInstruction").asBoolean();
        if(note.hasNonNull("sampleId")){
            Entry sample=work.entry(id,text(note,"sampleId"),"SAMPLE");
            check(order(sample)&&"SENT".equals(sample.state()),"打样单已变更，请刷新核对");
            String style=text(sample.document(),"styleId");
            var version=StyleDesigns.forStyle(work,p,style);
            check(version.id().equals(text(sample.document(),"designId")),"本款图纸已更新，请刷新");
            if(!photos.isEmpty())for(String photo:photos){
                var file=work.files(id).stream().filter(x->photo.equals(x.get("id"))).findFirst().orElseThrow();
                String owner=Objects.toString(file.get("styleId"),"");
                check(!"REFERENCE".equals(file.get("category")) && (owner.isBlank()||owner.equals(style)),"请使用本款或通用的正式图片答复");
            }
            if(revise){
                if(!reviewer)throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.FORBIDDEN,"发布新版制作说明需要开发审核权限");
                // A shop-floor correction forks the issued version. It is never a new public template.
                ObjectNode revised=version.document().deepCopy().put("parentDesignId",version.id())
                        .put("instructionForStyle",style).put("confirmedBy",actor.displayName()).put("confirmedAt",Instant.now().toString());
                String description=(text(revised,"description")+"\n"+answer).strip();
                check(description.length()<=20000,"制作说明已过长，请整理后重新下发");
                revised.put("description",description);
                String newId=work.insert(id,"DESIGN","HISTORICAL",revised);
                int sequence=work.entry(id,newId,"DESIGN").sequence();
                StyleDesigns.pin(doc,style,newId);
                String memo=(text(sample.document(),"workNote")+"\n"+answer).strip();
                work.update(sample,"SENT",sample.document().deepCopy().put("designId",newId)
                        .put("designVersion",sequence).put("workNote",memo));
                note.put("revisedDesignId",newId).put("revisedDesignVersion",sequence);
            }
        }else check(!revise,"只有工厂打样工单可同步修改本款制作说明");
        work.update(ticket,"RESOLVED",note);
    }

    private static List<String> photos(VisualDevelopment work,String project,String style,ObjectNode input){
        List<String> ids=strings(input.path("photoIds"));
        check(ids.size()<=20&&ids.size()==new HashSet<>(ids).size(),"每次最多 20 张不同照片");
        for(String file:ids){
            long matches=work.jdbc.sql("SELECT COUNT(*) FROM development_file WHERE project_id=:p AND id=:id AND state='READY' AND category='SAMPLE' AND style_id=:s AND media_type LIKE 'image/%'")
                    .param("p",project).param("id",file).param("s",style).query(Long.class).single();
            check(matches==1,"请选择本项目当前款式的已上传实拍");
        }
        return ids;
    }
}
