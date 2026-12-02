package com.jiugeng.erp.development;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.util.Map;
@RestController @Profile("!mock")
class RetiredDevelopmentController {
    @RequestMapping({"/api/v1/product-development","/api/v1/product-development/**","/api/v1/development/workbench","/api/v1/development/workbench/**"})
    ResponseEntity<Map<String,String>> retired(){return ResponseEntity.status(410).body(Map.of("message","旧版新品开发已停用，请刷新并进入新版新品开发"));}
}
