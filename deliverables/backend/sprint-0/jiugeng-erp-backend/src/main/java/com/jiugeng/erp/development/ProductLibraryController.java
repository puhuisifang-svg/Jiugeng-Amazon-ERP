package com.jiugeng.erp.development;

import com.jiugeng.erp.iam.AuthenticatedActor;
import java.io.IOException;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("!mock")
@RequestMapping("/api/v1/products/{productId}/library")
class ProductLibraryController {
    private final ProductLibrary service;
    ProductLibraryController(ProductLibrary service){this.service=service;}
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> reject(ResponseStatusException ex){return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message",Objects.requireNonNullElse(ex.getReason(),"资料操作失败")));}
    @ExceptionHandler(IOException.class)
    ResponseEntity<?> failed(){return ResponseEntity.status(503).body(Map.of("message","文件读取或保存失败，请核对格式并重试。"));}
    @GetMapping @PreAuthorize("hasAuthority('products.read')")
    Object get(@PathVariable String productId){return service.read(productId);}
    @PostMapping @PreAuthorize("hasAuthority('products.write') and hasAuthority('products.read')")
    Object command(@PathVariable String productId,@RequestBody ProductLibrary.Request request,@AuthenticationPrincipal AuthenticatedActor actor,Authentication auth) throws IOException{
        if("IMPORT_LISTING".equals(request.action())&&!auth.getAuthorities().stream().map(a->a.getAuthority()).toList()
                .containsAll(List.of("development.read","development.write","development.review")))
            throw new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,"补带上架草稿需要开发和验收权限");
        return service.command(productId,request,actor);
    }
    @PostMapping(value="/files",consumes="application/octet-stream")
    @PreAuthorize("hasAuthority('products.write') and hasAuthority('products.read')")
    Object upload(@PathVariable String productId,@RequestParam String name,jakarta.servlet.http.HttpServletRequest request,@AuthenticationPrincipal AuthenticatedActor actor) throws IOException{
        return Map.of("id",service.upload(productId,name,request.getInputStream(),actor));
    }
    @GetMapping("/files/{id}") @PreAuthorize("hasAuthority('products.read')")
    Object binary(@PathVariable String productId,@PathVariable String id,@RequestParam(defaultValue="false") boolean thumbnail,
                  @RequestParam(defaultValue="false") boolean download,org.springframework.security.core.Authentication auth)throws IOException{
        var data=service.binary(productId,id,thumbnail);
        boolean safe=data.media().startsWith("image/")||data.media().equals("application/pdf")||data.media().equals("video/mp4");
        if(!safe&&auth.getAuthorities().stream().noneMatch(a->a.getAuthority().equals("development.download")))
            throw new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,"下载源稿需开发文件下载权限");
        return VisualDevelopmentController.binary(data.path(),safe?data.media():"application/octet-stream",data.name(),download||!safe);
    }
}
