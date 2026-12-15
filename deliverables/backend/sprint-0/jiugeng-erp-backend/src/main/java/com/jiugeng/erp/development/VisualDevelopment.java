package com.jiugeng.erp.development;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.jiugeng.erp.iam.*;
import com.jiugeng.erp.product.ProductLookup;
import com.jiugeng.erp.selection.CandidateApproved;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/** Visual development owns its records; confirmed designs and completed handovers are immutable snapshots. */
@Service @Profile("!mock") @Transactional
public class VisualDevelopment {
    final JdbcClient jdbc; final ObjectMapper json; final EmployeeDirectory employees;
    private final ProductLookup products; private final org.springframework.context.ApplicationEventPublisher events;
    public VisualDevelopment(JdbcClient jdbc,ObjectMapper json,EmployeeDirectory employees,ProductLookup products,org.springframework.context.ApplicationEventPublisher events) {
        this.jdbc=jdbc;this.json=json;this.employees=employees;this.products=products;this.events=events;
    }
    JdbcClient database(){return jdbc;}
    ObjectMapper mapper(){return json;}
    EmployeeDirectory directory(){return employees;}
    record Project(String id,String title,String ownerId,String state,String stage,long revision,ObjectNode document,String updatedAt) {}
    record Entry(String id,String kind,String state,int sequence,ObjectNode document,String createdAt) {}
    record Command(String requestId,long revision,String action,ObjectNode data) {}
    static void check(boolean ok,String message) { if(!ok)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
    static String text(JsonNode n,String key) { return n.path(key).asText("").trim(); }
    static String required(JsonNode n,String key,int max) {String s=text(n,key);check(!s.isBlank()&&s.length()<=max,"请填写有效的"+label(key));return s;}
    static String label(String key) {return Map.of("title","项目名称","name","名称","reason","原因","ownerId","负责人","supplier","供应商","receiverId","接收人","description","说明").getOrDefault(key,key);}
    static String uuid() {return UUID.randomUUID().toString();}
    static String hash(String s) {try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    ObjectNode decode(String value) {try{return (ObjectNode)json.readTree(value);}catch(Exception e){throw new IllegalStateException("开发资料无法读取",e);}}
    Project project(String id,boolean lock) {
        return jdbc.sql("SELECT * FROM development_project WHERE id=:id AND deleted_at IS NULL"+(lock?" FOR UPDATE":"")).param("id",id)
            .query((r,n)->new Project(r.getString("id"),r.getString("title"),r.getString("owner_id"),r.getString("state"),r.getString("stage"),r.getLong("revision"),decode(r.getString("document_json")),r.getTimestamp("updated_at").toInstant().toString())).optional()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.GONE,"项目不存在或属于已停用的旧版，请返回新品开发列表"));
    }
    List<Entry> records(String id,String kind) {
        return jdbc.sql("SELECT * FROM development_record WHERE project_id=:id AND (:kind='' OR kind=:kind) ORDER BY sequence_no DESC,created_at DESC,id")
            .param("id",id).param("kind",kind).query((r,n)->new Entry(r.getString("id"),r.getString("kind"),r.getString("state"),r.getInt("sequence_no"),decode(r.getString("document_json")),r.getTimestamp("created_at").toInstant().toString())).list();
    }
    Entry entry(String project,String id,String kind) {return records(project,kind).stream().filter(e->e.id().equals(id)).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"记录不存在"));}
    String insert(String project,String kind,String state,ObjectNode doc) {
        String id=uuid();int number=records(project,kind).stream().mapToInt(Entry::sequence).max().orElse(0)+1;
        jdbc.sql("INSERT INTO development_record(id,project_id,kind,state,sequence_no,document_json) VALUES(:id,:p,:k,:s,:n,:d)").param("id",id).param("p",project).param("k",kind).param("s",state).param("n",number).param("d",doc.toString()).update();return id;
    }
    void update(Entry e,String state,ObjectNode doc) {jdbc.sql("UPDATE development_record SET state=:s,document_json=:d WHERE id=:id").param("s",state).param("d",doc.toString()).param("id",e.id()).update();}
    void editable(Project p) {check(!Set.of("COMPLETED","TERMINATED","PAUSED").contains(p.state()),"当前项目只读，请先恢复开发或新建项目");}
    public Optional<String> projectForCandidate(String candidateId) {return jdbc.sql("SELECT id FROM development_project WHERE candidate_id=:id AND deleted_at IS NULL").param("id",candidateId).query(String.class).optional();}
    @EventListener
    public void approved(CandidateApproved event) {
        if(projectForCandidate(event.candidateId()).isPresent())return;
        ObjectNode d=json.createObjectNode().put("title",event.title()).put("ownerId",event.actor().userId()).put("market","US").put("goal",event.selectionReason()).put("sourceUrl",event.sourceUrl()).put("asin",event.asin());
        d.put("sourceSnapshot",Objects.requireNonNullElse(event.researchSnapshot(),""));d.put("category",Objects.requireNonNullElse(event.category(),""));
        JsonNode source=event.researchSnapshot()==null?json.createObjectNode():decode(event.researchSnapshot()).path("workspace");
        if(!text(source,"market").isBlank())d.put("market",text(source,"market"));
        if(!text(source,"sourceUrl").isBlank())d.put("sourceUrl",text(source,"sourceUrl"));
        if(!text(source,"conclusion").isBlank())d.put("goal",text(source,"conclusion").length()<=2000?text(source,"conclusion"):"");
        String id=create(d,uuid(),event.actor(),event.candidateId());
        ObjectNode document=project(id,false).document().deepCopy();
        // Copy editable development inputs; retain the complete candidate snapshot separately.
        ArrayNode specs=document.withArray("specifications"),requirements=document.withArray("requirements");
        for(JsonNode row:source.path("specs"))if(!text(row,"name").isBlank()&&!text(row,"target").isBlank()&&text(row,"name").length()<=120&&specs.size()<100)
            specs.addObject().put("id",uuid()).put("name",text(row,"name")).put("value",text(row,"target")+(text(row,"unit").isBlank()?"":" "+text(row,"unit")));
        for(JsonNode row:source.path("requirements"))if(!text(row,"standard").isBlank()&&text(row,"standard").length()<=120&&requirements.size()<100)
            requirements.addObject().put("id",uuid()).put("name",text(row,"standard")).put("required",text(row,"priority").equals("MUST"));
        document.put("sourceTransferNote","已带入规格 "+specs.size()+"/"+source.path("specs").size()+" 项、验收要求 "+requirements.size()+"/"+source.path("requirements").size()+" 项。超长、不完整或超出 100 项的明细保留在来源评估，请按需整理；完整开发方向见下方。");
        jdbc.sql("UPDATE development_project SET document_json=:d WHERE id=:id").param("d",document.toString()).param("id",id).update();
        events.publishEvent(new com.jiugeng.erp.selection.DevelopmentLinked(event.candidateId(),id));
    }
    String create(ObjectNode d,String request,AuthenticatedActor actor,String candidate) {
        check(request!=null&&request.matches("[a-fA-F0-9-]{36}"),"请求标识无效");
        jdbc.sql("SELECT id FROM product_development_create_lock WHERE id=1 FOR UPDATE").query(Integer.class).single();
        String fingerprint=hash("CREATE:"+d+":"+candidate);
        var prior=jdbc.sql("SELECT actor_id,project_id,fingerprint FROM development_command WHERE request_id=:r").param("r",request).query().listOfRows().stream().findFirst();
        if(prior.isPresent()){check(actor.userId().equals(prior.get().get("actor_id"))&&fingerprint.equals(prior.get().get("fingerprint")),"请求标识已用于其他操作");return (String)prior.get().get("project_id");}
        String title=required(d,"title",300),owner=required(d,"ownerId",64);check(employees.active(owner),"请选择有效负责人");
        if(!text(d,"endDate").isBlank())try{java.time.LocalDate.parse(text(d,"endDate"));}catch(java.time.DateTimeException ex){check(false,"计划完成日期无效");}String id=uuid();ObjectNode doc=json.createObjectNode();for(String key:List.of("goal","market","sourceUrl","asin","endDate","sourceSnapshot","category"))doc.put(key,text(d,key));
        if(candidate!=null)doc.put("sourceCandidateId",candidate);doc.putArray("styles").addObject().put("id",uuid()).put("name","默认款");doc.putArray("requirements");doc.putArray("specifications");
        jdbc.sql("INSERT INTO development_project(id,candidate_id,title,owner_id,state,stage,revision,document_json) VALUES(:id,:c,:t,:o,'DRAFT','DESIGN',1,:d)").param("id",id).param("c",candidate).param("t",title).param("o",owner).param("d",doc.toString()).update();
        remember(request,actor,id,fingerprint);history(id,"创建项目",actor,title);return id;
    }
    void remember(String request,AuthenticatedActor actor,String id,String fingerprint) {jdbc.sql("INSERT INTO development_command(request_id,actor_id,project_id,fingerprint) VALUES(:r,:a,:p,:f)").param("r",request).param("a",actor.userId()).param("p",id).param("f",fingerprint).update();}
    void history(String project,String action,AuthenticatedActor actor,String detail) {insert(project,"HISTORY","RECORDED",json.createObjectNode().put("action",action).put("actorId",actor.userId()).put("actor",actor.displayName()).put("detail",detail));}
    Map<String,Object> detail(String id) {
        Project p=project(id,false);return Map.of("project",p,"owner",employees.name(p.ownerId()),"records",records(id,""),"files",files(id),"readiness",readiness(p));
    }
    List<Map<String,Object>> files(String id) {return jdbc.sql("SELECT * FROM development_file WHERE project_id=:id AND state='READY' ORDER BY sort_order,created_at,id").param("id",id).query((r,n)->{Map<String,Object> row=new LinkedHashMap<>();for(String key:List.of("id","name","category","sha256"))row.put(key,r.getString(key));row.put("styleId",r.getString("style_id"));row.put("mediaType",r.getString("media_type"));row.put("sizeBytes",r.getLong("size_bytes"));row.put("previewId",r.getString("preview_id"));row.put("sortOrder",r.getInt("sort_order"));return row;}).list();}

    Map<String,Object> list(String q,String state,String owner,String market,String stage,String sort,int page,int size) {
        check(page>=0&&page<=100000&&Set.of(10,20,50,100).contains(size),"分页参数无效");
        String from=" FROM development_project WHERE deleted_at IS NULL AND (LOWER(title) LIKE :q) AND (:state='' OR state=:state OR (:state='PENDING' AND EXISTS(SELECT 1 FROM development_record r WHERE r.project_id=development_project.id AND ((r.kind='DESIGN' AND r.state='PENDING') OR (r.kind='SAMPLE' AND r.state='RECEIVED'))))) AND (:owner='' OR owner_id=:owner) AND (:stage='' OR stage=:stage) AND (:market='' OR document_json LIKE :marketPattern)";
        Map<String,Object> params=Map.of("q","%"+q.toLowerCase(Locale.ROOT).replace("%","\\%").replace("_","\\_")+"%","state",state,"owner",owner,"stage",stage,"market",market,"marketPattern","%\"market\":\""+market+"\"%","size",size,"offset",(long)page*size);
        var items=jdbc.sql("SELECT id"+from+(sort.equals("due")?" ORDER BY CASE WHEN document_json LIKE '%\"endDate\":\"____-__-__\"%' THEN SUBSTRING(document_json,LOCATE('\"endDate\":\"',document_json)+11,10) ELSE '9999-12-31' END,id LIMIT :size OFFSET :offset":" ORDER BY updated_at DESC,id LIMIT :size OFFSET :offset")).params(params).query(String.class).list().stream().map(id->{var p=project(id,false);return Map.of("project",p,"owner",employees.name(p.ownerId()),"fileCount",jdbc.sql("SELECT COUNT(*) FROM development_file WHERE project_id=:id AND state='READY'").param("id",id).query(Long.class).single(),"nextAction",next(p));}).toList();
        return Map.of("items",items,"total",jdbc.sql("SELECT COUNT(*)"+from).params(params).query(Long.class).single());
    }
    String next(Project p) {return switch(p.state()){case "DRAFT"->"完善资料并开始开发";case "PAUSED"->"等待恢复开发";case "TERMINATED"->"项目已终止";case "COMPLETED"->"查看交接包";default->switch(p.stage()){case "SAMPLE"->"登记样品并验收";case "HANDOVER"->"完善产品关联与交接";default->"完善并确认设计方案";};};}
    ObjectNode saveFields(Project p,ObjectNode input) {
        ObjectNode d=p.document().deepCopy();for(String key:List.of("goal","market","category","endDate","sourceUrl","asin","coverId")){if(input.has(key)){check(input.path(key).asText().length()<=2000,"内容过长");d.set(key,input.get(key));}}
        for(String key:List.of("styles","requirements","specifications"))if(input.has(key)){check(input.path(key).isArray()&&input.path(key).size()<=100,"明细最多100项");d.set(key,input.get(key));}
        if(!text(d,"endDate").isBlank())try{java.time.LocalDate.parse(text(d,"endDate"));}catch(java.time.DateTimeException e){check(false,"计划完成日期无效");}
        Set<String> ids=new HashSet<>();for(JsonNode s:d.path("styles")){check(ids.add(required(s,"id",36)),"款式标识重复");required(s,"name",120);}check(!ids.isEmpty(),"至少保留一个款式");
        if(records(p.id(),"DESIGN").stream().anyMatch(e->Set.of("CONFIRMED","HISTORICAL","PENDING").contains(e.state())))check(d.path("styles").equals(p.document().path("styles"))&&d.path("requirements").equals(p.document().path("requirements"))&&d.path("specifications").equals(p.document().path("specifications")),"已确认方案的款式和要求请在新设计版本中修改");
        if(!text(d,"coverId").isBlank())assertFiles(p.id(),List.of(text(d,"coverId")),true);
        return d;
    }
    void assertFiles(String project,List<String> ids,boolean images) {for(String id:ids){var file=jdbc.sql("SELECT media_type FROM development_file WHERE id=:id AND project_id=:p AND state='READY'").param("id",id).param("p",project).query(String.class).optional();check(file.isPresent()&&(!images||file.get().startsWith("image/")),"请使用本项目已上传完成的"+(images?"图片":"文件"));}}
    static List<String> strings(JsonNode n) {if(!n.isArray())return List.of();List<String> ids=new ArrayList<>();n.forEach(v->ids.add(v.asText()));return ids;}
    Entry current(String id) {return records(id,"DESIGN").stream().filter(e->e.state().equals("CONFIRMED")).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"请先确认设计方案"));}
    List<String> readiness(Project p) {
        List<String> issues=new ArrayList<>();var designs=records(p.id(),"DESIGN");var current=designs.stream().filter(e->e.state().equals("CONFIRMED")).findFirst();
        if(current.isEmpty()){issues.add("尚未确认设计方案");return issues;}if(designs.stream().anyMatch(e->Set.of("DRAFT","PENDING").contains(e.state())))issues.add("仍有未完成的设计版本");
        for(JsonNode style:current.get().document().path("styles")){
            boolean pass=records(p.id(),"SAMPLE").stream().filter(s->s.state().equals("REVIEWED")&&text(s.document(),"designId").equals(current.get().id())).anyMatch(s->{for(JsonNode result:s.document().path("results"))if(text(result,"styleId").equals(text(style,"id"))&&text(result,"conclusion").equals("PASS")&&p.document().path("finalSamples").path(text(style,"id")).asText().equals(s.id()))return true;return false;});
            boolean waived=records(p.id(),"EXEMPTION").stream().anyMatch(e->text(e.document(),"designId").equals(current.get().id())&&strings(e.document().path("styleIds")).contains(text(style,"id")));
            if(!pass&&!waived)issues.add(text(style,"name")+"：尚未选定合格样品或批准免打样");
        }
        for(Entry e:records(p.id(),"ANNOTATION"))if(e.document().path("required").asBoolean()&&!e.state().equals("RESOLVED"))issues.add("待解决："+text(e.document(),"description"));
        return issues;
    }
    Map<String,Object> command(String id,Command command,AuthenticatedActor actor,boolean reviewer) {
        // Lock even deleted rows so a lost DELETE response can be retried safely.
        jdbc.sql("SELECT id FROM development_project WHERE id=:id FOR UPDATE").param("id",id).query(String.class).optional()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.GONE,"项目不存在，请返回新品开发列表"));
        check(command.requestId()!=null&&command.requestId().matches("[a-fA-F0-9-]{36}"),"请求标识无效");
        ObjectNode data=command.data()==null?json.createObjectNode():command.data();check(data.toString().length()<=500000,"内容过多，请分步保存");
        String fingerprint=hash(id+":"+command.revision()+":"+command.action()+":"+data);
        var previous=jdbc.sql("SELECT actor_id,fingerprint FROM development_command WHERE request_id=:id").param("id",command.requestId()).query().listOfRows().stream().findFirst();
        if(previous.isPresent()){check(actor.userId().equals(previous.get().get("actor_id"))&&fingerprint.equals(previous.get().get("fingerprint")),"请求标识已用于其他操作");return "DELETE".equals(command.action())?Map.of("deleted",true):detail(id);}
        Project p=project(id,false);
        if(p.revision()!=command.revision())throw new ResponseStatusException(HttpStatus.CONFLICT,"资料已被更新，请保留当前输入并刷新核对后再保存");
        check(command.action()!=null,"操作不能为空");String action=command.action(),state=p.state(),stage=p.stage(),title=p.title(),owner=p.ownerId(),description="";ObjectNode doc=p.document().deepCopy();
        if(Set.of("CONFIRM_DESIGN","REVIEW_SAMPLE","EXEMPT_SAMPLE","COMPLETE").contains(action))if(!reviewer)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"需要开发审核与验收权限");
        if(!Set.of("RESUME","DELETE").contains(action))editable(p);
        switch(action) {
            case "SAVE_PROJECT" -> {title=required(data,"title",300);owner=required(data,"ownerId",64);check(employees.active(owner),"负责人不可用");doc=saveFields(p,data);description="更新项目资料";if(title.equals(p.title())&&owner.equals(p.ownerId())&&doc.equals(p.document())){remember(command.requestId(),actor,id,fingerprint);return detail(id);}}
            case "START" -> {check(state.equals("DRAFT"),"项目已开始");state="ACTIVE";description="开始开发";}
            case "PAUSE","TERMINATE" -> {description=required(data,"reason",1000);doc.put("resumeState",state);state=action.equals("PAUSE")?"PAUSED":"TERMINATED";}
            case "RESUME" -> {check(state.equals("PAUSED"),"只有暂停项目可以恢复");state=text(doc,"resumeState").equals("DRAFT")?"DRAFT":"ACTIVE";doc.remove("resumeState");description="恢复开发";}
            case "DELETE" -> {var candidate=jdbc.sql("SELECT candidate_id FROM development_project WHERE id=:id").param("id",id).query(String.class).optional();candidate.ifPresent(c->events.publishEvent(new com.jiugeng.erp.selection.DevelopmentLinked(c,null)));jdbc.sql("UPDATE development_project SET candidate_id=NULL,deleted_at=CURRENT_TIMESTAMP,updated_at=CURRENT_TIMESTAMP,revision=revision+1 WHERE id=:id").param("id",id).update();remember(command.requestId(),actor,id,fingerprint);history(id,"删除项目",actor,p.title());return Map.of("deleted",true);}
            case "SAVE_DESIGN" -> {
                var drafts=records(id,"DESIGN").stream().filter(e->Set.of("DRAFT","PENDING").contains(e.state())).toList();check(drafts.size()<=1,"存在多个未完成方案，请联系管理员");
                ObjectNode design=data.deepCopy();design.remove("id");if(!design.has("styles"))design.set("styles",doc.path("styles"));if(!design.has("requirements"))design.set("requirements",doc.path("requirements"));if(!design.has("specifications"))design.set("specifications",doc.path("specifications"));
                assertFiles(id,strings(design.path("previewIds")),true);assertFiles(id,strings(design.path("sourceIds")),false);
                if(drafts.isEmpty())insert(id,"DESIGN","DRAFT",design);else{check(drafts.get(0).state().equals("DRAFT"),"请先撤回待确认方案");if(drafts.get(0).document().equals(design)){remember(command.requestId(),actor,id,fingerprint);return detail(id);}update(drafts.get(0),"DRAFT",design);}description="保存设计草稿";stage="DESIGN";
            }
            case "SUBMIT_DESIGN","WITHDRAW_DESIGN","CONFIRM_DESIGN" -> {
                Entry e=entry(id,required(data,"id",36),"DESIGN");ObjectNode design=e.document().deepCopy();
                if(action.equals("WITHDRAW_DESIGN")){check(e.state().equals("PENDING"),"当前方案不可撤回");update(e,"DRAFT",design);description="撤回设计确认";}
                else {
                    check(e.state().equals(action.equals("CONFIRM_DESIGN")?"PENDING":"DRAFT"),"方案状态已变化");check(!strings(design.path("previewIds")).isEmpty(),"请添加设计预览图");assertFiles(id,strings(design.path("previewIds")),true);
                    check(!strings(design.path("sourceIds")).isEmpty()||!text(design,"noSourceReason").isBlank(),"请添加设计源稿，或说明无需源稿的原因");assertFiles(id,strings(design.path("sourceIds")),false);
                    check(design.path("requirements").isArray()&&!design.path("requirements").isEmpty(),"请填写至少一项验收要求");Set<String> requirementIds=new HashSet<>();for(JsonNode r:design.path("requirements")){check(requirementIds.add(required(r,"id",36)),"验收要求重复");required(r,"name",120);}for(String source:strings(design.path("sourceIds"))){var sourceFile=files(id).stream().filter(f->source.equals(f.get("id"))).findFirst().orElseThrow();check(!sourceFile.get("mediaType").equals("application/octet-stream")||!Objects.toString(sourceFile.get("previewId"),"").isBlank(),"设计源稿需要关联图片或PDF预览");}check(design.path("styles").isArray()&&!design.path("styles").isEmpty(),"至少一个开发款式");Set<String> styleIds=new HashSet<>();for(JsonNode s:design.path("styles")){check(styleIds.add(required(s,"id",36)),"款式重复");required(s,"name",120);}
                    if(action.equals("CONFIRM_DESIGN")){check(records(id,"ANNOTATION").stream().noneMatch(a->a.document().path("required").asBoolean()&&!a.state().equals("RESOLVED")),"请先处理必需解决的图片标注");for(Entry old:records(id,"DESIGN"))if(old.state().equals("CONFIRMED"))update(old,"HISTORICAL",old.document());design.put("confirmedBy",actor.displayName()).put("confirmedAt",Instant.now().toString());design.set("files",json.valueToTree(files(id).stream().filter(f->strings(design.path("previewIds")).contains(f.get("id"))||strings(design.path("sourceIds")).contains(f.get("id"))).toList()));update(e,"CONFIRMED",design);doc.set("styles",design.path("styles"));doc.set("requirements",design.path("requirements"));doc.set("specifications",design.path("specifications"));doc.set("finalSamples",json.createObjectNode());stage="SAMPLE";state="ACTIVE";description="确认设计版本 V"+e.sequence();}
                    else{update(e,"PENDING",design);description="提交设计确认";}
                }
            }
            case "SAVE_SAMPLE" -> {
                Entry design=current(id);ObjectNode sample=data.deepCopy();String sampleId=text(data,"id");sample.remove("id");sample.put("designId",design.id());required(sample,"supplier",200);if(!text(sample,"reuseFrom").isBlank()){Entry sourceSample=entry(id,text(sample,"reuseFrom"),"SAMPLE");check(sourceSample.state().equals("REVIEWED"),"只能复核已有验收记录");required(sample,"reason",2000);}check(sample.path("results").isArray()&&sample.path("results").size()>0&&sample.path("results").size()<=100,"请登记至少一个款式的样品");for(String date:List.of("sentDate","receivedDate"))if(!text(sample,date).isBlank())try{java.time.LocalDate.parse(text(sample,date));}catch(java.time.DateTimeException ex){check(false,"样品日期无效");}String target=text(sample,"status");check(Set.of("PENDING","SENT","RECEIVED").contains(target),"打样状态无效");check(!target.equals("RECEIVED")||!text(sample,"receivedDate").isBlank(),"请填写收到样品日期");
                Set<String> sampleStyles=new HashSet<>();for(JsonNode r:sample.path("results")) {check(sampleStyles.add(text(r,"styleId")),"样品款式重复");check(design.document().path("styles").findValuesAsText("id").contains(text(r,"styleId")),"样品款式不属于当前方案");assertFiles(id,strings(r.path("photoIds")),true);}
                if(sampleId.isBlank())insert(id,"SAMPLE",target,sample);else{Entry e=entry(id,sampleId,"SAMPLE");check(!e.state().equals("REVIEWED"),"已验收记录不可覆盖，请登记新一轮打样");if(e.document().equals(sample)&&e.state().equals(target)){remember(command.requestId(),actor,id,fingerprint);return detail(id);}check(text(e.document(),"designId").equals(design.id()),"该样品对应旧方案，请登记新一轮打样");update(e,target,sample);}description="保存打样记录";
            }
            case "REVIEW_SAMPLE" -> {
                Entry e=entry(id,required(data,"id",36),"SAMPLE");check(e.state().equals("RECEIVED"),"请先登记收到样品");ObjectNode sample=e.document().deepCopy();JsonNode results=data.path("results");check(results.isArray()&&!results.isEmpty(),"请逐款验收");Entry design=entry(id,text(sample,"designId"),"DESIGN");check(design.id().equals(current(id).id()),"方案已更新，请复核样品并建立新验收记录");Set<String> seen=new HashSet<>();
                for(JsonNode r:results){String style=required(r,"styleId",36);check(seen.add(style)&&design.document().path("styles").findValuesAsText("id").contains(style),"验收款式无效或重复");check(Set.of("PASS","FIX","FAIL").contains(text(r,"conclusion")),"请选择验收结论");check(!strings(r.path("photoIds")).isEmpty(),"每个款式需要样品实拍图");assertFiles(id,strings(r.path("photoIds")),true);check(!text(r,"evidence").isBlank(),"请填写要求核对结果");Set<String> checked=new HashSet<>();for(JsonNode c:r.path("checks")){check(checked.add(required(c,"requirementId",36)),"核对项重复");check(Set.of("PASS","FAIL").contains(text(c,"result")),"请逐项核对验收要求");check(!text(r,"conclusion").equals("PASS")||text(c,"result").equals("PASS"),"有不符合要求的项目，不能判定合格");}check(checked.equals(new HashSet<>(design.document().path("requirements").findValuesAsText("id"))),"请核对本方案的全部验收要求");if(!text(r,"conclusion").equals("PASS"))required(r,"reason",2000);check(!r.path("final").asBoolean()||text(r,"conclusion").equals("PASS"),"仅合格样品可以选为最终样品");}
                ObjectNode finals=doc.path("finalSamples").isObject()?(ObjectNode)doc.path("finalSamples"):json.createObjectNode();check(seen.equals(new HashSet<>(sample.path("results").findValuesAsText("styleId"))),"请验收本轮全部款式，不能增减已登记款式");for(JsonNode r:results)if(r.path("final").asBoolean())finals.put(text(r,"styleId"),e.id());doc.set("finalSamples",finals);sample.set("results",results);sample.put("reviewer",actor.displayName()).put("reviewedAt",Instant.now().toString());update(e,"REVIEWED",sample);description="完成第"+e.sequence()+"轮样品验收";stage="SAMPLE";
            }
            case "EXEMPT_SAMPLE" -> {Entry d=current(id);required(data,"reason",2000);check(!strings(data.path("evidenceIds")).isEmpty(),"请附替代验收证据");assertFiles(id,strings(data.path("evidenceIds")),false);check(!strings(data.path("styleIds")).isEmpty()&&d.document().path("styles").findValuesAsText("id").containsAll(strings(data.path("styleIds"))),"请选择当前方案款式");ObjectNode exemption=data.deepCopy().put("designId",d.id()).put("reviewer",actor.displayName());insert(id,"EXEMPTION","APPROVED",exemption);description="批准免打样："+text(data,"reason");}
            case "ANNOTATE" -> {assertFiles(id,List.of(required(data,"fileId",36)),true);check(data.path("x").isNumber()&&data.path("y").isNumber()&&data.path("x").asDouble()>=0&&data.path("x").asDouble()<=1&&data.path("y").asDouble()>=0&&data.path("y").asDouble()<=1,"标注位置无效");required(data,"description",2000);check(employees.active(required(data,"ownerId",64)),"请选择处理人");insert(id,"ANNOTATION","OPEN",data);description="添加图片标注";}
            case "RESOLVE_ANNOTATION" -> {Entry e=entry(id,required(data,"id",36),"ANNOTATION");check(e.state().equals("OPEN"),"该标注已处理，原处理结论不可覆盖");required(data,"reply",2000);assertFiles(id,strings(data.path("photoIds")),true);ObjectNode note=e.document().deepCopy().put("reply",text(data,"reply")).put("resolvedBy",actor.displayName());note.set("replyPhotoIds",data.path("photoIds"));update(e,"RESOLVED",note);description="处理图片标注";}
            case "COMPLETE" -> {
                check(state.equals("ACTIVE"),"请先开始开发");List<String> issues=readiness(p);check(issues.isEmpty(),String.join("；",issues));check(employees.active(required(data,"receiverId",64)),"请选择有效接收人");
                String productId=required(data,"productId",36);var product=products.findById(productId);check(product.isPresent()&&product.get().active(),"请选择启用的产品");JsonNode mappings=data.path("mappings");ArrayNode namedMappings=json.createArrayNode();Set<String> mapped=new HashSet<>(),skuIds=new HashSet<>();for(JsonNode row:mappings){String sku=required(row,"skuId",36);var found=products.findSku(productId,sku);check(found.isPresent()&&found.get().active()&&skuIds.add(sku),"SKU 不属于此产品、已停用或重复关联");String mappedStyle=required(row,"styleId",36);check(mapped.add(mappedStyle),"款式重复关联");String styleName="";for(JsonNode style:current(id).document().path("styles"))if(text(style,"id").equals(mappedStyle))styleName=text(style,"name");namedMappings.addObject().put("styleId",mappedStyle).put("styleName",styleName).put("skuId",sku).put("skuCode",found.get().skuCode()).put("skuName",found.get().name());}check(mapped.equals(new HashSet<>(current(id).document().path("styles").findValuesAsText("id"))),"请为每个开发款式关联对应 SKU");
                ObjectNode snapshot=json.createObjectNode();snapshot.set("project",json.valueToTree(p));snapshot.set("records",json.valueToTree(records(id,"")));snapshot.set("files",json.valueToTree(files(id)));snapshot.set("handover",data);snapshot.set("skuMappings",namedMappings);snapshot.put("confirmedBy",actor.displayName()).put("completedAt",Instant.now().toString()).put("productName",product.get().name()).put("receiver",employees.name(text(data,"receiverId")));
                insert(id,"HANDOVER","CONFIRMED",snapshot);state="COMPLETED";stage="HANDOVER";description="完成定型交接";
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"不支持的操作");
        }
        if(state.equals("ACTIVE")&&stage.equals("SAMPLE")&&readiness(new Project(id,title,owner,state,stage,p.revision(),doc,p.updatedAt())).isEmpty())stage="HANDOVER";
        jdbc.sql("UPDATE development_project SET title=:t,owner_id=:o,state=:s,stage=:stage,document_json=:d,revision=revision+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id").param("t",title).param("o",owner).param("s",state).param("stage",stage).param("d",doc.toString()).param("id",id).update();remember(command.requestId(),actor,id,fingerprint);history(id,description,actor,text(data,"reason"));return detail(id);
    }
}
