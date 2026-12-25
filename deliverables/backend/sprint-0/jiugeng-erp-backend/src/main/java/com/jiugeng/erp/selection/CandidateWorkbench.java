package com.jiugeng.erp.selection;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.jiugeng.erp.launch.LaunchWorkspace;
import com.jiugeng.erp.iam.AuthenticatedActor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static com.jiugeng.erp.launch.LaunchRules.*;

@RestController @Profile("!mock") @RequestMapping("/api/v1/selection/workbench") @Transactional
class CandidateWorkbench {
    private final com.jiugeng.erp.monitoring.MonitoringReferenceImages images;private final com.jiugeng.erp.iam.AuditTrail audit;private final com.jiugeng.erp.collection.CollectionService collection;private final LaunchWorkspace work;private final SelectionService service;private final JdbcClient jdbc;private final ObjectMapper json;private final ApplicationEventPublisher events;
    private final CandidateDesk desk;
    CandidateWorkbench(CandidateDesk desk, LaunchWorkspace work,SelectionService service,JdbcClient jdbc,ObjectMapper json,ApplicationEventPublisher events,com.jiugeng.erp.collection.CollectionService collection,com.jiugeng.erp.iam.AuditTrail audit,com.jiugeng.erp.monitoring.MonitoringReferenceImages images){this.desk=desk;this.images=images;this.audit=audit;this.collection=collection;this.work=work;this.service=service;this.jdbc=jdbc;this.json=json;this.events=events;}
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    org.springframework.http.ResponseEntity<Map<String,String>> error(org.springframework.web.server.ResponseStatusException e){return org.springframework.http.ResponseEntity.status(e.getStatusCode()).body(Map.of("message",e.getReason()));}
    @ExceptionHandler(SelectionException.class)
    org.springframework.http.ResponseEntity<Map<String,String>> error(SelectionException e){return org.springframework.http.ResponseEntity.status(e.status()).body(Map.of("message",e.getMessage(),"code",e.code()));}
    @GetMapping @PreAuthorize("hasAuthority('selection.read')")
    Map<String,Object> list(@RequestParam(defaultValue="")String q,@RequestParam(defaultValue="")String state,
            @RequestParam(defaultValue="")String source,@RequestParam(defaultValue="")String owner,
            @RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){
        require(page>=0&&page<=100000&&Set.of(10,20,50,100).contains(size),"分页参数无效");
        require(Set.of("","AMAZON","WATCH","OTHER").contains(source),"来源筛选无效");
        String effectiveState="COALESCE(w.state,CASE WHEN c.status='REVIEWING' THEN 'EVALUATING' ELSE c.status END)";
        require(Set.of("","TODO","PARKED","DEVELOPMENT").contains(state),"请选择有效的候选范围");
        String bucket="CASE WHEN c.development_project_id IS NOT NULL THEN 'DEVELOPMENT' WHEN f.parked=TRUE THEN 'PARKED' ELSE 'TODO' END";
        String from=" FROM selection_candidate c LEFT JOIN selection_followup f ON f.candidate_id=c.id LEFT JOIN launch_workspace w ON w.kind='CANDIDATE' AND w.entity_id=c.id LEFT JOIN launch_observation o ON o.entity_id=c.id WHERE c.deleted_at IS NULL AND (LOWER(c.title) LIKE :q OR LOWER(COALESCE(c.asin,'')) LIKE :q OR LOWER(COALESCE(c.owner,'')) LIKE :q OR c.id LIKE :q) AND (:owner='' OR c.owner=:owner) AND (:source='' OR CASE WHEN c.source='WATCH' THEN 'WATCH' WHEN c.asin IS NULL THEN 'OTHER' ELSE 'AMAZON' END=:source)";
        Map<String,Object> parameters=new HashMap<>(Map.of("q","%"+q.trim().toLowerCase(Locale.ROOT)+"%","state",state,"source",source,"owner",owner,"size",size,"offset",(long)page*size));
        String filtered=from+(state.isEmpty()?"":" AND "+bucket+"=:state");
        var items=jdbc.sql("SELECT (c.development_project_id IS NOT NULL) AS has_development,c.development_project_id,c.id,c.title,c.asin,c.source,c.owner,c.status AS legacy_state,"+effectiveState+" AS state,COALESCE(w.version,c.version) AS version,w.document_json,o.observation_json,o.observed_at,o.provider,f.version AS follow_version,f.parked,c.updated_at"+filtered+" ORDER BY c.updated_at DESC,c.id LIMIT :size OFFSET :offset").params(parameters).query((r,n)->{
            Map<String,Object> m=new LinkedHashMap<>();for(String f:List.of("id","title","asin","source","owner","state","legacy_state"))m.put(f,r.getString(f));
            m.put("hasDevelopment",r.getBoolean("has_development"));m.put("developmentProjectId",r.getString("development_project_id"));m.put("version",r.getLong("version"));m.put("document",work.decode(r.getString("document_json")));m.put("observation",work.decode(r.getString("observation_json")));m.put("updatedAt",r.getTimestamp("updated_at").toInstant());
            m.put("followVersion",r.getLong("follow_version"));m.put("parked",r.getBoolean("parked"));
            if(r.getTimestamp("observed_at")!=null)((ObjectNode)m.get("observation")).put("observedAt",r.getTimestamp("observed_at").toInstant().toString()).put("provider",r.getString("provider"));
            return m;}).list();
        var asins=new HashSet<String>();for(var item:items)if(item.get("asin") instanceof String asin)asins.add(asin);
        var monitored=images.observations(asins);
        var market=desk.marketFor(asins);
        var index=new HashMap<String,Map<String,Object>>();
        for(var item:items){
            index.put((String)item.get("id"),item);
            String asin=(String)item.get("asin");
            var original=CandidateDesk.latest((ObjectNode)item.get("observation"),monitored.get(asin));
            item.put("observation",CandidateMarket.eligible((JsonNode)item.get("document"))
                ?CandidateMarket.supplement(original,asin,market.get(asin)):original);
        }
        if(!index.isEmpty()){
            jdbc.sql("SELECT entity_id,id FROM launch_attachment WHERE kind='CANDIDATE' AND entity_id IN (:ids) AND media_type LIKE 'image/%' ORDER BY created_at,id")
                .param("ids",index.keySet()).query((r,n)->{index.get(r.getString(1)).putIfAbsent("pictureId",r.getString(2));return n;}).list();
            jdbc.sql("SELECT candidate_id,project_id FROM selection_project_reference WHERE candidate_id IN (:ids) ORDER BY project_id")
                .param("ids",index.keySet()).query((r,n)->{index.get(r.getString(1)).putIfAbsent("referenceProjectId",r.getString(2));return n;}).list();
        }
        long count=jdbc.sql("SELECT COUNT(*)"+filtered).params(parameters).query(Long.class).single();
        var buckets=new LinkedHashMap<String,Long>();
        jdbc.sql("SELECT "+bucket+" AS queue_name,COUNT(*)"+from+" GROUP BY "+bucket).params(parameters)
            .query((r,n)->buckets.put(r.getString(1),r.getLong(2))).list();
        var owners=jdbc.sql("SELECT DISTINCT owner FROM selection_candidate WHERE deleted_at IS NULL AND owner IS NOT NULL AND owner<>'' ORDER BY owner").query(String.class).list();
        return Map.of("items",items,"total",count,"counts",buckets,"owners",owners,"buckets",buckets);
    }
    @GetMapping("/{id}/pictures/{file}") @PreAuthorize("hasAuthority('selection.read')")
    org.springframework.http.ResponseEntity<byte[]> thumbnail(@PathVariable String id,@PathVariable String file){
        return org.springframework.http.ResponseEntity.ok().contentType(org.springframework.http.MediaType.IMAGE_JPEG)
            .header("Cache-Control","private, max-age=300").body(desk.preview(id,file));
    }
    @GetMapping("/{id}/follow") @PreAuthorize("hasAuthority('selection.read')")
    Object history(@PathVariable String id){service.detail(id);return desk.history(id);}
    @PostMapping("/{id}/follow") @PreAuthorize("hasAuthority('selection.write')")
    Object follow(@PathVariable String id,@RequestBody ObjectNode input,@AuthenticationPrincipal AuthenticatedActor actor){
        lockCandidate(id);desk.follow(id,input,actor);return desk.history(id);
    }
    @PostMapping("/{id}/draft")
    @PreAuthorize("hasAuthority('selection.read') and hasAuthority('development.read') and hasAuthority('development.write')")
    Map<String,String> quickDraft(@PathVariable String id,@RequestBody ObjectNode input,@AuthenticationPrincipal AuthenticatedActor actor){
        lockCandidate(id);
        var current=jdbc.sql("SELECT development_project_id FROM selection_candidate WHERE id=:id AND development_project_id IS NOT NULL")
            .param("id",id).query(String.class).optional();
        if(current.isPresent())return Map.of("id",current.get());
        var candidate=service.detail(id).candidate();
        var w=work.exists("CANDIDATE",id)?work.get("CANDIDATE",id):null;
        if(input.path("version").asLong(-1)!=(w==null?candidate.version():w.version()))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"候选已更新，请刷新后核对");
        var followVersion=jdbc.sql("SELECT version FROM selection_followup WHERE candidate_id=:id")
            .param("id",id).query(Long.class).optional().orElse(0L);
        if(input.path("followVersion").asLong(0)!=followVersion)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"候选状态已变化，请刷新后再转入");
        ObjectNode d=w==null?json.createObjectNode().put("name",candidate.title()).put("reason",candidate.selectionReason()):
            (ObjectNode)w.document().deepCopy();
        require(!"BLOCKED".equals(text(d,"simpleRisk")),"已标记阻断风险，请先处理");
        for(var risk:d.path("risks"))require(!"BLOCKED".equals(text(risk,"conclusion")),"详细调查存在阻断风险，请先处理");
        var transfer=input.path("transfer");
        require(transfer.isObject()&&!text(transfer,"title").isBlank()&&text(transfer,"title").length()<=300,"请填写项目名称");
        String goal=text(input,"direction");
        require(goal.length()<=2000,"改款方向最多 2000 字");
        if(input.has("references")){
            require(input.path("references").isArray()&&input.path("references").size()<=5,"最多选择五个参考款");
            var refs=d.putArray("references");
            for(var key:input.path("references")){
                require(key.isTextual()&&!key.asText().isBlank()&&key.asText().length()<=64,"请核对参考商品");
                refs.addObject().put("id",key.asText());
            }
        }
        var snapshot=desk.buildSnapshot(id,d,transfer);
        snapshot.put("quickDirection",goal).put("candidateVersion",w==null?0:w.version());
        events.publishEvent(new CandidateDraftRequested(id,candidate.asin(),candidate.title(),candidate.category(),
            candidate.sourceUrl(),candidate.selectionReason(),actor,work.encode(snapshot)));
        desk.clear(id);
        desk.rememberReferences(id,snapshot);
        String project=jdbc.sql("SELECT development_project_id FROM selection_candidate WHERE id=:id AND development_project_id IS NOT NULL")
            .param("id",id).query(String.class).single();
        return Map.of("id",project);
    }
    @PostMapping({"/{id}/action","/{id}/development"}) @PreAuthorize("hasAuthority('selection.read')")
    void retiredApproval(){
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.GONE,
            "候选审核已取消，请在候选池确认转入新品开发");
    }
    @DeleteMapping("/{id}") @PreAuthorize("hasAuthority('selection.write')")
    Map<String,String> delete(@PathVariable String id,@RequestParam long version,@AuthenticationPrincipal AuthenticatedActor actor){
        jdbc.sql("SELECT id FROM selection_candidate WHERE id=:id AND deleted_at IS NULL FOR UPDATE").param("id",id).query(String.class).optional()
            .orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"候选不存在或已删除"));
        long current=work.exists("CANDIDATE",id)?jdbc.sql("SELECT version FROM launch_workspace WHERE kind='CANDIDATE' AND entity_id=:id FOR UPDATE").param("id",id).query(Long.class).single():service.detail(id).candidate().version();
        if(current!=version)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"候选已更新，请刷新后重新确认删除");
        jdbc.sql("UPDATE selection_candidate SET deleted_at=CURRENT_TIMESTAMP,asin_normalized=NULL,version=version+1,updated_by=:actor WHERE id=:id").param("id",id).param("actor",actor.userId()).update();
        jdbc.sql("UPDATE collection_schedule SET enabled=FALSE,manual_requested=FALSE WHERE kind='CANDIDATE' AND target_id=:id").param("id",id).update();
        audit.record(new com.jiugeng.erp.iam.AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),"CANDIDATE_DELETE","SELECTION_CANDIDATE",id,true,Map.of("deleted",false),Map.of("deleted",true),"删除候选，保留历史及关联开发记录"));
        return Map.of("status","DELETED");
    }
    record Create(String type,String asinOrUrl,String title,String owner,String reason,String sourceUrl,String requestId,String channel,String idea){}
    @PostMapping @PreAuthorize("hasAuthority('selection.write')")
    Map<String,Object> create(@RequestBody Create in,@AuthenticationPrincipal AuthenticatedActor actor){
        require(!empty(in.title())&&!empty(in.owner())&&in.reason()!=null,"名称、负责人必填");
        require(in.title().length()<=300&&in.owner().length()<=100&&in.reason().length()<=1000,"字段过长");
        String id;
        if("OTHER".equals(in.type())){
            require(in.requestId()!=null&&in.requestId().matches("[a-fA-F0-9-]{36}"),"创建请求号必填");id=in.requestId();
            var existing=jdbc.sql("SELECT created_by,title FROM selection_candidate WHERE id=:id FOR UPDATE").param("id",id).query((r,n)->List.of(r.getString(1),r.getString(2))).optional();
            if(existing.isPresent()){service.detail(id);require(existing.get().equals(List.of(actor.userId(),in.title())),"重复请求内容不同");return Map.of("id",id);}
            String url=empty(in.sourceUrl())?"":in.sourceUrl();require(url.isEmpty()||url.startsWith("https://"),"来源链接须为HTTPS");
            jdbc.sql("INSERT INTO selection_candidate(id,title,status,score,source_url,source,owner,selection_reason,created_by,updated_by) VALUES(:id,:title,'NEW',0,:url,'MANUAL',:owner,:reason,:actor,:actor)").param("id",id).param("title",in.title()).param("url",url).param("owner",in.owner()).param("reason",in.reason()).param("actor",actor.userId()).update();
        }else{
            var collected=service.collect(in.asinOrUrl(),in.title(),actor);
            id=collected.candidateId();
            if(collected.reused())return Map.of("id",id,"reused",true);
            jdbc.sql("UPDATE selection_candidate SET owner=:owner,selection_reason=:reason WHERE id=:id").param("owner",in.owner()).param("reason",in.reason()).param("id",id).update();
        }
        initialize(id);var createdWorkspace=work.get("CANDIDATE",id);var createdDoc=(ObjectNode)createdWorkspace.document().deepCopy();createdDoc.put("owner",in.owner()).put("reason",in.reason());
        if(in.channel()!=null&&Set.of("MONITOR","PHOTO","IDEA","LINK","AMAZON").contains(in.channel()))createdDoc.put("channel",in.channel());
        if(!empty(in.idea()))createdDoc.put("idea",in.idea());
        createdDoc.set("entryObservation",desk.observed(id));work.save("CANDIDATE",id,new LaunchWorkspace.Save(createdWorkspace.version(),createdDoc),actor);if(!"OTHER".equals(in.type()))collection.enqueue("CANDIDATE",id);return Map.of("id",id);
    }
    @PostMapping("/{id}/initialize") @PreAuthorize("hasAuthority('selection.write')")
    LaunchWorkspace.View initialize(@PathVariable String id){
        lockCandidate(id);var c=service.detail(id).candidate();ObjectNode d=json.createObjectNode();d.put("name",c.title());d.put("owner",c.owner());d.put("reason",c.selectionReason());d.put("market","US");d.put("asin",c.asin());d.put("sourceUrl",c.sourceUrl());d.put("platform",c.asin()==null?"其他产品":"Amazon");d.put("specVersion","1");d.put("assessmentMode","SIMPLE");
        var r=jdbc.sql("SELECT COALESCE(research_json,'{}') FROM selection_candidate WHERE id=:id FOR UPDATE").param("id",id).query(String.class).single();JsonNode old=work.decode(r);for(String f:List.of("customer","conclusion","criteria"))if(old.has(f))d.set(f,old.get(f));
        work.create("CANDIDATE",id,"NEW",d,null);return work.get("CANDIDATE",id);
    }
    @GetMapping("/{id}") @PreAuthorize("hasAuthority('selection.read')")
    Map<String,Object> get(@PathVariable String id){return Map.of("hasDevelopment",jdbc.sql("SELECT COUNT(*) FROM selection_candidate WHERE id=:id AND development_project_id IS NOT NULL").param("id",id).query(Long.class).single()>0,"legacy",service.detail(id),"workspace",work.exists("CANDIDATE",id)?work.get("CANDIDATE",id):Map.of());}
    @PutMapping("/{id}") @PreAuthorize("hasAuthority('selection.write')")
    LaunchWorkspace.View save(@PathVariable String id,@RequestBody LaunchWorkspace.Save input,@AuthenticationPrincipal AuthenticatedActor actor){lockCandidate(id);desk.origin(id,true);var result=work.save("CANDIDATE",id,input,actor);jdbc.sql("UPDATE selection_candidate SET title=:name,owner=:o,updated_at=CURRENT_TIMESTAMP WHERE id=:id").param("name",text(result.document(),"name")).param("o",text(result.document(),"owner")).param("id",id).update();return result;}
    @PostMapping("/{id}/collect") @PreAuthorize("hasAuthority('selection.write')")
    Map<String,String> collect(@PathVariable String id){lockCandidate(id);service.detail(id);collection.enqueue("CANDIDATE",id);return Map.of("status","QUEUED");}
    @GetMapping("/{id}/observation") @PreAuthorize("hasAuthority('selection.read')")
    Map<String,Object> observation(@PathVariable String id){var candidate=service.detail(id).candidate();Map<String,Object> result=new LinkedHashMap<>();
      result.put("observation",desk.observed(id));
      result.put("job",jdbc.sql("SELECT j.status,j.reason,j.created_at FROM collection_job j JOIN collection_schedule s ON s.id=j.schedule_id WHERE s.kind='CANDIDATE' AND s.target_id=:id ORDER BY j.created_at DESC LIMIT 1").param("id",id).query().listOfRows());return result;}
    private void lockCandidate(String id){
        jdbc.sql("SELECT id FROM selection_candidate WHERE id=:id AND deleted_at IS NULL FOR UPDATE").param("id",id).query(String.class).optional()
            .orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"候选不存在或已删除"));
    }
    private boolean empty(String v){return v==null||v.isBlank();}
}
