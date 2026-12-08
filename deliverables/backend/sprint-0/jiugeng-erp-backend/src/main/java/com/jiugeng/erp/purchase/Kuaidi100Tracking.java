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
    record Result(String carrier,String trackingNumber,String state,String message,List<Event> events,Instant queriedAt) {}
    private record Cached(Result value,Instant expires) {}
    interface Transport { JsonNode send(String body) throws Exception; }
    private final String customer,key;
    private final ObjectMapper json;
    private final Transport transport;
    private final Map<String,Cached> cache=new ConcurrentHashMap<>();
    private final Object[] locks=new Object[16];
    static final Map<String,String> CARRIERS=Map.ofEntries(
        Map.entry("顺丰","shunfeng"),Map.entry("顺丰速运","shunfeng"),Map.entry("中通","zhongtong"),Map.entry("中通快递","zhongtong"),
        Map.entry("圆通","yuantong"),Map.entry("圆通速递","yuantong"),Map.entry("申通","shentong"),Map.entry("申通快递","shentong"),
        Map.entry("韵达","yunda"),Map.entry("韵达快递","yunda"),Map.entry("极兔","jtexpress"),Map.entry("极兔速递","jtexpress"),
        Map.entry("京东","jd"),Map.entry("京东物流","jd"),Map.entry("德邦","debangwuliu"),Map.entry("德邦物流","debangwuliu"),
        Map.entry("德邦快递","debangkuaidi"),Map.entry("邮政","youzhengguonei"),Map.entry("邮政包裹","youzhengguonei"),
        Map.entry("EMS","ems"),Map.entry("百世快递","huitongkuaidi"),Map.entry("百世快运","baishiwuliu"),
        Map.entry("安能物流","annengwuliu"),Map.entry("跨越速运","kuayue"),Map.entry("UPS","ups"),Map.entry("DHL","dhl"),Map.entry("FedEx","fedex"));
    @org.springframework.beans.factory.annotation.Autowired
    Kuaidi100Tracking(ObjectMapper json,@Value("${erp.logistics.kuaidi100.customer:}") String customer,@Value("${erp.logistics.kuaidi100.key:}") String key) {
        this(json,customer,key,http(json));
    }
    Kuaidi100Tracking(ObjectMapper json,String customer,String key,Transport transport) {
        this.json=json;this.customer=customer;this.key=key;this.transport=transport;
        Arrays.setAll(locks,i->new Object());
    }
    private static Transport http(ObjectMapper json) {
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
        return body->{
            var request=HttpRequest.newBuilder(URI.create("https://poll.kuaidi100.com/poll/query.do")).timeout(Duration.ofSeconds(15))
                .header("Content-Type","application/x-www-form-urlencoded; charset=UTF-8").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofByteArray());
            {
                if(response.statusCode()!=200)throw new IllegalStateException("Provider unavailable");
                byte[] bytes=response.body();
                if(bytes.length>1_048_576)throw new IllegalStateException("Response too large");
                return json.readTree(bytes);
            }
        };
    }
    Result query(String carrier,String number,String override,String phone) {
        number=number==null?"":number.trim();phone=phone==null?"":phone.trim();
        if(!number.matches("[A-Za-z0-9-]{1,32}"))throw error(400,"TRACKING_NUMBER_INVALID","请先填写有效物流单号；图片运单暂不能查询轨迹");
        String carrierName=carrier==null?"":carrier.trim();
        String code=override==null||override.isBlank()?CARRIERS.getOrDefault(carrierName,carrierName.toLowerCase(Locale.ROOT)):override;
        if(!CARRIERS.containsValue(code))throw error(400,"TRACKING_CARRIER_REQUIRED","请选择快递公司；专线物流可能尚未接入快递100");
        if(!phone.isEmpty()&&!phone.matches("(?:[0-9]{4}|[0-9]{11})"))throw error(400,"TRACKING_PHONE_INVALID","请填写寄件人或收件人手机号后4位，或完整手机号");
        if(code.equals("shunfeng")&&phone.isEmpty())throw error(400,"TRACKING_PHONE_REQUIRED","顺丰查询需要寄件人或收件人手机号后4位");
        if(customer.isBlank()||key.isBlank())throw error(503,"TRACKING_NOT_CONFIGURED","物流查询尚未配置，请联系管理员");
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
                Result result=parse(response,carrier,number);
                if(cache.size()>=512)cache.clear();
                cache.put(cacheKey,new Cached(result,Instant.now().plusSeconds(600)));
                return result;
            } catch(PurchaseException e) { throw e; }
            catch(InterruptedException e) {Thread.currentThread().interrupt();throw error(503,"TRACKING_UNAVAILABLE","物流查询已中断，请稍后重试");}
            catch(Exception e) {throw error(503,"TRACKING_UNAVAILABLE","物流服务暂时不可用，请稍后重试");}
        }
    }
    static Result parse(JsonNode root,String carrier,String number) {
        String status=root.path("status").asText(root.path("returnCode").asText());
        if(!status.equals("200")) {
            if(status.equals("500"))return new Result(carrier,number,"暂无轨迹","暂未查到物流轨迹，请核对单号或稍后再查",List.of(),Instant.now());
            String hint=switch(status) {
                case "400","503" -> "物流查询授权校验失败，请联系管理员检查配置";
                case "401" -> "暂不支持该快递公司，请重新选择或联系物流商";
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
        return new Result(carrier,number,state,events.isEmpty()?"暂未查到物流轨迹":"",List.copyOf(events),Instant.now());
    }
    private static String encode(String text){return URLEncoder.encode(text,StandardCharsets.UTF_8);}
    private static PurchaseException error(int status,String code,String message){return new PurchaseException(status,code,message);}
}
