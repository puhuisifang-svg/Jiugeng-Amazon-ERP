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
    public Result pending(){return pending("",null,null,0,10);}
    public Result pending(String keyword,LocalDate start,LocalDate end,int page,int size){
        var rows=jdbc.sql("SELECT id,title,owner_id,state,stage,document_json FROM development_project WHERE deleted_at IS NULL AND state IN ('DRAFT','ACTIVE') ORDER BY updated_at DESC,id").query((r,n)->{
            try{var d=json.readTree(r.getString("document_json"));String planned=d.path("endDate").asText("");String stage=r.getString("stage");return new Item(r.getString("id"),r.getString("title"),"",employees.name(r.getString("owner_id")),r.getString("state"),switch(stage){case "SAMPLE"->1;case "HANDOVER"->2;default->0;},planned.isBlank()?null:LocalDate.parse(planned),switch(stage){case "SAMPLE"->"登记样品并验收";case "HANDOVER"->"完善产品关联与交接";default->"完善并确认设计方案";},d.path("coverId").asText(""));}catch(java.io.IOException e){throw new IllegalStateException("开发资料无法读取",e);}
        }).list();
        String q=Objects.requireNonNullElse(keyword,"").toLowerCase(Locale.ROOT);var filtered=rows.stream().filter(i->(i.name()+" "+i.owner()).toLowerCase(Locale.ROOT).contains(q)).filter(i->start==null||i.endDate()!=null&&!i.endDate().isBefore(start)).filter(i->end==null||i.endDate()!=null&&!i.endDate().isAfter(end)).toList();return new Result(filtered.stream().skip((long)page*size).limit(size).toList(),filtered.size());
    }
}
