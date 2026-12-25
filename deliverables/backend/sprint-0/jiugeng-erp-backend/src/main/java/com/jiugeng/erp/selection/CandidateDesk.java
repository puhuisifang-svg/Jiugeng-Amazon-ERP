package com.jiugeng.erp.selection;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.iam.AuthenticatedActor;
import com.jiugeng.erp.launch.LaunchWorkspace;
import com.jiugeng.erp.monitoring.MonitoringReferenceImages;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static com.jiugeng.erp.launch.LaunchRules.*;

/** Selection owns observation history and the approval snapshot, never a live development record. */
@Service @Profile("!mock")
public class CandidateDesk {
    private final JdbcClient db;
    private final com.jiugeng.erp.launch.CandidatePictures pictures;
    private final LaunchWorkspace work;
    private final MonitoringReferenceImages monitor;
    private final com.jiugeng.erp.oalur.OalurSnapshots oalur;
    CandidateDesk(JdbcClient db, LaunchWorkspace work, MonitoringReferenceImages monitor,com.jiugeng.erp.oalur.OalurSnapshots oalur,
                  com.jiugeng.erp.launch.CandidatePictures pictures){
        this.pictures=pictures;
        this.oalur=oalur;
        this.db=db;this.work=work;this.monitor=monitor;
    }
    public record Origin(String title,long version,String state,String asin) {}
    public Origin origin(String id,boolean edit){
        var row=db.sql("""
            SELECT c.title,w.version,w.state,c.asin FROM selection_candidate c JOIN launch_workspace w
              ON w.kind='CANDIDATE' AND w.entity_id=c.id WHERE c.id=:id AND c.deleted_at IS NULL
            """+(edit?" FOR UPDATE":"")).param("id",id)
            .query((r,n)->new Origin(r.getString(1),r.getLong(2),r.getString(3),r.getString(4))).optional()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"请先启用该候选的评估"));
        if(edit)require(db.sql("SELECT COUNT(*) FROM selection_candidate WHERE id=:id AND development_project_id IS NULL")
            .param("id",id).query(Integer.class).single()==1,"已转入新品开发，请在项目中继续");
        return row;
    }
    public String photoName(String candidate,String attachment){
        return pictures.image(candidate,attachment).name();
    }
    public byte[] preview(String id,String file){
        return pictures.preview(pictures.image(id,file));
    }
    org.springframework.http.ResponseEntity<byte[]> thumbnail(String id,String file,org.springframework.web.context.request.WebRequest request){
        var image=pictures.image(id,file);
        String etag="\"candidate-800-v1-"+image.id()+"\"";
        boolean unchanged=request.checkNotModified(etag);
        var response=org.springframework.http.ResponseEntity.status(unchanged?304:200)
            .header("Cache-Control","private, no-cache, must-revalidate").varyBy("Authorization")
            .header("X-Content-Type-Options","nosniff").eTag(etag);
        if(unchanged)return response.build();
        return response.contentType(org.springframework.http.MediaType.IMAGE_JPEG).body(pictures.preview(image));
    }
    private static Instant observedAt(ObjectNode record){
        // Stored collection timestamps are ISO instants, with optional fractional seconds.
        try{return Instant.parse(text(record,"observedAt"));}
        catch(java.time.format.DateTimeParseException ignored){return Instant.MIN;}
    }
    static ObjectNode latest(ObjectNode current,ObjectNode fromMonitor){
        if(text(current,"rank").isBlank()){
            var rank=text(current,"smallCategoryRank");
            if(rank.isEmpty())rank=text(current,"largeCategoryRank");
            if(!rank.isEmpty())current.put("rank",rank);
        }
        if(fromMonitor==null)return current;
        boolean newer=current.isEmpty()||observedAt(fromMonitor).isAfter(observedAt(current));
        ObjectNode result=(newer?fromMonitor:current).deepCopy();
        var other=newer?current:fromMonitor;
        CandidateMarket.mergeOriginal(result,other,fromMonitor);
        return result;
    }
    Map<String,JsonNode> marketFor(Set<String> ids){return oalur.latestFor(ids);}
    ObjectNode observed(String id){return observed(id,null,null);}
    private ObjectNode observed(String id,ObjectNode snapshot,JsonNode workspace){
        return db.sql("""
            SELECT c.asin,o.observation_json,o.observed_at,o.provider,w.document_json FROM selection_candidate c
            LEFT JOIN launch_workspace w ON w.kind='CANDIDATE' AND w.entity_id=c.id
            LEFT JOIN launch_observation o ON o.entity_id=c.id WHERE c.id=:id AND c.deleted_at IS NULL
            """).param("id",id).query((r,n)->{
            ObjectNode result=(ObjectNode)work.decode(r.getString(2));
            if(r.getTimestamp(3)!=null)result.put("observedAt",r.getTimestamp(3).toInstant().toString()).put("provider",r.getString(4));
            String asin=r.getString(1);
            if(asin==null)return result;
            var raw=latest(result,monitor.observations(Set.of(asin)).get(asin));
            if(!CandidateMarket.eligible(workspace==null?work.decode(r.getString(5)):workspace))return raw;
            var data=oalur.latest(asin).orElse(null);
            if(snapshot!=null&&data!=null)snapshot.set("oalur",data);
            return CandidateMarket.supplement(raw,asin,data);
        }).optional().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"候选不存在"));
    }
    List<Map<String,Object>> history(String id){
        return db.sql("""
            SELECT operation,note,actor_name AS author,created_at AS added FROM selection_review_log
             WHERE candidate_id=:id ORDER BY created_at DESC,id DESC LIMIT 80
            """).param("id",id).query().listOfRows();
    }
    void follow(String id,ObjectNode input,AuthenticatedActor actor){
        var origin=origin(id,true);
        String action=text(input,"action");
        require(Set.of("PARK","RESUME").contains(action),"仅支持暂不做或放回待挑选");
        long previous=db.sql("SELECT version FROM selection_followup WHERE candidate_id=:id FOR UPDATE")
            .param("id",id).query(Long.class).optional().orElse(0L);
        if(input.path("version").asLong(-1)!=origin.version()||input.path("followVersion").asLong(-1)!=previous)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"候选状态已变化，请刷新");
        if(action.equals("PARK")){
            db.sql(previous==0?
                "INSERT INTO selection_followup(candidate_id,version,parked,focus,baseline) VALUES(:id,1,TRUE,'','{}')":
                "UPDATE selection_followup SET parked=TRUE,due_date=NULL,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE candidate_id=:id")
                .param("id",id).update();
        }else clear(id);
        db.sql("INSERT INTO selection_review_log(id,candidate_id,operation,note,actor_id,actor_name) VALUES(:k,:id,:op,:note,:a,:name)")
            .param("k",UUID.randomUUID().toString()).param("id",id).param("op",action).param("note","")
            .param("a",actor.userId()).param("name",actor.displayName()).update();
    }
    void clear(String id){
        db.sql("UPDATE selection_followup SET parked=FALSE,due_date=NULL,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE candidate_id=:id AND (due_date IS NOT NULL OR parked=TRUE)").param("id",id).update();
    }

    // Resolve comparison references on the server without transferring the reference candidates.
    ObjectNode buildSnapshot(String id,JsonNode original,JsonNode transfer){
        ObjectNode root=(ObjectNode)work.blank();
        root.set("workspace",original);
        root.set("observation",observed(id,root,original));
        root.set("attachments",work.decode(work.encode(db.sql("""
            SELECT id,file_name AS name,byte_size AS size FROM launch_attachment
             WHERE kind='CANDIDATE' AND entity_id=:id ORDER BY created_at
            """).param("id",id).query().listOfRows())));
        if(transfer!=null&&!transfer.isNull()&&!transfer.isEmpty()){
            require(transfer.isObject()&&transfer.toString().length()<=20000,"请核对立项资料");
            root.set("transfer",transfer);
        }
        var refs=root.putArray("references");
        var ids=new HashSet<String>();
        for(JsonNode ref:original.path("references")){
            String key=text(ref,"id");
            require(!id.equals(key)&&ids.add(key)&&ids.size()<=5,"参考候选不能重复且最多五款");
            var brief=db.sql("""
                SELECT c.title,c.asin,c.source_url,w.document_json FROM selection_candidate c
                LEFT JOIN launch_workspace w ON w.kind='CANDIDATE' AND w.entity_id=c.id
                WHERE c.id=:id AND c.deleted_at IS NULL
                """).param("id",key).query((r,n)->{
                    var copy=(ObjectNode)work.blank();
                    copy.put("id",key).put("title",r.getString(1)).put("asin",r.getString(2)).put("sourceUrl",r.getString(3));
                    var d=work.decode(r.getString(4));
                    for(String name:List.of("imageUrl","referencePrice","rating","ratingCount","salesValue","reason","conclusion","sourceUrl"))
                        if(!text(d,name).isBlank())copy.put(name,text(d,name));
                    return copy;
                }).optional().orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"参考候选已移除，请退回并重新选择"));
            brief.set("observation",observed(key,brief,null));
            db.sql("SELECT id FROM launch_attachment WHERE entity_id=:id AND kind='CANDIDATE' AND media_type LIKE 'image/%' ORDER BY created_at,id LIMIT 1")
                .param("id",key).query(String.class).optional().ifPresent(file->brief.put("pictureId",file));
            refs.add(brief);
        }
        return root;
    }
    void rememberReferences(String id,ObjectNode root){
        if(root.path("references").isEmpty())return;
        // The caller holds the candidate row lock, including on a retry of approval.
        String project=db.sql("SELECT development_project_id FROM selection_candidate WHERE id=:id AND development_project_id IS NOT NULL")
            .param("id",id).query(String.class).single();
        var linked=new HashSet<>(db.sql("SELECT candidate_id FROM selection_project_reference WHERE project_id=:project")
            .param("project",project).query(String.class).list());
        for(JsonNode ref:root.path("references")){
            String key=text(ref,"id");
            if(linked.add(key))db.sql("INSERT INTO selection_project_reference(candidate_id,project_id) VALUES(:ref,:project)")
                .param("ref",key).param("project",project).update();
        }
    }
}
