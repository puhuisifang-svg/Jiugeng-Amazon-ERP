package com.jiugeng.erp.development;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.jiugeng.erp.iam.*;
import com.jiugeng.erp.product.ProductLookup;
import com.jiugeng.erp.selection.CandidateApproved;
import com.jiugeng.erp.selection.CandidateDraftRequested;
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
        importCandidate(new CandidateDraftRequested(event.candidateId(),event.asin(),event.title(),event.category(),
            event.sourceUrl(),event.selectionReason(),event.actor(),event.researchSnapshot()),false);
    }
    @EventListener
    public void quickDraft(CandidateDraftRequested event) { importCandidate(event,true); }

    private void importCandidate(CandidateDraftRequested event,boolean quick) {
        if(projectForCandidate(event.candidateId()).isPresent())return;
        ObjectNode d=json.createObjectNode().put("title",event.title()).put("ownerId",event.actor().userId()).put("market","US").put("goal",event.selectionReason()).put("sourceUrl",event.sourceUrl()).put("asin",event.asin());
        d.put("sourceSnapshot",Objects.requireNonNullElse(event.researchSnapshot(),""));d.put("category",Objects.requireNonNullElse(event.category(),""));
        JsonNode source=event.researchSnapshot()==null?json.createObjectNode():decode(event.researchSnapshot()).path("workspace");
        if(!text(source,"market").isBlank())d.put("market",text(source,"market"));
        if(!text(source,"sourceUrl").isBlank())d.put("sourceUrl",text(source,"sourceUrl"));
        if(!text(source,"conclusion").isBlank())d.put("goal",text(source,"conclusion").length()<=2000?text(source,"conclusion"):"");
        var snapshot=decode(text(d,"sourceSnapshot").isEmpty()?"{}":text(d,"sourceSnapshot"));
        CandidateIntake.configure(d,snapshot.path("transfer"));
        if(quick)d.put("goal",text(snapshot,"quickDirection"));
        String id=create(d,uuid(),event.actor(),event.candidateId());
        ObjectNode document=project(id,false).document().deepCopy();
        CandidateIntake.draft(document,snapshot);
        document.set("analysisOrigins",AnalysisOrigins.inherited(this,document));
        if(quick)document.put("requiresSelectionReview",true);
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
        for(String key:List.of("sourceKind","sourceUrl","idea","target")){
            check(text(d,key).length()<=("sourceKind".equals(key)?32:2000),"来源或创意内容过长");
            doc.put(key,text(d,key));
        }
        if(candidate!=null)doc.put("sourceCandidateId",candidate).put("sourceKind","CANDIDATE");
        if(d.has("styles")){
            check(d.path("styles").isArray() && !d.path("styles").isEmpty() && d.path("styles").size()<=100
                    && d.path("styles").toString().length()<=250000,"请添加 1 到 100 个款式，内容过长请精简");
            Set<String> ids=new HashSet<>();
            for(JsonNode row:d.path("styles")){
                check(ids.add(required(row,"id",36)),"款式标识重复");
                required(row,"name",120);
            }
            doc.set("styles",d.get("styles"));
        }else doc.putArray("styles").addObject().put("id",uuid()).put("name","默认款");
        doc.putArray("requirements");doc.putArray("specifications");
        jdbc.sql("INSERT INTO development_project(id,candidate_id,title,owner_id,state,stage,revision,document_json) VALUES(:id,:c,:t,:o,'DRAFT','DESIGN',1,:d)").param("id",id).param("c",candidate).param("t",title).param("o",owner).param("d",doc.toString()).update();
        remember(request,actor,id,fingerprint);history(id,"创建项目",actor,title);return id;
    }
    void remember(String request,AuthenticatedActor actor,String id,String fingerprint) {jdbc.sql("INSERT INTO development_command(request_id,actor_id,project_id,fingerprint) VALUES(:r,:a,:p,:f)").param("r",request).param("a",actor.userId()).param("p",id).param("f",fingerprint).update();}
    void history(String project,String action,AuthenticatedActor actor,String detail) {insert(project,"HISTORY","RECORDED",json.createObjectNode().put("action",action).put("actorId",actor.userId()).put("actor",actor.displayName()).put("detail",detail));}
    Map<String,Object> detail(String id) {
        Project p=project(id,false);
        if(!p.document().has("analysisOrigins")&&p.document().hasNonNull("sourceCandidateId"))
            p.document().set("analysisOrigins",AnalysisOrigins.inherited(this,p.document()));
        return Map.of("project",p,"owner",employees.name(p.ownerId()),"records",records(id,""),"files",files(id),"readiness",readiness(p));
    }
    List<Map<String,Object>> files(String id) {return jdbc.sql("SELECT * FROM development_file WHERE project_id=:id AND state='READY' ORDER BY sort_order,created_at,id").param("id",id).query((r,n)->{Map<String,Object> row=new LinkedHashMap<>();for(String key:List.of("id","name","category","sha256"))row.put(key,r.getString(key));row.put("styleId",r.getString("style_id"));row.put("mediaType",r.getString("media_type"));row.put("sizeBytes",r.getLong("size_bytes"));row.put("previewId",r.getString("preview_id"));row.put("sortOrder",r.getInt("sort_order"));return row;}).list();}

    Map<String,Object> list(String q,String state,String owner,String market,String stage,String sort,int page,int size) {
        check(page>=0&&page<=100000&&Set.of(10,20,50,100).contains(size),"分页参数无效");
        String from=" FROM development_project WHERE deleted_at IS NULL AND (LOWER(title) LIKE :q) AND (:state='' OR state=:state OR (:state='PENDING' AND EXISTS(SELECT 1 FROM development_record r WHERE r.project_id=development_project.id AND ((r.kind='DESIGN' AND r.state='PENDING') OR (r.kind='SAMPLE' AND r.state='RECEIVED'))))) AND (:owner='' OR owner_id=:owner) AND (:stage='' OR stage=:stage) AND (:market='' OR document_json LIKE :marketPattern)";
        Map<String,Object> params=Map.of("q","%"+q.toLowerCase(Locale.ROOT).replace("%","\\%").replace("_","\\_")+"%","state",state,"owner",owner,"stage",stage,"market",market,"marketPattern","%\"market\":\""+market+"\"%","size",size,"offset",(long)page*size);
        var ids=jdbc.sql("SELECT id"+from+(sort.equals("due")?" ORDER BY CASE WHEN document_json LIKE '%\"endDate\":\"____-__-__\"%' THEN SUBSTRING(document_json,LOCATE('\"endDate\":\"',document_json)+11,10) ELSE '9999-12-31' END,id LIMIT :size OFFSET :offset":" ORDER BY updated_at DESC,id LIMIT :size OFFSET :offset")).params(params).query(String.class).list();
        var tasks=new LinkedHashMap<String,List<Map<String,String>>>();
        var files=new LinkedHashMap<String,List<String>>();
        var linked=new LinkedHashMap<String,Set<String>>();
        if(!ids.isEmpty()){
            jdbc.sql("SELECT project_id,id,media_type,category FROM development_file WHERE project_id IN (:ids) AND state='READY' ORDER BY sort_order,created_at,id")
                .param("ids",ids).query((r,n)->files.computeIfAbsent(r.getString(1),k->new ArrayList<>()).add(
                    r.getString(3).startsWith("image/")&&Set.of("PRODUCT","REFERENCE","DESIGN").contains(r.getString(4))?r.getString(2):"")).list();
            jdbc.sql("SELECT project_id,style_id,sample_location_id FROM development_style_handover WHERE project_id IN (:ids)")
                .param("ids",ids).query((r,n)->{
                    String key=r.getString(1),style=r.getString(2);
                    linked.computeIfAbsent(key,k->new HashSet<>()).add(style);
                    if(r.getString(3)==null)tasks.computeIfAbsent(key,k->new ArrayList<>()).add(Map.of("id",style,"tab","handover","label","登记库位"));
                    return n;
                }).list();
            jdbc.sql("""
                    SELECT project_id,kind,document_json FROM development_record WHERE project_id IN (:ids)
                      AND ((kind='ANNOTATION' AND state='OPEN') OR (kind='SAMPLE' AND state='RECEIVED'))
                    """).param("ids",ids).query((r,n)->{
                        String style=text(decode(r.getString(3)),"styleId");
                        if(!style.isBlank())tasks.computeIfAbsent(r.getString(1),k->new ArrayList<>()).add(Map.of(
                            "id",style,"tab","sampling","label","SAMPLE".equals(r.getString(2))?"验收":"答复工单"));
                        return n;
                    }).list();
        }
        var items=ids.stream().map(id->{
            var p=project(id,false);
            var saved=linked.getOrDefault(id,Set.of());
            var actions=tasks.computeIfAbsent(id,k->new ArrayList<>());
            p.document().path("finalSamples").fieldNames().forEachRemaining(style->{
                if(!saved.contains(style))actions.add(Map.of("id",style,"tab","handover","label","建档"));
            });
            var gallery=files.getOrDefault(id,List.of());
            return Map.of("project",p,"owner",employees.name(p.ownerId()),"fileCount",gallery.size(),"nextAction",next(p),
                    "thumbnail",gallery.stream().filter(v->!v.isBlank()).findFirst().orElse(""),"linked",saved.size(),"actions",actions);
        }).toList();
        return Map.of("items",items,"total",jdbc.sql("SELECT COUNT(*)"+from).params(params).query(Long.class).single());
    }
    String next(Project p) {return switch(p.state()){case "DRAFT"->"完善资料并开始开发";case "PAUSED"->"等待恢复开发";case "TERMINATED"->"项目已终止";case "COMPLETED"->"查看交接包";default->switch(p.stage()){case "SAMPLE"->"登记样品并验收";case "HANDOVER"->"完善产品关联与交接";default->"完善并确认设计方案";};};}
    ObjectNode saveFields(Project p,ObjectNode input) {
        ObjectNode d=p.document().deepCopy();
        if(input.has("sourceKind") && !d.has("sourceCandidateId")){
            check(text(input,"sourceKind").length()<=32,"来源类型过长");
            d.put("sourceKind",text(input,"sourceKind"));
        }
        for(String key:List.of("goal","market","category","endDate","sourceUrl","asin","coverId","idea","target")){if(input.has(key)){check(input.path(key).asText().length()<=2000,"内容过长");d.set(key,input.get(key));}}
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
    private Map<String,String> handedOver(String projectId){
        var result=new LinkedHashMap<String,String>();
        for(var row:jdbc.sql("SELECT style_id,sample_id FROM development_style_handover WHERE project_id=:p").param("p",projectId).query().listOfRows())
            result.put(row.get("style_id").toString(),row.get("sample_id").toString());
        return result;
    }
    List<String> readiness(Project p) {
        List<String> issues=new ArrayList<>();var designs=records(p.id(),"DESIGN");var current=designs.stream().filter(e->e.state().equals("CONFIRMED")).findFirst();
        if(current.isEmpty()){issues.add("尚未确认设计方案");return issues;}if(designs.stream().anyMatch(e->Set.of("DRAFT","PENDING").contains(e.state())))issues.add("仍有未完成的设计版本");
        var linked=handedOver(p.id());
        var samples=records(p.id(),"SAMPLE");var exemptions=records(p.id(),"EXEMPTION");
        for(JsonNode style:current.get().document().path("styles")){
            String key=text(style,"id");
            if(linked.containsKey(key))continue;
            String version=StyleDesigns.effective(p.document(),key,current.get().id());
            String accepted=text(p.document().path("finalSamples"),key);
            boolean pass=samples.stream().filter(s->"REVIEWED".equals(s.state()) && s.id().equals(accepted)
                    && version.equals(text(s.document(),"designId"))).anyMatch(s->{
                for(JsonNode r:s.document().path("results"))if(key.equals(text(r,"styleId"))
                        && "PASS".equals(text(r,"conclusion")) && r.path("final").asBoolean())return true;
                return false;
            });
            boolean waived=exemptions.stream().anyMatch(e->"APPROVED".equals(e.state())
                    && version.equals(text(e.document(),"designId")) && strings(e.document().path("styleIds")).contains(key));
            if(samples.stream().anyMatch(e->FactorySampling.order(e)&&key.equals(text(e.document(),"styleId"))
                    && Set.of("SENT","RECEIVED").contains(e.state())))issues.add(text(style,"name")+"：仍有打样单待完成");
            if(!pass&&!waived)issues.add(text(style,"name")+"：尚未选定合格样品或批准免打样");
        }
        for(Entry e:records(p.id(),"ANNOTATION"))if(e.document().path("required").asBoolean()&&"OPEN".equals(e.state()))issues.add("待解决："+text(e.document(),"description"));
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
        if(doc.path("requiresSelectionReview").asBoolean()&&Set.of("SUBMIT_DESIGN","CONFIRM_DESIGN","ISSUE_SAMPLES").contains(action))
            check("yes".equals(text(doc.path("analysis"),"confirmed")),"请先在选品分析中完成人工核查并确认改款方向");
        switch(action) {
            case "SAVE_PROJECT" -> {title=required(data,"title",300);owner=required(data,"ownerId",64);check(employees.active(owner),"负责人不可用");doc=saveFields(p,data);description="更新项目资料";if(title.equals(p.title())&&owner.equals(p.ownerId())&&doc.equals(p.document())){remember(command.requestId(),actor,id,fingerprint);return detail(id);}}
            case "SAVE_ANALYSIS" -> {
                ObjectNode analysis=json.createObjectNode();
                for(String field:List.of("marketEvidence","decision","improvement","risk","proof","source","cost","verdict","price","rating","reviews","monthlySales")){
                    String value=text(data,field);check(value.length()<=4000,"分析内容过长");analysis.put(field,value);
                }
                boolean confirmed=data.path("confirmed").asBoolean();
                if(confirmed){check(!text(analysis,"proof").isBlank()&&!text(analysis,"improvement").isBlank(),"请记录改款方向和人工核查依据");analysis.put("confirmedBy",actor.displayName());}
                AnalysisOrigins.save(this,p,data,analysis,doc,actor.userId());
                analysis.put("confirmed",confirmed?"yes":"no");doc.set("analysis",analysis);
                if(confirmed)doc.put("goal",text(analysis,"improvement"));
                description=confirmed?"已人工核查选品风险并确认方向":"保存选品分析";
                if(data.path("pause").asBoolean()){
                    check(!confirmed && records(id,"DESIGN").stream().noneMatch(e->e.state().equals("CONFIRMED")),"已确认开发的项目请从项目记录中暂缓");
                    doc.put("resumeState",state);state="PAUSED";description="暂缓评估，保留已填写的依据";
                }
            }
            case "SAVE_LISTING" -> {
                String style=required(data,"styleId",36),market=ProductLibrary.site(data);
                check(doc.path("styles").findValuesAsText("id").contains(style),"款式不属于本项目");
                check(jdbc.sql("SELECT COUNT(*) FROM development_style_handover WHERE project_id=:p AND style_id=:s").param("p",id).param("s",style).query(Long.class).single()==0,"已交接款式请在产品资料中继续维护");
                boolean complete=data.path("complete").asBoolean();
                if(complete){if(!reviewer)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"需要验收权限");check(!doc.path("finalSamples").path(style).asText("").isBlank(),"实样确认后才能定稿");}
                ObjectNode listing=ProductLibrary.listing(data,complete);
                listing.put("styleId",style).put("market",market).put("by",actor.displayName());
                for(String fileId:strings(listing.path("fileIds"))){
                    var f=files(id).stream().filter(x->fileId.equals(x.get("id"))).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"上架素材不可用"));
                    check(Set.of("PRODUCT","HANDOVER").contains(f.get("category")) && (Objects.toString(f.get("styleId"),"").isBlank()||style.equals(f.get("styleId"))),"仅可使用本款或通用的产品图和交接资料");
                    if(fileId.equals(text(listing,"mainId")))check(f.get("mediaType").toString().startsWith("image/"),"主图必须是图片");
                }
                insert(id,"LISTING",complete?"FINAL":"DRAFT",listing);description="保存 "+market+" 站上架"+(complete?"定稿":"草稿");
            }
            case "START" -> {check(state.equals("DRAFT"),"项目已开始");state="ACTIVE";description="开始开发";}
            case "PAUSE","TERMINATE" -> {description=required(data,"reason",1000);doc.put("resumeState",state);state=action.equals("PAUSE")?"PAUSED":"TERMINATED";}
            case "RESUME" -> {check(state.equals("PAUSED"),"只有暂停项目可以恢复");state=text(doc,"resumeState").equals("DRAFT")?"DRAFT":"ACTIVE";doc.remove("resumeState");description="恢复开发";}
            case "DELETE" -> {var candidate=jdbc.sql("SELECT candidate_id FROM development_project WHERE id=:id").param("id",id).query(String.class).optional();candidate.ifPresent(c->events.publishEvent(new com.jiugeng.erp.selection.DevelopmentLinked(c,null)));jdbc.sql("UPDATE development_project SET candidate_id=NULL,deleted_at=CURRENT_TIMESTAMP,updated_at=CURRENT_TIMESTAMP,revision=revision+1 WHERE id=:id").param("id",id).update();remember(command.requestId(),actor,id,fingerprint);history(id,"删除项目",actor,p.title());return Map.of("deleted",true);}
            case "SAVE_DESIGN" -> {
                var drafts=records(id,"DESIGN").stream().filter(e->Set.of("DRAFT","PENDING").contains(e.state())).toList();check(drafts.size()<=1,"存在多个未完成方案，请联系管理员");
                ObjectNode design=data.deepCopy();design.remove("id");if(!design.has("styles"))design.set("styles",doc.path("styles"));if(!design.has("requirements"))design.set("requirements",doc.path("requirements"));if(!design.has("specifications"))design.set("specifications",doc.path("specifications"));
                assertFiles(id,strings(design.path("previewIds")),true);assertFiles(id,strings(design.path("sourceIds")),false);
                if(design.has("dimensionIds"))StyleDesigns.validateDimensions(design,files(id));
                if(drafts.isEmpty())insert(id,"DESIGN","DRAFT",design);else{check(drafts.get(0).state().equals("DRAFT"),"请先撤回待确认方案");if(drafts.get(0).document().equals(design)){remember(command.requestId(),actor,id,fingerprint);return detail(id);}update(drafts.get(0),"DRAFT",design);}description="保存设计草稿";stage="DESIGN";
            }
            case "SUBMIT_DESIGN","WITHDRAW_DESIGN","CONFIRM_DESIGN" -> {
                Entry e=entry(id,required(data,"id",36),"DESIGN");ObjectNode design=e.document().deepCopy();
                if(action.equals("WITHDRAW_DESIGN")){check(e.state().equals("PENDING"),"当前方案不可撤回");update(e,"DRAFT",design);description="撤回设计确认";}
                else {
                    check(e.state().equals(action.equals("CONFIRM_DESIGN")?"PENDING":"DRAFT"),"方案状态已变化");check(!strings(design.path("previewIds")).isEmpty(),"请添加设计预览图");assertFiles(id,strings(design.path("previewIds")),true);
                    check(!strings(design.path("sourceIds")).isEmpty()||!text(design,"noSourceReason").isBlank(),"请添加设计源稿，或说明无需源稿的原因");assertFiles(id,strings(design.path("sourceIds")),false);
                    check(design.path("requirements").isArray()&&!design.path("requirements").isEmpty(),"请填写至少一项验收要求");Set<String> requirementIds=new HashSet<>();for(JsonNode r:design.path("requirements")){check(requirementIds.add(required(r,"id",36)),"验收要求重复");required(r,"name",120);}for(String source:strings(design.path("sourceIds"))){var sourceFile=files(id).stream().filter(f->source.equals(f.get("id"))).findFirst().orElseThrow();check(!sourceFile.get("mediaType").equals("application/octet-stream")||!Objects.toString(sourceFile.get("previewId"),"").isBlank(),"设计源稿需要关联图片或PDF预览");}check(design.path("styles").isArray()&&!design.path("styles").isEmpty(),"至少一个开发款式");Set<String> styleIds=new HashSet<>();for(JsonNode s:design.path("styles")){check(styleIds.add(required(s,"id",36)),"款式重复");required(s,"name",120);}
                    if(action.equals("CONFIRM_DESIGN")){
                        check(records(id,"ANNOTATION").stream().noneMatch(a->a.document().path("required").asBoolean()
                                && !a.document().hasNonNull("sampleId") && "OPEN".equals(a.state())),"请先处理必需解决的图片标注");
                        var attachments=files(id);
                        StyleDesigns.validateDimensions(design,attachments);
                        StyleDesigns.preserve(this,p,doc,design);
                        for(Entry old:records(id,"DESIGN"))if(old.state().equals("CONFIRMED"))update(old,"HISTORICAL",old.document());
                        design.put("confirmedBy",actor.displayName()).put("confirmedAt",Instant.now().toString());
                        var selected=new HashSet<>(strings(design.path("previewIds")));
                        selected.addAll(strings(design.path("sourceIds")));
                        design.set("files",json.valueToTree(attachments.stream().filter(f->selected.contains(f.get("id"))).toList()));
                        update(e,"CONFIRMED",design);
                        doc.set("styles",design.path("styles"));
                        doc.set("requirements",design.path("requirements"));
                        doc.set("specifications",design.path("specifications"));
                        stage="SAMPLE";state="ACTIVE";description="确认设计版本 V"+e.sequence();
                    }
                    else{update(e,"PENDING",design);description="提交设计确认";}
                }
            }
            case "ISSUE_SAMPLES" -> {description=FactorySampling.issue(this,p,doc,data,actor);stage="SAMPLE";}
            case "START_SAMPLE","SAMPLE_QUESTION","ACK_SAMPLE_REPLY","RETURN_SAMPLE" -> {
                description=FactorySampling.handle(this,p,action,data,actor);
            }
            case "SAVE_SAMPLE" -> {
                check(!data.has("factoryOrder") && (text(data,"id").isBlank() || !FactorySampling.order(entry(id,text(data,"id"),"SAMPLE"))),"工厂打样单请在对应款式中操作");
                String sampleId=text(data,"id");
                Entry design=sampleId.isBlank()?current(id):entry(id,text(entry(id,sampleId,"SAMPLE").document(),"designId"),"DESIGN");
                ObjectNode sample=data.deepCopy();sample.remove("id");sample.put("designId",design.id());required(sample,"supplier",200);if(!text(sample,"reuseFrom").isBlank()){Entry sourceSample=entry(id,text(sample,"reuseFrom"),"SAMPLE");check(sourceSample.state().equals("REVIEWED"),"只能复核已有验收记录");required(sample,"reason",2000);}check(sample.path("results").isArray()&&sample.path("results").size()>0&&sample.path("results").size()<=100,"请登记至少一个款式的样品");for(String date:List.of("sentDate","receivedDate"))if(!text(sample,date).isBlank())try{java.time.LocalDate.parse(text(sample,date));}catch(java.time.DateTimeException ex){check(false,"样品日期无效");}String target=text(sample,"status");check(Set.of("PENDING","SENT","RECEIVED").contains(target),"打样状态无效");check(!target.equals("RECEIVED")||!text(sample,"receivedDate").isBlank(),"请填写收到样品日期");
                Set<String> sampleStyles=new HashSet<>();for(JsonNode r:sample.path("results")) {String key=text(r,"styleId");
                    check(sampleStyles.add(key),"样品款式重复");
                    check(StyleDesigns.applies(doc,key,design),"本款已切换图纸，请重新登记");
                    check(records(id,"SAMPLE").stream().noneMatch(v->FactorySampling.order(v)
                            && key.equals(text(v.document(),"styleId")) && Set.of("SENT","RECEIVED").contains(v.state())),
                            "已有工厂打样单，请在该单中回传与验收");
                    StyleDesigns.pin(doc,key,design.id());check(design.document().path("styles").findValuesAsText("id").contains(text(r,"styleId")),"样品款式不属于当前方案");assertFiles(id,strings(r.path("photoIds")),true);}
                if(sampleId.isBlank())insert(id,"SAMPLE",target,sample);else{Entry e=entry(id,sampleId,"SAMPLE");check(!e.state().equals("REVIEWED"),"已验收记录不可覆盖，请登记新一轮打样");if(e.document().equals(sample)&&e.state().equals(target)){remember(command.requestId(),actor,id,fingerprint);return detail(id);}check(text(e.document(),"designId").equals(design.id()),"该样品对应旧方案，请登记新一轮打样");update(e,target,sample);}description="保存打样记录";
            }
            case "REVIEW_SAMPLE" -> {
                Entry e=entry(id,required(data,"id",36),"SAMPLE");check(e.state().equals("RECEIVED"),"请先登记收到样品");ObjectNode sample=e.document().deepCopy();JsonNode results=data.path("results");check(results.isArray()&&!results.isEmpty(),"请逐款验收");if(FactorySampling.order(e))check(results.size()==1 && strings(results.path(0).path("photoIds")).equals(strings(sample.path("results").path(0).path("photoIds"))),"请使用工厂回传的本轮实拍原图");Entry design=entry(id,text(sample,"designId"),"DESIGN");Set<String> seen=new HashSet<>();
                for(JsonNode r:results){String style=required(r,"styleId",36);check(StyleDesigns.applies(doc,style,design),"本款方案已更新，请复核样品并建立新验收记录");
                    StyleDesigns.pin(doc,style,design.id());
                    check(seen.add(style)&&design.document().path("styles").findValuesAsText("id").contains(style),"验收款式无效或重复");check(Set.of("PASS","FIX","FAIL").contains(text(r,"conclusion")),"请选择验收结论");check(!strings(r.path("photoIds")).isEmpty(),"每个款式需要样品实拍图");assertFiles(id,strings(r.path("photoIds")),true);check(!text(r,"evidence").isBlank(),"请填写要求核对结果");Set<String> checked=new HashSet<>();for(JsonNode c:r.path("checks")){check(checked.add(required(c,"requirementId",36)),"核对项重复");check(Set.of("PASS","FAIL").contains(text(c,"result")),"请逐项核对验收要求");check(!text(r,"conclusion").equals("PASS")||text(c,"result").equals("PASS"),"有不符合要求的项目，不能判定合格");}check(checked.equals(new HashSet<>(design.document().path("requirements").findValuesAsText("id"))),"请核对本方案的全部验收要求");if(!text(r,"conclusion").equals("PASS"))required(r,"reason",2000);check(!r.path("final").asBoolean()||text(r,"conclusion").equals("PASS"),"仅合格样品可以选为最终样品");}
                ObjectNode finals=doc.path("finalSamples").isObject()?(ObjectNode)doc.path("finalSamples"):json.createObjectNode();check(seen.equals(new HashSet<>(sample.path("results").findValuesAsText("styleId"))),"请验收本轮全部款式，不能增减已登记款式");var linked=handedOver(id);for(JsonNode r:results)if(r.path("final").asBoolean()){check(!linked.containsKey(text(r,"styleId")),"已交接款式的最终样品不能替换");finals.put(text(r,"styleId"),e.id());}doc.set("finalSamples",finals);sample.set("results",results);sample.put("reviewer",actor.displayName()).put("reviewedAt",Instant.now().toString());update(e,"REVIEWED",sample);description="完成第"+sample.path("round").asInt(e.sequence())+"轮样品验收";stage="SAMPLE";
                if(data.path("reissue").asBoolean())
                    description+=" · "+FactorySampling.reissue(this,p,doc,e,design,results.get(0),actor);
            }
            case "EXEMPT_SAMPLE" -> {Entry d=current(id);required(data,"reason",2000);check(!strings(data.path("evidenceIds")).isEmpty(),"请附替代验收证据");assertFiles(id,strings(data.path("evidenceIds")),false);check(!strings(data.path("styleIds")).isEmpty()&&d.document().path("styles").findValuesAsText("id").containsAll(strings(data.path("styleIds"))),"请选择当前方案款式");for(String key:strings(data.path("styleIds"))){
                    check(StyleDesigns.applies(doc,key,d),"本款已按其他版本打样，不能直接免验");
                    check(records(id,"SAMPLE").stream().noneMatch(v->FactorySampling.order(v)
                            && key.equals(text(v.document(),"styleId")) && Set.of("SENT","RECEIVED").contains(v.state())),
                            "本款已有进行中的打样单");
                    StyleDesigns.pin(doc,key,d.id());
                }
                ObjectNode exemption=data.deepCopy().put("designId",d.id()).put("reviewer",actor.displayName());insert(id,"EXEMPTION","APPROVED",exemption);description="批准免打样："+text(data,"reason");}
            case "ANNOTATE" -> {check(!data.has("sampleId"),"请通过打样单提问");assertFiles(id,List.of(required(data,"fileId",36)),true);check(data.path("x").isNumber()&&data.path("y").isNumber()&&data.path("x").asDouble()>=0&&data.path("x").asDouble()<=1&&data.path("y").asDouble()>=0&&data.path("y").asDouble()<=1,"标注位置无效");required(data,"description",2000);check(employees.active(required(data,"ownerId",64)),"请选择处理人");insert(id,"ANNOTATION","OPEN",data);description="添加图片标注";}
            case "RESOLVE_ANNOTATION" -> {
                FactorySampling.reply(this,p,doc,data,actor,reviewer);
                description=data.path("reviseInstruction").asBoolean()?"答复工单并更新本款制作说明":"处理图片标注";
            }
            case "COMPLETE" -> {
                check(state.equals("ACTIVE"),"请先开始开发");List<String> issues=readiness(p);check(issues.isEmpty(),String.join("；",issues));check(employees.active(required(data,"receiverId",64)),"请选择有效接收人");
                String productId=required(data,"productId",36);
                for(var linked:jdbc.sql("SELECT product_id,sku_id,style_id FROM development_style_handover WHERE project_id=:p").param("p",id).query().listOfRows()){
                    boolean matches=false;
                    for(JsonNode row:data.path("mappings"))if(text(row,"styleId").equals(linked.get("style_id"))&&text(row,"skuId").equals(linked.get("sku_id"))&&productId.equals(linked.get("product_id")))matches=true;
                    check(matches,"整项目交接须保留已定样的产品和 SKU 关联");
                }
                var product=products.findById(productId);
                check(product.isPresent()&&product.get().active(),"请选择启用的产品");
                JsonNode mappings=data.path("mappings");
                ArrayNode namedMappings=json.createArrayNode();
                Set<String> mapped=new HashSet<>(),skuIds=new HashSet<>();
                var latest=current(id);
                var versions=new HashMap<String,Entry>();
                for(var version:records(id,"DESIGN"))versions.put(version.id(),version);
                for(JsonNode row:mappings){
                    String sku=required(row,"skuId",36);
                    var found=products.findSku(productId,sku);
                    check(found.isPresent()&&found.get().active()&&skuIds.add(sku),"SKU 不属于此产品、已停用或重复关联");
                    String mappedStyle=required(row,"styleId",36);
                    check(mapped.add(mappedStyle),"款式重复关联");
                    Entry version=versions.get(StyleDesigns.effective(doc,mappedStyle,latest.id()));
                    check(version!=null && StyleDesigns.applies(doc,mappedStyle,version),"本款确认图纸不存在");
                    String name="";
                    for(JsonNode style:version.document().path("styles"))if(text(style,"id").equals(mappedStyle))name=text(style,"name");
                    check(!name.isBlank(),"该款式不属于本版图纸");
                    namedMappings.addObject().put("styleId",mappedStyle).put("styleName",name)
                            .put("designId",version.id()).put("designVersion",version.sequence())
                            .put("sampleId",text(doc.path("finalSamples"),mappedStyle))
                            .put("skuId",sku).put("skuCode",found.get().skuCode()).put("skuName",found.get().name());
                }
                check(mapped.equals(new HashSet<>(latest.document().path("styles").findValuesAsText("id"))),"请为每个开发款式关联对应 SKU");
                ObjectNode snapshot=json.createObjectNode();snapshot.set("project",json.valueToTree(p));snapshot.set("records",json.valueToTree(records(id,"")));snapshot.set("files",json.valueToTree(files(id)));snapshot.set("handover",data);snapshot.set("skuMappings",namedMappings);snapshot.put("confirmedBy",actor.displayName()).put("completedAt",Instant.now().toString()).put("productName",product.get().name()).put("receiver",employees.name(text(data,"receiverId")));
                insert(id,"HANDOVER","CONFIRMED",snapshot);state="COMPLETED";stage="HANDOVER";description="完成定型交接";
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"不支持的操作");
        }
        if(state.equals("ACTIVE")&&stage.equals("SAMPLE")&&readiness(new Project(id,title,owner,state,stage,p.revision(),doc,p.updatedAt())).isEmpty())stage="HANDOVER";
        jdbc.sql("UPDATE development_project SET title=:t,owner_id=:o,state=:s,stage=:stage,document_json=:d,revision=revision+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id").param("t",title).param("o",owner).param("s",state).param("stage",stage).param("d",doc.toString()).param("id",id).update();remember(command.requestId(),actor,id,fingerprint);history(id,description,actor,text(data,"reason"));return detail(id);
    }
}
