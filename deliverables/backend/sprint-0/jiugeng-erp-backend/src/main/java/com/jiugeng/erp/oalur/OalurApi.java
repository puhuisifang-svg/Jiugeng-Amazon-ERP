package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Official gateway only. Credentials travel in the form body, bearer tokens in headers only. */
@Component @Profile("!mock")
final class OalurApi implements OalurChannel {
    private static final String GATEWAY="https://gw.oalur.com";
    private static final String DETAIL="/v2/oalur/v2/product/detail?platform=AMAZON&marketplace=US&asin=";
    private static final Pattern RANK=Pattern.compile("^(\\d+)(?:\\(.*\\))?$");
    private final ObjectMapper json;
    private final Transport transport;
    private final Clock clock;
    private final OalurBudget budget;
    record Reply(int status,String body){
        @Override public String toString(){return "[private]";}
    }
    interface Transport {Reply send(HttpRequest request)throws IOException,InterruptedException;}
    private static Transport https(){
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(7))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        return request->{
            var response=client.send(request,HttpResponse.BodyHandlers.ofString(UTF_8));
            return new Reply(response.statusCode(),response.body());
        };
    }
    @Autowired OalurApi(ObjectMapper json,OalurBudget budget){this(json,https(),Clock.systemUTC(),Objects.requireNonNull(budget));}
    OalurApi(ObjectMapper json,Transport transport,Clock clock){this(json,transport,clock,null);}
    OalurApi(ObjectMapper json,Transport transport,Clock clock,OalurBudget budget){
        this.json=json;this.transport=transport;this.clock=clock;this.budget=budget;
    }

    private static HttpRequest.Builder request(String path){
        return HttpRequest.newBuilder(URI.create(GATEWAY+path)).timeout(Duration.ofSeconds(18)).header("Accept","application/json");
    }
    private JsonNode send(HttpRequest req,String step,boolean issuing){
        // Count at the gateway, before product parsing or persistence. A single search page is one call.
        boolean business=!issuing&&!req.uri().getPath().equals("/v2/flow/access/summary");
        String ticket=business&&budget!=null?budget.reserve():null;
        boolean charged=false;
        try{
            Reply reply=exchange(req,step);
            int status=reply.status();
            JsonNode root=null;
            if(reply.body()!=null&&reply.body().length()<=4_000_000){
                try{root=json.readTree(reply.body());}
                catch(com.fasterxml.jackson.core.JsonProcessingException ignored){ /* Preserve the upstream HTTP status. */ }
            }
            String code=OalurErrors.code(root);
            if(status/100!=2||(!code.isEmpty()&&!code.equals("0")))
                throw OalurErrors.rejected(step,status,root,issuing);
            if(root==null||!root.isObject())
                throw OalurErrors.error(Failure.LAYOUT,step,status,code,"未收到有效的 JSON 对象或响应过大");
            charged=true;
            if(root.has("data"))return root.get("data");
            if(root.has("code"))throw OalurErrors.error(Failure.LAYOUT,step,status,code,"成功响应缺少 data 字段");
            return root;
        }finally{
            if(ticket!=null)budget.settle(ticket,charged);
        }
    }
    private Reply exchange(HttpRequest req,String step){
        try{
            return transport.send(req);
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
            throw network(step,"本地请求被中断");
        }catch(HttpTimeoutException e){throw network(step,"等待鸥鹭响应超时");}
        catch(javax.net.ssl.SSLException e){throw network(step,"与鸥鹭网关的 TLS 安全连接失败");}
        catch(UnknownHostException e){throw network(step,"无法解析鸥鹭网关域名");}
        catch(ConnectException e){throw network(step,"无法建立与鸥鹭网关的连接");}
        catch(IOException e){throw network(step,"与鸥鹭网关通信中断");}
    }
    private static Halt network(String step,String reason){
        return OalurErrors.error(Failure.UNAVAILABLE,step,0,"",reason);
    }
    // The caller must own the application grant. Issuance itself never retries.
    public Login issue(Application app){
        String appId=app.appId(),secret=app.secret();
        String form="app_id="+URLEncoder.encode(appId,UTF_8)+"&app_secret="+URLEncoder.encode(secret,UTF_8);
        var data=send(request("/v2/token/get").header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form,UTF_8)).build(),"获取访问令牌",true);
        String token=data.path("access_token").asText("");
        long life=data.path("expires_in").asLong(0);
        if(!valid(token)||life<=0||life>31536000)
            throw new Halt(Failure.LAYOUT,"获取访问令牌 · 返回的令牌或有效期不完整");
        return new Login(appId,token,clock.instant().getEpochSecond()+life);
    }
    static boolean valid(String token){return token!=null&&token.matches("[A-Za-z0-9._~+/=-]{32,8192}");}
    JsonNode get(Access access,String path,String step){
        var login=access.current();
        if(!valid(login.token()))throw new Halt(Failure.SESSION);
        if(login.expiresAt()>0&&clock.instant().getEpochSecond()>=login.expiresAt()){
            if(!access.renew())throw new Halt(Failure.AUTH,step+" · 令牌已过期，请重新验证");
        }
        try{return read(access.current(),path,step);}
        catch(Halt h){
            if(!h.rejectedToken||!access.renew())throw h;
            return read(access.current(),path,step);
        }
    }
    JsonNode search(Access access,String path,JsonNode body,String step){
        if(!valid(access.current().token()))throw new Halt(Failure.SESSION);
        if(access.current().expiresAt()>0&&clock.instant().getEpochSecond()>=access.current().expiresAt()&&!access.renew())throw new Halt(Failure.AUTH);
        // Only these read-only queries can be replayed after an explicit token rejection.
        for(int n=0;;n++)try{
            return send(request(path).header("Authorization","bearer "+access.current().token())
                .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString(),UTF_8)).build(),step,false);
        }catch(Halt h){if(n>0||!h.rejectedToken||!access.renew())throw h;}
    }
    private JsonNode read(Login login,String path,String step){
        return send(request(path).header("Authorization","bearer "+login.token()).GET().build(),step,false);
    }
    public Quota verify(Access login){
        JsonNode q=get(login,"/v2/flow/access/summary","查询额度");
        long invokes=q.path("invokes").asLong(-1),remaining=q.path("rest").asLong(-1);
        if(invokes<0||remaining<0)throw new Halt(Failure.LAYOUT,"查询额度 · 返回结果缺少有效的调用量或剩余额度");
        return new Quota(invokes,remaining);
    }
    static boolean matchesMarket(JsonNode data){
        return "US".equalsIgnoreCase(data.path("marketplace").asText("US"))
            &&"US".equalsIgnoreCase(data.path("region").asText("US"))
            &&"AMAZON".equalsIgnoreCase(data.path("platform").asText("AMAZON"));
    }
    static void match(String asin,JsonNode data){
        if(!asin.equalsIgnoreCase(data.path("asin").asText(""))||!matchesMarket(data))
            throw new Halt(Failure.LAYOUT,"返回的 ASIN、站点或平台与请求不符");
    }
    // Single-ASIN reverse search does not always repeat the request identity in its envelope or rows.
    private static boolean keywordIdentity(String asin,JsonNode data){
        return data.isObject()&&matchesMarket(data)&&(!data.has("asin")||asin.equalsIgnoreCase(data.path("asin").asText("")));
    }
    private static void rank(ObjectNode out,String name,JsonNode source){
        var row=source.isArray()?source.path(0):source;
        if(row.path("bsr").asInt()>0)out.set(name,row.path("bsr"));
    }
    // Amazon sometimes inserts a media experiment path in front of the same image ID.
    private static String cover(JsonNode node){
        String url=node.asText("");
        if(url.length()>1024)return "";
        return url.replaceFirst("^https://m[.]media-amazon[.]com/images/W/[a-zA-Z0-9_-]{1,180}/images/I/",
            "https://m.media-amazon.com/images/I/");
    }
    void details(ObjectNode out,JsonNode product){
        Map.of("fbaFee","fba_fee","commission","commission","growth","sale_num_growth_rate","revenue","sale_volume","sellerCount","seller_num","variants","sku_num").forEach((k,v)->{
            if(product.path(v).isNumber())out.set(k,product.get(v));
        });
        Map.of("title","title","brand","brand","price","price","rating","score",
            "ratingCount","total_rating_num","reviewCount","total_comment_num","dimensions","dimensions",
            "sales30","sale_num","parent","pasin").forEach((k,field)->{
                if(product.hasNonNull(field))out.set(k,product.get(field));
            });
        String image=cover(product.path("img"));
        if(!OalurSnapshots.allowedImage(image)&&product.path("imgs").isArray()){
            for(var item:product.path("imgs")){
                var candidate=cover(item);
                if(OalurSnapshots.allowedImage(candidate)){image=candidate;break;}
            }
        }
        if(OalurSnapshots.allowedImage(image))out.put("imageUrl",image);
        if("month".equalsIgnoreCase(product.path("amz_pub_period").asText())&&product.hasNonNull("amz_pub_sales"))
            out.put("purchases",product.get("amz_pub_sales").asText());
        rank(out,"bsr",product.path("top_bsr"));
        rank(out,"subBsr",product.path("last_bsr"));
        long listed=product.path("generate_date").asLong();
        if(listed>0&&listed<4102444800000L){
            long ms=listed<10000000000L?listed*1000:listed;
            out.put("listedAt",Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString());
        }
        var inventory=product.path("inventory_num");
        var offsale=product.path("offsale");
        if(offsale.isBoolean()&&offsale.asBoolean())out.put("availability","UNAVAILABLE");
        else if(inventory.isIntegralNumber()&&inventory.canConvertToInt()){
            // The documented value 21 means well stocked, never an exact stock count.
            if(inventory.intValue()==0)out.put("availability","UNAVAILABLE");
            else if(offsale.isBoolean()&&inventory.intValue()>0&&inventory.intValue()<=21)out.put("availability","AVAILABLE");
        }
        var dimensions=product.path("product_info").path("Product Dimensions");
        if(out.path("dimensions").asText("").isBlank()&&dimensions.isTextual())out.set("dimensions",dimensions);
        var weight=product.path("product_info").path("Item Weight");
        if(weight.isTextual())out.set("weight",weight);
        if(product.path("bullet_points").isArray())out.set("bullets",product.get("bullet_points"));
    }
    private static void position(ObjectNode item,String field,JsonNode value){
        var rank=RANK.matcher(value.asText(""));
        if(rank.matches()&&rank.group(1).length()<10){
            int index=Integer.parseInt(rank.group(1));
            if(index>0)item.put(field,index);
        }
    }
    void words(ObjectNode out,JsonNode data,String asin){
        var items=data.path("records");
        if(!items.isArray()||!keywordIdentity(asin,data))throw new Halt(Failure.LAYOUT);
        if(items.isEmpty())throw new Halt(Failure.EMPTY,"本次反查未返回搜索词");
        var list=out.putArray("keywords");
        for(JsonNode row:items){
            if(list.size()>=OalurSnapshots.KEYWORD_LIMIT)break;
            if(!keywordIdentity(asin,row)||!OalurSnapshots.validTerm(row.path("keyword")))continue;
            var item=json.createObjectNode().put("term",row.get("keyword").asText().strip());
            if(row.hasNonNull("avg_day_search"))item.set("avgDaily",row.get("avg_day_search"));
            if(row.hasNonNull("search_volume"))item.set("searchVolume",row.get("search_volume"));
            position(item,"organic",row.path("nature_rank_position"));
            position(item,"sponsored",row.path("sp_rank_position"));
            if(row.path("cpc_price").isNumber())item.set("cpc",row.get("cpc_price"));
            list.add(item);
        }
        if(list.isEmpty())throw new Halt(Failure.LAYOUT,"返回的关键词或商品标识不匹配");
    }
    private static void optional(List<String> notes,String name,Runnable load){
        try{load.run();}
        catch(Halt h){
            if(h.authentication()||h.reason==Failure.QUOTA||h.reason==Failure.RATE)throw h;
            notes.add(h.detail.startsWith(name)?h.detail:name+" · "+h.detail);
        }
    }
    public Reading lookup(Access login,String asin,Extras extras){
        if(!asin.matches("[A-Z0-9]{10}"))throw new Halt(Failure.LAYOUT);
        var out=json.createObjectNode().put("asin",asin).put("site","US");
        List<String> notes=new ArrayList<>();
        try{
            var product=get(login,DETAIL+asin+"&period=last30","商品详情");
            if(product.isNull()||product.isEmpty())notes.add("商品详情 · 近 30 天暂无结果");
            else{
                match(asin,product);
                details(out,product);
            }
        }catch(Halt h){
            if(h.reason!=Failure.EMPTY)throw h;
            // Period detail, monthly estimates and keyword coverage are independent.
            notes.add(h.detail);
        }
        if(extras.monthly())optional(notes,"月趋势",()->{
            var data=get(login,"/v2/oalur/v1/asin/sales?asin="+asin+"&region=US","月趋势");
            match(asin,data);
            if(!data.path("month_sales").isObject())throw new Halt(Failure.LAYOUT);
            out.set("monthly",data.get("month_sales"));
        });
        if(extras.dailyPoint())optional(notes,"近 1 天销量",()->{
            var day=get(login,DETAIL+asin+"&period=last1","近 1 天销量");
            match(asin,day);
            if(day.hasNonNull("sale_num"))out.set("last1",day.get("sale_num"));
        });
        if(extras.keywords())optional(notes,"关键词",()->words(out,get(login,
            "/v2/oalur/v1/asin-keywords?asin="+asin+"&region=US&page_no=1","关键词"),asin));
        return new Reading(out,String.join("，",notes));
    }
}
