package com.jiugeng.erp.development;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @Profile("!mock") @RequestMapping("/api/v1/development/projects")
class VisualDevelopmentController {
    final VisualDevelopment work;final DevelopmentFiles files;final DevelopmentExports exports;
    VisualDevelopmentController(VisualDevelopment work,DevelopmentFiles files,DevelopmentExports exports){this.work=work;this.files=files;this.exports=exports;}
    @ExceptionHandler(ResponseStatusException.class) ResponseEntity<Map<String,String>> error(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("message",Objects.requireNonNullElse(e.getReason(),"操作失败")));}
    @ExceptionHandler(IOException.class) ResponseEntity<Map<String,String>> io(){return ResponseEntity.status(503).body(Map.of("message","文件暂时不可用，请保留当前内容后重试"));}
    @GetMapping @PreAuthorize("hasAuthority('development.read')")
    Map<String,Object> list(@RequestParam(defaultValue="")String q,@RequestParam(defaultValue="")String state,@RequestParam(defaultValue="")String owner,@RequestParam(defaultValue="")String market,@RequestParam(defaultValue="")String stage,@RequestParam(defaultValue="updated")String sort,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return work.list(q,state,owner,market,stage,sort,page,size);}
    @PostMapping("/candidate-progress") @PreAuthorize("hasAuthority('development.read') and hasAuthority('selection.read')")
    Object progress(@RequestBody List<String> ids){
        VisualDevelopment.check(ids.size()<=200,"请分批读取开发进度");
        if(ids.isEmpty())return List.of();
        return work.database().sql("""
            SELECT p.id,p.title,p.state,p.stage,p.document_json,u.display_name,
              (SELECT COUNT(*) FROM development_style_handover h WHERE h.project_id=p.id) AS linked,
              (SELECT COUNT(*) FROM development_record f WHERE f.project_id=p.id AND f.kind='SAMPLE' AND f.state='RECEIVED') AS pending
            FROM development_project p LEFT JOIN iam_user u ON u.id=p.owner_id
            WHERE p.id IN (:ids) AND p.deleted_at IS NULL
            """).param("ids",ids).query((r,n)->{
            var doc=work.decode(r.getString("document_json"));
            int total=doc.path("styles").size(),done=doc.path("finalSamples").size(),linked=r.getInt("linked");
            String phase=switch(r.getString("state")){
                case "PAUSED" -> "已暂缓";case "TERMINATED" -> "已终止";case "COMPLETED" -> "已完成";
                default -> linked>=total&&total>0?"已建档":r.getInt("pending")>0?"待验收":done>linked?"待建档":
                    r.getString("stage").equals("SAMPLE")?"打样中":doc.path("analysis").path("confirmed").asText().equals("yes")?"设计中":"待分析";
            };
            return Map.of("id",r.getString("id"),"title",r.getString("title"),"owner",Objects.toString(r.getString("display_name"),""),
                "phase",phase,"total",total,"accepted",Math.max(done,linked),"linked",linked);
        }).list();
    }
    @GetMapping("/employees") @PreAuthorize("hasAuthority('development.read')") Object employees(){return work.directory().active();}
    @GetMapping("/candidate/{id}") @PreAuthorize("hasAuthority('development.read')") Object candidate(@PathVariable String id){return Map.of("id",work.projectForCandidate(id).orElse(""));}
    @GetMapping("/{id}") @PreAuthorize("hasAuthority('development.read')") Object get(@PathVariable String id){return work.detail(id);}
    @PostMapping @PreAuthorize("hasAuthority('development.write')") @Transactional
    Object create(@RequestBody ObjectNode input,@AuthenticationPrincipal AuthenticatedActor actor){return Map.of("id",work.create(input,VisualDevelopment.text(input,"requestId"),actor,null));}
    @PostMapping("/{id}/commands") @PreAuthorize("hasAuthority('development.write')")
    Object command(@PathVariable String id,@RequestBody VisualDevelopment.Command c,@AuthenticationPrincipal AuthenticatedActor actor,Authentication auth){return work.command(id,c,actor,auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("development.review")));}
    @PostMapping("/{id}/uploads") @PreAuthorize("hasAuthority('development.write')") Object begin(@PathVariable String id,@RequestBody DevelopmentFiles.Upload input,@AuthenticationPrincipal AuthenticatedActor actor)throws IOException{return files.begin(id,input,actor);}
    @GetMapping("/{id}/uploads/{file}") @PreAuthorize("hasAuthority('development.write')") Object upload(@PathVariable String id,@PathVariable String file,@AuthenticationPrincipal AuthenticatedActor actor){work.project(id,false);var f=files.file(id,file);VisualDevelopment.check(f.actorId().equals(actor.userId()),"只能恢复自己的上传");return f;}
    @PutMapping(value="/{id}/uploads/{file}",consumes="application/octet-stream") @PreAuthorize("hasAuthority('development.write')") Object chunk(@PathVariable String id,@PathVariable String file,@RequestParam long offset,jakarta.servlet.http.HttpServletRequest request,@AuthenticationPrincipal AuthenticatedActor actor)throws IOException{byte[] bytes=request.getInputStream().readNBytes(4*1024*1024+1);return files.chunk(id,file,offset,bytes,actor);}
    @PostMapping("/{id}/uploads/{file}/complete") @PreAuthorize("hasAuthority('development.write')") Object finish(@PathVariable String id,@PathVariable String file,@AuthenticationPrincipal AuthenticatedActor actor)throws IOException{return files.finish(id,file,actor);}
    @PutMapping("/{id}/files/{file}") @PreAuthorize("hasAuthority('development.write')") Object metadata(@PathVariable String id,@PathVariable String file,@RequestBody ObjectNode input,@AuthenticationPrincipal AuthenticatedActor actor){files.metadata(id,file,input,actor);return work.detail(id);}
    @GetMapping("/{id}/files/{file}/thumbnail") @PreAuthorize("hasAuthority('development.read')")
    ResponseEntity<FileSystemResource> thumb(@PathVariable String id,@PathVariable String file,org.springframework.web.context.request.WebRequest request)throws IOException{
        String etag="\"dev-thumb-"+file+"\"";
        var image=files.thumbnail(id,file,etag,request);
        var response=ResponseEntity.status(image==null?304:200).eTag(etag).varyBy("Authorization")
            .header("Cache-Control","private, no-cache, must-revalidate")
            .header("X-Content-Type-Options","nosniff").header("Content-Security-Policy","sandbox");
        if(image==null)return response.build();
        return response
            .header("Content-Disposition","inline; filename=\"preview.jpg\"")
            .contentType(MediaType.IMAGE_JPEG).contentLength(Files.size(image)).body(new FileSystemResource(image));
    }
    @GetMapping("/{id}/files/{file}/preview") @PreAuthorize("hasAuthority('development.read')") ResponseEntity<FileSystemResource> preview(@PathVariable String id,@PathVariable String file)throws IOException{var f=files.file(id,file);VisualDevelopment.check(f.mediaType().startsWith("image/")||f.mediaType().equals("application/pdf")||f.mediaType().equals("video/mp4"),"源稿请下载后使用设计软件打开");return binary(files.ready(id,file,false),f.mediaType(),f.name(),false);}
    @GetMapping("/{id}/files/{file}/download") @PreAuthorize("hasAuthority('development.download')") ResponseEntity<FileSystemResource> download(@PathVariable String id,@PathVariable String file)throws IOException{var f=files.file(id,file);return binary(files.ready(id,file,false),"application/octet-stream",f.name(),true);}
    @PostMapping("/{id}/exports") @PreAuthorize("hasAuthority('development.export')") Object export(@PathVariable String id,@AuthenticationPrincipal AuthenticatedActor actor)throws IOException{return Map.of("id",exports.queue(id,actor));}
    @GetMapping("/{id}/exports/{job}") @PreAuthorize("hasAuthority('development.export')") Object exportState(@PathVariable String id,@PathVariable String job){work.project(id,false);return work.entry(id,job,"EXPORT");}
    @GetMapping("/{id}/exports/{job}/download") @PreAuthorize("hasAuthority('development.export')") ResponseEntity<FileSystemResource> exportFile(@PathVariable String id,@PathVariable String job)throws IOException{work.project(id,false);var e=work.entry(id,job,"EXPORT");VisualDevelopment.check(e.state().equals("READY"),"交接包尚未生成");return binary(files.path(job,".zip"),"application/zip","新品开发交接包.zip",true);}
    static ResponseEntity<FileSystemResource> binary(java.nio.file.Path path,String type,String name,boolean attachment)throws IOException{return ResponseEntity.ok().contentLength(Files.size(path)).contentType(MediaType.parseMediaType(type)).header("Cache-Control","private, no-store").header("X-Content-Type-Options","nosniff").header("Content-Security-Policy","sandbox").header("Content-Disposition",(attachment?ContentDisposition.attachment():ContentDisposition.inline()).filename(name,java.nio.charset.StandardCharsets.UTF_8).build().toString()).body(new FileSystemResource(path));}
}
