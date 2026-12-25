package com.jiugeng.erp.development;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiugeng.erp.iam.EmployeeDirectory;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Public, lightweight home projection of the new visual development model. */
@Service
public class DevelopmentWorklist {
    final JdbcClient jdbc;final ObjectMapper json;final EmployeeDirectory employees;
    public DevelopmentWorklist(JdbcClient jdbc,ObjectMapper json,EmployeeDirectory employees){this.jdbc=jdbc;this.json=json;this.employees=employees;}
    public record Item(String id,String name,String number,String owner,String state,Integer stage,LocalDate endDate,String remark,String coverId){}
    public record Result(List<Item> items,long total){}
    public record FactoryItem(String id,String projectId,String name,String coverId,String remark,
                              LocalDate endDate,String number,String owner){}
    /** Keep the production register independent from the actionable shop-floor queue. */
    public List<FactoryItem> factory(){
        record Row(String id,String project,String title,String owner,String kind,String state,
                   com.fasterxml.jackson.databind.JsonNode data,String deadline,String pinned){}
        var rows=jdbc.sql("""
            SELECT r.id,p.id AS project_id,p.title,p.owner_id,r.kind,r.state,r.document_json,p.document_json AS project_doc
              FROM development_project p JOIN development_record r ON r.project_id=p.id
             WHERE p.deleted_at IS NULL AND p.state='ACTIVE'
               AND ((r.kind='SAMPLE' AND r.state='SENT') OR (r.kind='DESIGN' AND r.state IN ('CONFIRMED','HISTORICAL'))
                    OR r.kind='ANNOTATION')
               AND EXISTS (SELECT 1 FROM development_record s
                             WHERE s.project_id=p.id AND s.kind='SAMPLE' AND s.state='SENT')
             ORDER BY r.created_at,r.id
            """).query((r,n)->{
                try{
                    String kind=r.getString("kind");
                    var data=json.readTree(r.getString("document_json"));
                    String deadline="",pinned="";
                    if("SAMPLE".equals(kind)){
                        var doc=json.readTree(r.getString("project_doc"));
                        deadline=doc.path("endDate").asText("");
                        pinned=doc.path("styleDesignIds").path(data.path("styleId").asText("")).asText("");
                    }
                    return new Row(r.getString("id"),r.getString("project_id"),r.getString("title"),r.getString("owner_id"),
                            kind,r.getString("state"),data,deadline,pinned);
                }catch(java.io.IOException e){throw new IllegalStateException("无法读取打样单",e);}
            }).list();
        Map<String,String> latest=new HashMap<>();
        Set<String> confirmed=new HashSet<>(),waiting=new HashSet<>(),replied=new HashSet<>();
        for(Row row:rows){
            if("DESIGN".equals(row.kind())){
                confirmed.add(row.id());
                if("CONFIRMED".equals(row.state()))latest.put(row.project(),row.id());
            }
            if("ANNOTATION".equals(row.kind())&&row.data().hasNonNull("sampleId")){
                var sample=row.data().path("sampleId").asText();
                if("OPEN".equals(row.state()))waiting.add(sample);
                else if("RESOLVED".equals(row.state())&&!row.data().hasNonNull("acknowledgedAt"))replied.add(sample);
            }
        }
        Map<String,String> owners=new HashMap<>();
        return rows.stream().filter(r->"SAMPLE".equals(r.kind())&&r.data().path("factoryOrder").asBoolean()
                &&confirmed.contains(r.data().path("designId").asText())
                &&r.data().path("designId").asText().equals(r.pinned().isBlank()?latest.get(r.project()):r.pinned())).map(r->{
            var doc=r.data();
            var status=waiting.contains(r.id())?"等设计答复":replied.contains(r.id())?"答复待确认":
                    doc.hasNonNull("startedAt")?"制作中":"待开始";
            var version="第 "+doc.path("round").asInt()+" 轮 · 图纸 V"+doc.path("designVersion").asInt();
            return new FactoryItem(r.id(),r.project(),r.title()+" · "+doc.path("styleName").asText(),
                    doc.path("previewIds").path(0).asText(""),status,
                    r.deadline().isBlank()?null:LocalDate.parse(r.deadline()),version,
                    owners.computeIfAbsent(r.owner(),employees::name));
        }).toList();
    }
    public Result pending(){return pending("",null,null,0,10);}
    public Result pending(String keyword,LocalDate start,LocalDate end,int page,int size){
        var rows=jdbc.sql("SELECT id,title,owner_id,state,stage,document_json FROM development_project WHERE deleted_at IS NULL AND state IN ('DRAFT','ACTIVE') ORDER BY updated_at DESC,id").query((r,n)->{
            try{var d=json.readTree(r.getString("document_json"));String planned=d.path("endDate").asText("");String stage=r.getString("stage");return new Item(r.getString("id"),r.getString("title"),"",employees.name(r.getString("owner_id")),r.getString("state"),switch(stage){case "SAMPLE"->1;case "HANDOVER"->2;default->0;},planned.isBlank()?null:LocalDate.parse(planned),switch(stage){case "SAMPLE"->"登记样品并验收";case "HANDOVER"->"完善产品关联与交接";default->"完善并确认设计方案";},d.path("coverId").asText(""));}catch(java.io.IOException e){throw new IllegalStateException("开发资料无法读取",e);}
        }).list();
        String q=Objects.requireNonNullElse(keyword,"").toLowerCase(Locale.ROOT);var filtered=rows.stream().filter(i->(i.name()+" "+i.owner()).toLowerCase(Locale.ROOT).contains(q)).filter(i->start==null||i.endDate()!=null&&!i.endDate().isBefore(start)).filter(i->end==null||i.endDate()!=null&&!i.endDate().isAfter(end)).toList();return new Result(filtered.stream().skip((long)page*size).limit(size).toList(),filtered.size());
    }
}
