package com.jiugeng.erp.collection;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Paid runs are persisted before polling, so a retry never starts another paid run. */
@Component @Profile("!mock")
class ApifyAdapter implements CollectionAdapter {
    static final String SOURCE="apify-amazon-us";
    static final String PRODUCT_ACTOR="jaybird~amazon-product-data-scraper", STORE_ACTOR="igview-owner~amazon-seller-products-scraper";
    private final ObjectMapper json;
    private final ApifyRuns runs;
    private final String token;
    private final boolean enabled;
    private final BigDecimal dailyLimit,productLimit,storeLimit;
    private final int storePages;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
    ApifyAdapter(ObjectMapper json,ApifyRuns runs,@Value("${erp.collection.apify.token:}") String token,
        @Value("${erp.collection.apify.enabled:false}") boolean enabled,@Value("${erp.collection.apify.daily-limit-usd:1}") BigDecimal dailyLimit,
        @Value("${erp.collection.apify.product-limit-usd:0.03}") BigDecimal productLimit,@Value("${erp.collection.apify.store-limit-usd:0.50}") BigDecimal storeLimit,
        @Value("${erp.collection.apify.store-pages:3}") int storePages) {
        this.json=json;this.runs=runs;this.token=token;this.enabled=enabled;this.dailyLimit=dailyLimit;this.productLimit=productLimit;this.storeLimit=storeLimit;this.storePages=Math.max(1,Math.min(100,storePages));
    }
    public String provider(){return SOURCE;}
    public Set<String> kinds(){return Set.of("PRODUCT","STORE");}
    public boolean approved(){return enabled&&!token.isBlank();}
    public Observation collect(Target target){throw failure("Apify采集缺少任务标识，未发起付费请求",false);}
    @Override public Observation collect(Target target,String jobId) {
        if(!approved())throw failure("Apify尚未配置或已停用",false);
        if(!kinds().contains(target.kind()))throw failure("Apify仅支持产品监控和上新监控的店铺采集",false);
        boolean store=target.kind().equals("STORE");
        if(!target.key().matches(store?"[A-Z0-9]{5,30}":"[A-Z0-9]{10}"))throw failure("亚马逊商品或店铺标识无效",false);
        String actor=store?STORE_ACTOR:PRODUCT_ACTOR;
        BigDecimal limit=store?storeLimit:productLimit;
        var saved=runs.reserve(jobId,actor,limit,dailyLimit);
        String runId=saved.id();
        if(runId==null) {
            if(!saved.fresh())throw failure("上次Apify启动结果待核实，为避免重复扣费未重新启动，请管理员核对运行记录",false);
            ObjectNode input=json.createObjectNode();
            if(store)input.put("seller_id",target.key()).put("country","US").put("language","en_US").put("sort_by","NEWEST").put("max_pages",storePages);
            else { input.putArray("startUrls").addObject().put("url","https://www.amazon.com/dp/"+target.key());input.put("includeNotFound",true).put("canaryMode",false); }
            // No automatic POST retries: a timeout may mean the provider has already started billing.
            try {
                JsonNode started=request("POST","/acts/"+actor+"/runs?timeout=600&memory="+(store?"4096":"512")+"&maxTotalChargeUsd="+limit.toPlainString(),input);
                runId=identifier(started.path("data").path("id").asText());
                runs.started(jobId,runId);
            } catch(Exception e) {
                runs.state(jobId,"START_UNCERTAIN");
                if(e instanceof CollectionFailure f)throw f;
                throw failure("Apify启动结果待核实，未自动重复发起，请管理员核对运行记录",false);
            }
        }
        if(saved.createdAt().isBefore(Instant.now().minusSeconds(900)))throw failure("Apify采集超时，请核对该任务运行记录；原数据已保留",false);
        JsonNode run=request("GET","/actor-runs/"+identifier(runId)+"?waitForFinish=20",null).path("data");
        String status=run.path("status").asText();
        if(Set.of("READY","RUNNING","TIMING-OUT","ABORTING").contains(status))throw new CollectionPending();
        if(!status.equals("SUCCEEDED")) {
            runs.state(jobId,status.isBlank()?"FAILED":status);
            throw failure("Apify任务未完成（"+(Set.of("FAILED","TIMED-OUT","ABORTED").contains(status)?status:"异常状态")+"），原数据已保留",false);
        }
        String dataset=identifier(run.path("defaultDatasetId").asText());
        JsonNode items=request("GET","/datasets/"+dataset+"/items?format=json&clean=true&limit=10001",null);
        if(!items.isArray()||items.isEmpty()||items.size()>10000)throw failure("Apify未返回有效商品集合，原数据已保留",false);
        Instant observed;
        try{observed=Instant.parse(run.path("finishedAt").asText());}catch(Exception e){throw failure("Apify返回的采集时间无效",false);}
        var result=store?storeObservation(json,target.key(),items,observed):productObservation(json,target.key(),items,observed);
        runs.state(jobId,"SUCCEEDED");
        return result;
    }
    private JsonNode request(String method,String path,JsonNode body) {
        try {
            var builder=HttpRequest.newBuilder(URI.create("https://api.apify.com/v2"+path)).timeout(Duration.ofSeconds(35)).header("Authorization","Bearer "+token).header("Accept","application/json");
            if(method.equals("POST"))builder.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));else builder.GET();
            var response=client.send(builder.build(),HttpResponse.BodyHandlers.ofByteArray());
            {
                int status=response.statusCode();
                if(status==401||status==403)throw failure("Apify令牌无效、已过期或缺少采集器权限，请联系管理员",false);
                if(status==402)throw failure("Apify账户额度不足，请联系管理员",false);
                if(status<200||status>=300)throw failure("Apify服务暂不可用（HTTP "+status+"），原数据已保留",method.equals("GET")&&(status==429||status>=500));
                byte[] data=response.body();
                if(data.length>8_388_608)throw failure("Apify结果过大，原数据已保留",false);
                return json.readTree(data);
            }
        }catch(CollectionFailure e){throw e;}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw failure("Apify请求中断，原数据已保留",method.equals("GET"));}
        catch(Exception e){throw failure("Apify连接失败，原数据已保留",method.equals("GET"));}
    }
    static Observation productObservation(ObjectMapper json,String asin,JsonNode items,Instant at) {
        if(items.size()!=1)throw failure("Apify商品结果数量异常，原数据已保留",false);
        JsonNode item=items.get(0);
        if(!asin.equals(item.path("asin").asText()))throw failure("Apify返回的ASIN与监控目标不一致",false);
        if(!item.path("statusMessage").asText().equals("FOUND")||item.path("title").asText().isBlank())
            throw failure("本次未能读取商品详情，可能被拦截或商品暂不可用；原数据已保留",false);
        ObjectNode fields=json.createObjectNode();
        copy(fields,item,"title","title",2000);copy(fields,item,"brand","brand",200);
        JsonNode images=item.path("imageUrls");
        if(images.isArray()) {
            var urls=new java.util.LinkedHashSet<String>();
            for(JsonNode image:images)if(image.isTextual()&&validImage(image.asText()))urls.add(image.asText());
            if(!urls.isEmpty()) {
                fields.put("imageUrl",urls.iterator().next());
                var gallery=fields.putArray("imageUrls");urls.forEach(gallery::add);
            }
        }
        JsonNode features=item.path("features");
        if(features.isArray()&&!features.isEmpty()) {var bullets=fields.putArray("bullets");for(int i=0;i<Math.min(5,features.size());i++)if(features.get(i).isTextual())bullets.add(shorten(features.get(i).asText(),2000));}
        if(item.path("price").isNumber()&&Set.of("USD","$").contains(item.path("currency").asText()))price(fields,item.path("price").asText());
        String availability=item.path("availability").asText().toLowerCase(Locale.ROOT);
        if(availability.contains("currently unavailable")||availability.contains("out of stock"))fields.put("availability","UNAVAILABLE");
        else if(availability.contains("in stock"))fields.put("availability","AVAILABLE");
        if(item.path("rating").asDouble()>0)copy(fields,item,"rating","rating",1000);
        if(item.path("reviewCount").asLong()>0||!item.path("reviewCountText").asText().isBlank())copy(fields,item,"reviewCount","ratingCount",1000);
        JsonNode details=item.path("productDetails");
        if(details.isObject())details.fields().forEachRemaining(e->detail(fields,e.getKey(),e.getValue().asText()));
        if(item.path("aboutProduct").isArray())for(JsonNode detail:item.path("aboutProduct"))detail(fields,detail.path("label").asText(),detail.path("value").asText());
        // Missing fields are not null/zero: merge only observations into the previous baseline.
        return new Observation(at,"PARTIAL",true,fields);
    }
    private static void detail(ObjectNode fields,String label,String value) {
        if(value.isBlank())return;
        String key=label.replaceAll("[^A-Za-z]","").toLowerCase(Locale.ROOT);
        switch(key){case "datefirstavailable"->fields.put("listedAt",shorten(value,1000));case "brand","brandname"->fields.put("brand",shorten(value,200));case "productdimensions","packagedimensions","itemdimensionslxwxh"->fields.put("dimensions",shorten(value,1000));case "itemweight"->fields.put("weight",shorten(value,1000));default->{}}
    }
    static Observation storeObservation(ObjectMapper json,String seller,JsonNode items,Instant at) {
        ObjectNode fields=json.createObjectNode();var products=fields.putArray("products");var seen=new HashSet<String>();
        for(JsonNode item:items) {
            String asin=item.path("asin").asText(),title=item.path("product_title").asText("").strip();
            if(!seller.equals(item.path("seller_id").asText())||!asin.matches("[A-Z0-9]{10}"))throw failure("Apify店铺商品数据不完整或来源不符，原数据已保留",false);
            if(!seen.add(asin))continue;
            ObjectNode product=products.addObject().put("asin",asin).put("title",title.isBlank()?asin:shorten(title,300));
            String image=item.path("product_photo").asText("");if(validImage(image))product.put("imageUrl",image);
            if(item.path("currency").asText().equals("USD"))price(product,item.path("product_price").asText());
            String count=item.path("product_num_ratings").asText("").strip();
            if(count.matches("[0-9]{1,9}"))product.put("ratingCount",Integer.parseInt(count));
            if(product.path("ratingCount").asInt(-1)!=0)copy(product,item,"product_star_rating","rating",100);
        }
        if(products.isEmpty())throw failure("Apify店铺商品集合为空，原数据已保留",false);
        // NEWEST is a bounded discovery window, never proof of complete seller inventory or delisting.
        fields.put("inventoryComplete",false).put("pageCount",1).put("itemCount",products.size()).put("coverage","APIFY_NEWEST_WINDOW");
        return new Observation(at,"COMPLETE",true,fields);
    }
    private static void price(ObjectNode fields,String text){try{var value=new BigDecimal(text.replace("$","").replace(",","").trim());if(value.signum()>=0&&value.compareTo(new BigDecimal("999999999.99"))<=0){fields.put("price",value.setScale(2,RoundingMode.HALF_UP));fields.put("currency","USD");}}catch(NumberFormatException ignored){}}
    private static void copy(ObjectNode to,JsonNode from,String key,String name,int limit){JsonNode value=from.get(key);if(value!=null&&!value.isNull()&&value.isValueNode()&&!value.asText().isBlank())to.put(name,shorten(value.asText(),limit));}
    private static String shorten(String text,int length){return text.substring(0,Math.min(length,text.length()));}
    private static boolean validImage(String image){try{var uri=URI.create(image);return image.length()<=2000&&"https".equals(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null;}catch(Exception e){return false;}}
    private static String identifier(String id){if(id==null||!id.matches("[A-Za-z0-9]{1,100}"))throw failure("Apify返回的任务标识无效",false);return id;}
    private static CollectionFailure failure(String message,boolean retry){return new CollectionFailure(message,retry,60);}
}
