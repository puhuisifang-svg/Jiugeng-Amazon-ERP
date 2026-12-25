package com.jiugeng.erp.oalur;

import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
/** Each business module decides which US ASINs it can contribute. */
public interface OalurTargets {
    int MONITOR = 1, CANDIDATE = 2;
    record Target(String asin,String title,String image) {
        public Target(String asin,String title){this(asin,title,"");}
    }
    static String primaryImage(JsonNode fields){
        String url=fields.path("imageUrl").asText("").strip();
        if(url.matches("https?://[^ ]+"))return url;
        if(fields.path("imageUrls").isArray())for(var image:fields.path("imageUrls")){
            String value=image.asText("").strip();
            if(value.matches("https?://[^ ]+"))return value;
        }
        return "";
    }
    int scope();
    List<Target> targets();
    default List<Target> matching(Collection<String> ids){
        return targets().stream().filter(t->ids.contains(t.asin())).toList();
    }
}
