package com.jiugeng.erp.development;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.iam.CodexDelegation;
import com.jiugeng.erp.product.ProductHandoverGateway;
import com.jiugeng.erp.product.ProductLookup;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static com.jiugeng.erp.development.VisualDevelopment.*;

/** Human-submitted drafts only. Neither the worker nor this controller can write product data. */
@RestController
@Profile("!mock")
@RequestMapping("/api/v1/development/codex")
class CodexTaskController {
    private static final String USER = "(hasAuthority('development.read') and hasAuthority('development.write')) "
        + "or (hasAuthority('selection.read') and hasAuthority('selection.write')) "
        + "or (hasAuthority('products.read') and hasAuthority('products.write'))";
    private static final Set<String> KINDS=Set.of("analysis","design","listing");
    private static final String PAIR = USER+" or (hasAuthority('watch.read') and hasAuthority('watch.write'))";
    private final List<com.jiugeng.erp.iam.CodexQueue> queues;
    private final JdbcClient db;
    private final VisualDevelopment projects;
    private final DevelopmentFiles files;
    private final ProductLookup products;
    private final ProductHandoverGateway productLocks;
    private final CodexDelegation links;
    private final ObjectMapper mapper;
    private final com.jiugeng.erp.selection.CandidateDesk candidates;
    CodexTaskController(com.jiugeng.erp.selection.CandidateDesk candidates,JdbcClient db, VisualDevelopment projects, DevelopmentFiles files, ProductLookup products,
                         CodexDelegation links, ObjectMapper mapper, ProductHandoverGateway productLocks,com.jiugeng.erp.oalur.OpportunitySource opportunities,
                         List<com.jiugeng.erp.iam.CodexQueue> queues) {
        this.queues=queues;
        this.opportunities=opportunities;
        this.candidates=candidates;this.db=db; this.projects=projects; this.files=files; this.products=products;
        this.links=links; this.mapper=mapper; this.productLocks=productLocks;
    }

    private final com.jiugeng.erp.oalur.OpportunitySource opportunities;
    record Scope(String subject,String style,String kind) {
        String key(String actor) {
            return hash(String.join("\u001f",actor,subject,style,kind));
        }
        boolean isOpportunity(){return subject.startsWith("opportunity:");}
        boolean isCandidate(){return subject.startsWith("candidate:");}
        boolean isProduct(){return subject.startsWith("sku:");}
    }
    record Source(String title,String variant,long revision,String asin,JsonNode frozen) {
        Source(String title,String variant,long revision){this(title,variant,revision,null,null);}
    }
    record Row(String id,Scope scope,String actor,String state,long revision,ObjectNode source,
               ObjectNode answer,String claimant) {}
    record View(String id,String state,JsonNode source,JsonNode answer,boolean stale,long revision) {}
    record Grant(String user,boolean dev,boolean product,boolean selection,boolean selectionRead) {
        static Grant of(Authentication auth, AuthenticatedActor actor){
            var authorities=auth.getAuthorities().stream().map(a->a.getAuthority()).toList();
            return new Grant(actor.userId(),authorities.containsAll(Set.of("development.read","development.write")),
                authorities.containsAll(Set.of("products.read","products.write")),
                authorities.containsAll(Set.of("selection.read","selection.write")),authorities.contains("selection.read"));
        }
        void require(Scope scope){
            if (!(scope.isCandidate()||scope.isOpportunity()?selection:scope.isProduct()?product:dev)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"当前账号无权使用此任务");
        }
    }

    @ExceptionHandler(ResponseStatusException.class)
    org.springframework.http.ResponseEntity<Map<String,String>> error(ResponseStatusException ex){
        return org.springframework.http.ResponseEntity.status(ex.getStatusCode())
            .body(Map.of("message",Objects.requireNonNullElse(ex.getReason(),"任务操作失败")));
    }
    private static void conflict(boolean bad,String message) {
        if(bad)throw new ResponseStatusException(HttpStatus.CONFLICT,message);
    }

    @GetMapping("/pair") @PreAuthorize(PAIR)
    Map<String,String> status(@AuthenticationPrincipal AuthenticatedActor actor){return links.status(actor);}

    @PostMapping("/pair") @PreAuthorize(PAIR)
    Map<String,String> pair(@RequestBody ObjectNode request,@AuthenticationPrincipal AuthenticatedActor actor){
        return links.bind(actor,text(request,"challenge"));
    }

    @DeleteMapping("/pair") @PreAuthorize(PAIR)
    Map<String,String> revoke(@AuthenticationPrincipal AuthenticatedActor actor){
        links.revoke(actor);return Map.of();
    }

    private Scope scope(String projectId,String styleId,String kind){
        check(projectId!=null&&projectId.matches("(sku:|candidate:|opportunity:)?[a-zA-Z0-9_-]{1,36}")&&styleId!=null
            &&styleId.length()<=36&&!styleId.chars().anyMatch(Character::isISOControl)
            &&kind!=null&&KINDS.contains(kind),"无效的任务来源");
        check(!projectId.startsWith("sku:")||kind.equals("listing"),"产品资料仅可提交上架任务");
        check(!(projectId.startsWith("candidate:")||projectId.startsWith("opportunity:"))||(kind.equals("analysis")&&styleId.isBlank()),"候选仅支持选品分析");
        return new Scope(projectId,styleId,kind);
    }
    private Source lookup(Scope s,boolean editable){
        if(s.isOpportunity()){
            var source=opportunities.get(s.subject().substring(12),editable);
            return new Source(source.title(),"市场机会分析",source.version());
        }
        if(s.isCandidate()){
            var c=candidates.origin(s.subject().substring(10),editable);
            return new Source(c.title(),"候选分析",c.version(),c.asin(),null);
        }
        if(s.isProduct()){
            String id=s.subject().substring(4);
            // Same lock order as ProductLibrary.command, including first save when the library has no row yet.
            if(editable)productLocks.lock(id);
            var p=products.findById(id).filter(p0->p0.active()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"产品不可用"));
            var sku=products.findSku(id,s.style()).filter(v->v.active()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"SKU 不属于该产品或已停用"));
            long revision=db.sql("SELECT revision FROM product_library WHERE product_id=:p"+(editable?" FOR UPDATE":""))
                .param("p",id).query(Long.class).optional().orElse(0L);
            return new Source(p.name(),sku.name(),revision);
        }
        var p=projects.project(s.subject(),editable);
        if(editable)projects.editable(p);
        String name="";
        for(var style:p.document().path("styles")){
            if(s.style().equals(text(style,"id")))name=text(style,"name");
        }
        check(!name.isBlank()||s.kind().equals("analysis")&&s.style().isBlank(),"款式不属于当前开发项目");
        var doc=p.document();
        String asin="US".equals(doc.path("market").asText("US"))?text(doc,"asin"):null;
        JsonNode frozen=null;
        if(doc.hasNonNull("sourceCandidateId")&&doc.hasNonNull("sourceSnapshot"))try{
            frozen=mapper.readTree(text(doc,"sourceSnapshot")).path("oalur");
        }catch(Exception legacy){ /* Older records may have plain text only. */ }
        return new Source(p.title(),name,p.revision(),asin,frozen);
    }
    private DevelopmentFiles.FileInfo preview(Scope s,String id){
        check(!s.isOpportunity()&&!s.isCandidate()&&!s.isProduct()&&id.matches("[a-fA-F0-9-]{36}"),"不可读取此附件");
        var f=files.file(s.subject(),id);
        check("READY".equals(f.state())&&(f.mediaType().startsWith("image/")||f.mediaType().equals("application/pdf"))
            &&(f.styleId()==null||f.styleId().isBlank()||s.style().equals(f.styleId())),
            "仅可附加本款或共用的图片与 PDF 预览");
        return f;
    }
    private static ObjectNode fields(JsonNode value,JsonNode allowed,boolean blank){
        check(value.isObject()&&!value.isEmpty()&&value.size()<=60,"请核对字段列表");
        value.fields().forEachRemaining(f->{
            var k=f.getKey();var v=f.getValue();
            check(!k.isBlank()&&k.length()<=80&&!Set.of("__proto__","constructor","prototype").contains(k)
                &&!k.chars().anyMatch(Character::isISOControl)&&(allowed==null||allowed.has(k))
                &&v.isTextual()&&v.textValue().length()<=16000&&(blank||!v.textValue().isBlank()),"包含不可用字段或字段值过长");
        });
        check(value.toString().length()<=96000,"本次内容过长，请分批处理");
        return (ObjectNode)value;
    }
    private ObjectNode input(ObjectNode body,Scope s,Source current){
        var labels=fields(body.path("labels"),null,false);
        var values=fields(body.path("values"),null,true);
        if(s.isOpportunity()){
            labels.fieldNames().forEachRemaining(k->check(Set.of("opportunity","direction","risk","verify").contains(k),"机会分析只能回填建议"));
            values.fieldNames().forEachRemaining(k->check(Set.of("opportunity","direction","risk","verify","evidence").contains(k),"机会资料无效"));
            check(!values.path("evidence").asText("").isBlank(),"请先核对市场证据");
            check(body.path("fileIds").isEmpty(),"机会分析不接收附件");
        }
        check(!labels.has("oalurEvidence"),"市场证据不能由 AI 回填");
        if(s.isCandidate())labels.fieldNames().forEachRemaining(k->check(
            Set.of("reason","conclusion","simpleRiskNote","comparison").contains(k),"该候选字段不可由 AI 回填"));
        labels.fieldNames().forEachRemaining(k->check(values.has(k)&&labels.path(k).asText().length()<=120,"回填字段未包含在输入中"));
        var src=mapper.createObjectNode().put("title",current.title()).put("variant",current.variant())
            .put("kind",s.kind()).put("prompt",required(body,"prompt",4000));
        src.set("labels",labels);src.set("values",values);
        var requested=body.path("fileIds");
        check(requested.isArray()&&requested.size()<=6,"每次最多选择 6 份预览");
        var attachments=src.putArray("files");
        Set<String> seen=new HashSet<>();
        for(JsonNode item:requested){
            String id=item.asText("");check(seen.add(id),"附件重复");
            if(s.isCandidate()){
                var name=candidates.photoName(s.subject().substring(10),id);
                attachments.addObject().put("id",id).put("name",name).put("category","REFERENCE").put("preview","候选参考图");
                continue;
            }
            var f=preview(s,id);
            attachments.addObject().put("id",id).put("name",f.name()).put("category",f.category())
                .put("preview",f.mediaType().equals("application/pdf")?"PDF 首页预览":"图片预览");
        }
        return src;
    }

    private Optional<Row> read(String key,boolean byId,boolean lock){
        return db.sql("SELECT * FROM development_codex_task WHERE "+(byId?"id":"scope_key")+"=:k"+(lock?" FOR UPDATE":""))
            .param("k",key).query((r,n)->new Row(r.getString("id"),
                new Scope(r.getString("subject_id"),r.getString("style_id"),r.getString("kind")),r.getString("actor_id"),
                r.getString("state"),r.getLong("revision"),projects.decode(r.getString("source_json")),
                r.getString("answer_json")==null?null:projects.decode(r.getString("answer_json")),r.getString("claimant"))).optional();
    }
    private Row own(String id,Grant grant){
        var row=read(id,true,true).filter(r->r.actor().equals(grant.user()))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"任务不存在或未获授权"));
        grant.require(row.scope());requireEvidenceAccess(grant,row.source());return row;
    }
    private void requireEvidenceAccess(Grant grant,JsonNode source){
        if(source.path("values").has("oalurEvidence")&&!grant.selectionRead())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"无权读取鸥鹭市场资料");
    }
    private boolean validEvidence(Scope scope,Source current,JsonNode source){
        var values=source.path("values");
        if(scope.isOpportunity())return opportunities.current(scope.subject().substring(12),values.path("evidence").asText(),null,null);
        if(!values.has("oalurEvidence"))return true;
        if(scope.isProduct()||current.asin()==null||!"US".equals(values.path("market").asText("US")))return false;
        return opportunities.current(null,values.path("oalurEvidence").asText(),current.asin(),current.frozen());
    }
    private boolean stale(Row row,Source current){
        return !validEvidence(row.scope(),current,row.source())||row.revision()!=current.revision()||!row.source().path("title").asText().equals(current.title())
            ||!row.source().path("variant").asText().equals(current.variant());
    }
    private View view(Row row,Source current){
        return new View(row.id(),row.state(),row.source(),row.answer(),stale(row,current),row.revision());
    }
    private static void requireEditorVersion(ObjectNode body, Scope scope, Source current){
        if(!scope.isOpportunity()&&!scope.isCandidate()&&!scope.isProduct()&&!body.has("revision"))return;
        var revision=body.path("revision");
        conflict(!revision.isIntegralNumber()||!revision.canConvertToLong()||revision.longValue()!=current.revision(),
            "资料版本已更新，请刷新并核对后重新提交");
    }

    @GetMapping("/tasks") @PreAuthorize(USER)
    Object projectTasks(@RequestParam String projectId, Authentication auth, @AuthenticationPrincipal AuthenticatedActor actor){
        var scope=scope(projectId,"","analysis");
        Grant.of(auth,actor).require(scope);
        check(!scope.isOpportunity()&&!scope.isCandidate(),"此入口仅用于开发项目");
        projects.project(projectId,false);
        return db.sql("""
                SELECT style_id,kind,state FROM development_codex_task
                 WHERE subject_id=:project AND actor_id=:actor AND scope_key IS NOT NULL
                   AND state IN ('QUEUED','CLAIMED','RETURNED')
                 ORDER BY kind,style_id
                """).param("project",projectId).param("actor",actor.userId())
                .query((r,n)->Map.of("styleId",r.getString("style_id"),"kind",r.getString("kind"),"state",r.getString("state"))).list();
    }

    // APPLIED only copies checked fields to an editor. Proof of adoption also needs the
    // same editor's subsequent SAVE. Never expose another user's task or its answers.
    @GetMapping("/candidate-origins/{id}") @PreAuthorize("hasAuthority('selection.read')")
    @Transactional(readOnly=true)
    Map<String,Object> candidateOrigins(@PathVariable String id) {
        scope("candidate:"+id,"","analysis");
        var current=candidates.origin(id,false);
        var fields=AnalysisOrigins.candidate(projects,id,current.version(),null);
        return Map.of("version",current.version(),"fields",fields);
    }

    @GetMapping("/current") @PreAuthorize(USER)
    Object current(@RequestParam String projectId,@RequestParam(defaultValue="") String styleId,@RequestParam String kind,
                   Authentication auth,@AuthenticationPrincipal AuthenticatedActor actor){
        var scope=scope(projectId,styleId,kind);Grant.of(auth,actor).require(scope);
        var found=read(scope.key(actor.userId()),false,false);
        if(found.isEmpty())return Map.of();
        requireEvidenceAccess(Grant.of(auth,actor),found.get().source());
        return view(found.get(),lookup(scope,false));
    }

    @PostMapping("/submit") @PreAuthorize(USER) @Transactional
    Object submit(@RequestBody ObjectNode body, Authentication auth,@AuthenticationPrincipal AuthenticatedActor actor){
        var scope=scope(text(body,"projectId"),text(body,"styleId"),text(body,"kind"));Grant.of(auth,actor).require(scope);
        var key=scope.key(actor.userId());
        var active=read(key,false,true);
        var current=lookup(scope,true);
        requireEditorVersion(body,scope,current);
        var src=input(body,scope,current);
        requireEvidenceAccess(Grant.of(auth,actor),src);
        conflict(!validEvidence(scope,current,src),"鸥鹭证据与当前商品、关键词或统计期不一致，请重新读取后提交");
        if(active.isPresent()){
            conflict(!active.get().source().equals(src)||stale(active.get(),current),"已有未处理任务，请刷新后查看");
            return view(active.get(),current);
        }
        String id=uuid();
        try {
            db.sql("""
                INSERT INTO development_codex_task
                (id,actor_id,subject_id,style_id,kind,scope_key,state,revision,source_json)
                VALUES(:id,:u,:p,:s,:k,:slot,'QUEUED',:rev,:src)
                """).param("id",id).param("u",actor.userId()).param("p",scope.subject()).param("s",scope.style())
                .param("k",scope.kind()).param("slot",key).param("rev",current.revision()).param("src",src.toString()).update();
        }catch(org.springframework.dao.DuplicateKeyException ex){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"已有任务，请刷新后查看");
        }
        return new View(id,"QUEUED",src,null,false,current.revision());
    }

    @PostMapping("/resolve") @PreAuthorize(USER) @Transactional
    Object resolve(@RequestBody ObjectNode body,Authentication auth,@AuthenticationPrincipal AuthenticatedActor actor){
        var task=own(required(body,"id",36),Grant.of(auth,actor));
        boolean apply=body.path("apply").asBoolean();
        String next=apply?"APPLIED":"CANCELLED";
        var selected=apply?fields(body.path("selected"),task.answer(),false):mapper.createObjectNode();
        conflict(Set.of("APPLIED","CANCELLED").contains(task.state()),"此任务已关闭，请刷新");
        if(apply){
            conflict(!"RETURNED".equals(task.state()),"请等待草稿回传");
            var current=lookup(task.scope(),true);
            requireEditorVersion(body,task.scope(),current);
            conflict(stale(task,current)||!task.source().path("values").equals(body.path("current")),
                "原资料已变更，请用最新内容重新提交");
        }
        db.sql("""
            UPDATE development_codex_task SET state=:state,selected_json=:selected,scope_key=NULL,closed_at=CURRENT_TIMESTAMP
            WHERE id=:id
            """).param("state",next).param("selected",selected.toString()).param("id",task.id()).update();
        return selected;
    }

    @PostMapping("/bridge") @PreAuthorize("hasAuthority('codex.task')") @Transactional
    Object bridge(@RequestBody ObjectNode body,@AuthenticationPrincipal CodexDelegation.Delegate delegate)throws IOException {
        var grant=new Grant(delegate.userId(),delegate.development(),delegate.products(),delegate.selection(),delegate.selectionRead());
        String operation=required(body,"operation",20);
        if("list".equals(operation)){
            var entries=db.sql("""
                    SELECT id,subject_id,style_id,kind,state FROM development_codex_task
                    WHERE actor_id=:u AND state IN ('QUEUED','CLAIMED')
                    ORDER BY created_at DESC,id LIMIT 50
                    """).param("u",grant.user())
                .query((rs,n)->new String[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5)}).list();
            var out=mapper.createArrayNode();
            for(var e:entries){
                var scope=new Scope(e[1],e[2],e[3]);
                if(!(scope.isCandidate()||scope.isOpportunity()?grant.selection():scope.isProduct()?grant.product():grant.dev()))continue;
                // Only queue references here. No drafts, files, links or unrelated ERP records.
                out.addObject().put("id",e[0]).put("kind",e[3]).put("state",e[4]);
            }
            for(var queue:queues)for(var entry:queue.pending(delegate))
                if(out.size()<50)out.add(mapper.<JsonNode>valueToTree(entry));
            return out;
        }
        String taskId=required(body,"id",36);
        for(var queue:queues){
            var handled=queue.handle(delegate,taskId,operation,body);
            if(handled.isPresent())return handled.get();
        }
        var task=own(taskId,grant);
        boolean claimed="CLAIMED".equals(task.state());
        boolean mine=claimed&&delegate.device().equals(task.claimant());
        if("claim".equals(operation)){
            conflict(!"QUEUED".equals(task.state())&&!mine,"任务已被领取或已关闭。如开发机已更换，请在 ERP 撤销后重提");
            var current=lookup(task.scope(),true);
            conflict(stale(task,current),"来源已更新，请回 ERP 重新提交");
            if(!claimed)db.sql("""
                UPDATE development_codex_task SET state='CLAIMED',claimant=:d,claimed_at=CURRENT_TIMESTAMP WHERE id=:id
                """).param("d",delegate.device()).param("id",task.id()).update();
            return Map.of("id",task.id(),"source",task.source());
        }
        if("return".equals(operation)){
            var result=fields(body.path("suggestions"),task.source().path("labels"),false);
            if(task.state().equals("RETURNED")&&delegate.device().equals(task.claimant())&&result.equals(task.answer()))
                return Map.of("id",task.id(),"state","RETURNED");
            conflict(!mine,"仅可对本机已领取且未关闭的任务回传");
            conflict(stale(task,lookup(task.scope(),true)),"来源已更新，请回 ERP 重新提交");
            db.sql("""
                UPDATE development_codex_task SET state='RETURNED',answer_json=:result,returned_at=CURRENT_TIMESTAMP WHERE id=:id
                """).param("result",result.toString()).param("id",task.id()).update();
            return Map.of("id",task.id(),"state","RETURNED");
        }
        if("preview".equals(operation)){
            conflict(!mine,"请先在本机领取任务");
            String fileId=required(body,"fileId",36);
            var source=task.source().path("files");
            boolean selected=false;
            for(var f:source)if(text(f,"id").equals(fileId))selected=true;
            check(selected,"仅可读取任务中明确选择的预览");
            conflict(stale(task,lookup(task.scope(),false)),"来源已更新，请回 ERP 重新提交");
            if(task.scope().isCandidate()){
                var bytes=candidates.preview(task.scope().subject().substring(10),fileId);
                return Map.of("mimeType","image/jpeg","data",Base64.getEncoder().encodeToString(bytes));
            }
            preview(task.scope(),fileId);
            var path=files.ready(task.scope().subject(),fileId,true);
            check(Files.size(path)<=1_048_576,"预览过大，请回 ERP 查看");
            return Map.of("mimeType","image/jpeg","data",Base64.getEncoder().encodeToString(Files.readAllBytes(path)));
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"不支持的任务操作");
    }
}
