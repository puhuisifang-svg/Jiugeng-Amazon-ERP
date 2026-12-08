package com.jiugeng.erp.purchase;

import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service @Profile("!mock")
class Kuaidi100Tracking {
    record Event(String time,String context) {}
    record Result(String carrier,String carrierCode,String trackingNumber,String state,String message,List<Event> events,Instant queriedAt) {}
    record Carrier(String code,String name) {}
    record Identification(List<Carrier> candidates,String message,boolean autoFill) {}
    interface Detector { JsonNode detect(String body) throws Exception; }
    private record Cached(Result value,Instant expires) {}
    private record CachedIdentification(Identification value,Instant expires) {}
    private final Map<String,CachedIdentification> identifications=new ConcurrentHashMap<>();
    private final Object[] identificationLocks=new Object[16];
    interface Transport { JsonNode send(String body) throws Exception; }
    private final String customer,key;
    private final ObjectMapper json;
    private final Transport transport;
    private final Detector detector;
    private final Map<String,Cached> cache=new ConcurrentHashMap<>();
    private final Object[] locks=new Object[16];
    static final Map<String,String> CARRIERS=Map.ofEntries(
        Map.entry("顺丰","shunfeng"),Map.entry("顺丰速运","shunfeng"),Map.entry("中通","zhongtong"),Map.entry("中通快递","zhongtong"),
        Map.entry("圆通","yuantong"),Map.entry("圆通速递","yuantong"),Map.entry("申通","shentong"),Map.entry("申通快递","shentong"),
        Map.entry("韵达","yunda"),Map.entry("韵达快递","yunda"),Map.entry("极兔","jtexpress"),Map.entry("极兔速递","jtexpress"),
        Map.entry("京东","jd"),Map.entry("京东物流","jd"),Map.entry("德邦","debangwuliu"),Map.entry("德邦物流","debangwuliu"),
        Map.entry("德邦快递","debangkuaidi"),Map.entry("邮政","youzhengguonei"),Map.entry("邮政包裹","youzhengguonei"),
        Map.entry("EMS","ems"),Map.entry("百世快递","huitongkuaidi"),Map.entry("百世快运","baishiwuliu"),
        Map.entry("优速","youshuwuliu"),Map.entry("优速快递","youshuwuliu"),Map.entry("优速物流","youshuwuliu"),Map.entry("安能","annengwuliu"),Map.entry("安能快运","annengwuliu"),Map.entry("安能物流","annengwuliu"),Map.entry("一米滴答","yimidida"),Map.entry("壹米滴答","yimidida"),Map.entry("一米滴答物流","yimidida"),Map.entry("中通快运","zhongtongkuaiyun"),Map.entry("顺丰快运","shunfengkuaiyun"),Map.entry("跨越速运","kuayue"),Map.entry("UPS","ups"),Map.entry("DHL","dhl"),Map.entry("FedEx","fedex"));
    @org.springframework.beans.factory.annotation.Autowired
    Kuaidi100Tracking(ObjectMapper json,@Value("${erp.logistics.kuaidi100.customer:}") String customer,@Value("${erp.logistics.kuaidi100.key:}") String key) {
        this(json,customer,key,http(json),body->send(json,"https://www.kuaidi100.com/autonumber/auto",body));
    }
    Kuaidi100Tracking(ObjectMapper json,String customer,String key,Transport transport) {
        this(json,customer,key,transport,body->json.createArrayNode());
    }
    Kuaidi100Tracking(ObjectMapper json,String customer,String key,Transport transport,Detector detector) {
        this.json=json;this.customer=customer;this.key=key;this.transport=transport;this.detector=detector;
        Arrays.setAll(locks,i->new Object());Arrays.setAll(identificationLocks,i->new Object());
    }
    private static Transport http(ObjectMapper json) {
        return body->send(json,"https://poll.kuaidi100.com/poll/query.do",body);
    }
    private static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    private static JsonNode send(ObjectMapper json,String url,String body) throws Exception {
        var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
            .header("Content-Type","application/x-www-form-urlencoded; charset=UTF-8").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response=CLIENT.send(request,HttpResponse.BodyHandlers.ofInputStream());
        try(var stream=response.body()) {
            if(response.statusCode()!=200)throw new IllegalStateException("Provider unavailable");
            byte[] bytes=stream.readNBytes(1_048_577);
            if(bytes.length>1_048_576)throw new IllegalStateException("Response too large");
            return json.readTree(bytes);
        }
    }
    static String carrierCode(String name) {
        String value=name==null?"":name.replaceAll("\\s+","").trim();
        String mapped=CARRIERS.get(value);
        if(mapped!=null)return mapped;
        String lower=value.toLowerCase(Locale.ROOT);
        return CARRIERS.containsValue(lower)?lower:"";
    }
    static String carrierName(String code,String fallback) {
        return switch(code) {
            case "yimidida"->"壹米滴答";case "annengwuliu"->"安能物流";
            default->CARRIERS.entrySet().stream().filter(e->e.getValue().equals(code)).map(Map.Entry::getKey).sorted(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder())).findFirst().orElse(fallback);
        };
    }
    Identification identify(String number) {
        number=number==null?"":number.trim();validateNumber(number);configured();
        synchronized(identificationLocks[Math.floorMod(number.hashCode(),identificationLocks.length)]) {
            var cached=identifications.get(number);
            if(cached!=null&&cached.expires().isAfter(Instant.now()))return cached.value();
            var result=identifyUncached(number);
            if(identifications.size()>=512)identifications.clear();
            identifications.put(number,new CachedIdentification(result,Instant.now().plusSeconds(result.candidates().isEmpty()?60:600)));
            return result;
        }
    }
    private Identification identifyUncached(String number) {
        try {
            JsonNode response=detector.detect("num="+encode(number)+"&key="+encode(key));
            if(response.isArray()) {
                var candidates=new LinkedHashMap<String,Carrier>();
                for(JsonNode row:response) {
                    String code=row.path("comCode").asText(),name=row.path("name").asText();
                    if(code.matches("[a-z0-9_-]{1,40}")&&!name.isBlank()&&name.length()<=100)candidates.putIfAbsent(code,new Carrier(code,name));
                    if(candidates.size()>=10)break;
                }
                if(!candidates.isEmpty())return new Identification(List.copyOf(candidates.values()),"由快递100猜测，请核对物流公司",candidates.size()==1);
            }
            // Some query accounts lack the standalone auto-number entitlement.
            // A number-only trace is still a candidate: numbers can overlap across carriers.
            Result result=query("",number,null,null);
            if(!result.carrierCode().isBlank()&&!result.events().isEmpty())return new Identification(List.of(new Carrier(result.carrierCode(),result.carrier())),"快递100按单号匹配到候选公司，单号可能重复，请核对后选择",false);
            return new Identification(List.of(),"暂未识别到物流公司，可手动填写后保存",false);
        } catch(PurchaseException e){throw e;}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw error(503,"TRACKING_UNAVAILABLE","识别已中断，可手动填写物流公司");}
        catch(Exception e){throw error(503,"TRACKING_UNAVAILABLE","暂时无法识别，可手动填写物流公司");}
    }
    private void configured(){if(customer.isBlank()||key.isBlank())throw error(503,"TRACKING_NOT_CONFIGURED","物流查询尚未配置，请联系管理员");}
    private static void validateNumber(String number){if(!number.matches("[A-Za-z0-9-]{1,64}"))throw error(400,"TRACKING_NUMBER_INVALID","请先填写有效物流单号；图片运单暂不能查询轨迹");}
    Result query(String carrier,String number,String override,String phone) {
        number=number==null?"":number.trim();phone=phone==null?"":phone.trim();
        validateNumber(number);
        String carrierName=carrier==null?"":carrier.trim();
        String code="auto".equals(override)?"":override==null||override.isBlank()?carrierCode(carrierName):override.trim();
        if(!code.isEmpty()&&!code.matches("[a-z0-9_-]{1,40}"))throw error(400,"TRACKING_CARRIER_INVALID","物流公司编码无效，请重新选择");
        if(!phone.isEmpty()&&!phone.matches("(?:[0-9]{4}|[0-9]{11})"))throw error(400,"TRACKING_PHONE_INVALID","请填写寄件人或收件人手机号后4位，或完整手机号");
        if(code.equals("shunfeng")&&phone.isEmpty())throw error(400,"TRACKING_PHONE_REQUIRED","顺丰查询需要寄件人或收件人手机号后4位");
        configured();
        String cacheKey=code+":"+number+":"+phone;
        synchronized(locks[Math.floorMod(cacheKey.hashCode(),locks.length)]) {
            Cached previous=cache.get(cacheKey);
            if(previous!=null&&previous.expires().isAfter(Instant.now()))return previous.value();
            try {
                var param=json.createObjectNode().put("com",code).put("num",number).put("show","0").put("order","desc").put("resultv2","0");
                if(!phone.isEmpty())param.put("phone",phone);
                String data=json.writeValueAsString(param);
                String sign=HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("MD5").digest((data+key+customer).getBytes(StandardCharsets.UTF_8)));
                JsonNode response=transport.send("customer="+encode(customer)+"&sign="+sign+"&param="+encode(data));
                Result result=parse(response,carrierName(code,carrierName),number);
                if(code.isEmpty()&&!result.events().isEmpty())result=new Result(result.carrier(),result.carrierCode(),number,result.state(),"按单号自动匹配的物流公司可能有误，请核对公司与轨迹；不符时可修改查询条件",result.events(),result.queriedAt());
                if(cache.size()>=512)cache.clear();
                cache.put(cacheKey,new Cached(result,Instant.now().plusSeconds(result.events().isEmpty()?60:600)));
                return result;
            } catch(PurchaseException e) { throw e; }
            catch(InterruptedException e) {Thread.currentThread().interrupt();throw error(503,"TRACKING_UNAVAILABLE","物流查询已中断，请稍后重试");}
            catch(Exception e) {throw error(503,"TRACKING_UNAVAILABLE","物流服务暂时不可用，请稍后重试");}
        }
    }
    static Result parse(JsonNode root,String carrier,String number) {
        String status=root.path("status").asText(root.path("returnCode").asText());
        if(!status.equals("200")) {
            if(status.equals("500"))return new Result(carrier,carrierCode(carrier),number,"暂无轨迹","暂未查到物流轨迹，请核对单号或稍后再查",List.of(),Instant.now());
            String hint=switch(status) {
                case "400","503" -> "物流查询授权校验失败，请联系管理员检查配置";
                case "401" -> "暂不支持该快递公司，请重新选择或联系物流商";
                case "702" -> "暂未识别到物流公司，请手动选择后查询";
                case "408" -> "手机号校验未通过，请填写寄件人或收件人的正确号码";
                case "403","601" -> "物流查询权限不足或额度已用完，请联系管理员";
                case "504" -> "物流查询频率受限，请24小时后再试";
                case "501","502" -> "物流服务暂时无法处理请求，请稍后重试";
                default -> "快递100暂时无法提供该运单轨迹，请稍后重试";
            };
            throw error(502,"TRACKING_PROVIDER_ERROR",hint);
        }
        if(!root.path("data").isArray())throw error(502,"TRACKING_INVALID_RESPONSE","物流服务返回异常，请稍后重试");
        if(root.hasNonNull("nu")&&!number.equalsIgnoreCase(root.path("nu").asText()))throw error(502,"TRACKING_INVALID_RESPONSE","物流结果与当前单号不一致，请稍后重试");
        var events=new ArrayList<Event>();
        for(JsonNode item:root.path("data")) {
            String context=item.path("context").asText();
            if(!context.isBlank())events.add(new Event(item.path("ftime").asText(item.path("time").asText()),context.substring(0,Math.min(2000,context.length()))));
            if(events.size()>=200)break;
        }
        String state=switch(root.path("state").asText()) {
            case "0" -> "运输中";case "1" -> "已揽收";case "2" -> "物流异常";case "3" -> "已签收";case "4" -> "退签";case "5" -> "派送中";case "6" -> "退回中";case "7" -> "转投";case "10" -> "待清关";case "11" -> "清关中";case "12" -> "已清关";case "13" -> "清关异常";case "14" -> "拒签";default -> "物流动态";
        };
        String code=root.path("com").asText(carrierCode(carrier));
        if(!code.matches("[a-z0-9_-]{1,40}"))code=carrierCode(carrier);
        return new Result(carrierName(code,code.isBlank()?carrier:code),code,number,state,events.isEmpty()?"暂未查到物流轨迹":"",List.copyOf(events),Instant.now());
    }
    private static String encode(String text){return URLEncoder.encode(text,StandardCharsets.UTF_8);}
    private static PurchaseException error(int status,String code,String message){return new PurchaseException(status,code,message);}
}
