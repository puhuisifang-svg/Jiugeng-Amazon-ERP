package com.jiugeng.erp.development;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import static com.jiugeng.erp.development.VisualDevelopment.*;

/** Derive field badges from applied selections. Never expose another user's task or its answers. */
final class AnalysisOrigins {
    private AnalysisOrigins(){}
    private static final Map<String,String> INTAKE=Map.of("reason","decision","conclusion","improvement","simpleRiskNote","risk");
    private static final List<String> EDITABLE=List.of("source","marketEvidence","cost","decision","improvement","risk");

    static Map<String,String> candidate(VisualDevelopment projects,String id,long version,JsonNode snapshot) {
        Map<String,String> fields=new LinkedHashMap<>();
        projects.database().sql("""
            SELECT t.id,t.answer_json,t.selected_json,r.snapshot_json,w.document_json
              FROM development_codex_task t
              JOIN launch_revision r ON r.kind='CANDIDATE' AND r.entity_id=:id
               AND r.version=t.revision+1 AND r.actor_id=t.actor_id AND r.action='SAVE'
              JOIN launch_workspace w ON w.kind=r.kind AND w.entity_id=r.entity_id AND (:history=1 OR w.version=:version) AND (:version=0 OR r.version<=:version)
             WHERE t.subject_id=:subject AND t.kind='analysis' AND t.state='APPLIED'
               AND t.answer_json IS NOT NULL AND t.selected_json IS NOT NULL
             ORDER BY r.version DESC,t.closed_at DESC
            """).param("id",id).param("history",snapshot!=null?1:0).param("version",version).param("subject","candidate:"+id)
            .query((rs,n)->{
                var original=projects.decode(rs.getString("answer_json"));
                var picked=projects.decode(rs.getString("selected_json"));
                var saved=projects.decode(rs.getString("snapshot_json")).path("document");
                var live=snapshot!=null?snapshot:projects.decode(rs.getString("document_json"));
                for(String key:List.of("reason","conclusion","simpleRiskNote","comparison")){
                    if(fields.containsKey(key)||!picked.path(key).isTextual()||!original.path(key).isTextual())continue;
                    String value=text(saved,key);
                    if(value.isBlank()||text(live,key).isBlank())continue;
                    // Older saves lack the marker, so only exact matches are attributable.
                    String marker=text(saved,"codexAdopted_"+key);
                    if(marker.isBlank()?!value.equals(text(picked,key)):!marker.equals(rs.getString("id")))continue;
                    if(snapshot!=null&&!text(live,"codexAdopted_"+key).isBlank()
                        &&!text(live,"codexAdopted_"+key).equals(rs.getString("id")))continue;
                    if(snapshot!=null&&version==0&&marker.isBlank()&&!value.equals(text(live,key)))continue;
                    fields.put(key,!value.equals(text(live,key))?"REVISED":
                        value.equals(text(original,key))?"AI":"AI_EDITED");
                }
                return n;
            }).list();
        return fields;
    }

    static ObjectNode inherited(VisualDevelopment projects, ObjectNode doc) {
        var result=projects.mapper().createObjectNode();
        String id=text(doc,"sourceCandidateId");
        if(id.isEmpty()||text(doc,"sourceSnapshot").isEmpty())return result;
        var snapshot=projects.decode(text(doc,"sourceSnapshot"));
        var workspace=snapshot.path("workspace");
        if(!workspace.isObject())return result;
        var sources=candidate(projects,id,snapshot.path("candidateVersion").asLong(),workspace);
        INTAKE.forEach((before,after)->{
            String current=text(doc.path("analysis"),after),original=text(workspace,before);
            if(current.isBlank()||!sources.containsKey(before))return;
            boolean same=current.equals(original)||after.equals("risk")&&current.equals("候选初判 "+original);
            result.put(after,same?sources.get(before):"REVISED");
        });
        return result;
    }

    static void save(VisualDevelopment projects,Project project,ObjectNode data,ObjectNode analysis,ObjectNode doc,String actor){
        var previous=doc.has("analysisOrigins")?doc.path("analysisOrigins"):inherited(projects,doc);
        var next=doc.putObject("analysisOrigins");
        Set<String> tasks=new HashSet<>();
        for(String key:EDITABLE){
            String value=text(analysis,key);
            if(value.isEmpty())continue;
            String marker=text(data,"codexAdopted_"+key);
            if(!marker.isEmpty())tasks.add(marker);
            if(previous.has(key))next.put(key,value.equals(text(doc.path("analysis"),key))?text(previous,key):"REVISED");
        }
        if(tasks.isEmpty())return;
        projects.database().sql("""
            SELECT id,answer_json,selected_json FROM development_codex_task
             WHERE id IN (:ids) AND subject_id=:project AND actor_id=:actor AND revision=:revision
               AND kind='analysis' AND style_id='' AND state='APPLIED'
               AND selected_json IS NOT NULL AND answer_json IS NOT NULL
            """).param("ids",tasks).param("project",project.id()).param("actor",actor).param("revision",project.revision())
            .query((rs,n)->{
                var answer=projects.decode(rs.getString("answer_json"));
                var selected=projects.decode(rs.getString("selected_json"));
                for(String key:EDITABLE){
                    if(!rs.getString("id").equals(text(data,"codexAdopted_"+key))||!selected.hasNonNull(key)||!answer.hasNonNull(key))continue;
                    String value=text(analysis,key);
                    if(!value.isEmpty())next.put(key,value.equals(text(answer,key))?"AI":"AI_EDITED");
                }
                return n;
            }).list();
    }
}
