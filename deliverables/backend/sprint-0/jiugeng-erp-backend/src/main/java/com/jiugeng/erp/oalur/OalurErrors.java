package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;
import java.util.List;
import java.util.regex.Pattern;
import static com.jiugeng.erp.oalur.OalurChannel.*;

/** Never persist a response, URL, exception message, or a fragment of returned credentials. */
final class OalurErrors {
    private OalurErrors(){}
    private static final Pattern CODE=Pattern.compile("-?[0-9]{1,9}|[A-Z]{1,12}(?:_[A-Z0-9]{1,12}){1,3}");
    private static final Pattern SAFE_REASON=Pattern.compile(
        "(?:当前|用户|您|该|此|本|应用|账号|账户|服务|请求|接口|调用|操作|商品|产品|参数|数据|套餐|权限|错误|白名单|区域|站点|平台|类型|范围|频率|次数|余额|额度|访问|限制|系统|上限|日|月|查询|暂时|暂|授权|正常|异常|不存在|为空|不允许|未购买|未开通|无效|有效|失败|超出|超过|已用完|已到期|过期|欠费|不足|繁忙|不可用|暂停|暂未|支持|只读|尚未|已|没有|不在|内|不|无|的|请|稍后|重试|联系|管理员|客服|和|，|。|！| )++");
    private static String safeReason(String text){
        String value=text.strip();
        // Only known API vocabulary may be quoted. Other text (including identifiers) stays local.
        return value.length()>=4&&value.length()<=48&&SAFE_REASON.matcher(value).matches()?value:"";
    }
    static String code(JsonNode root){
        if(root==null||!root.isObject())return "";
        return root.path("code").asText(root.path("error_code").asText(root.path("errorCode").asText("")));
    }
    static Halt error(Failure failure,String step,int status,String raw,String reason){
        String code=raw.isBlank()?"":CODE.matcher(raw).matches()&&raw.length()<=32?raw:"已隐藏";
        String label=step+(status>0?" · HTTP "+status:" · 未收到 HTTP 响应")
            +(code.isEmpty()?"":" · 业务码 "+code);
        return new Halt(failure,label+" · "+reason);
    }
    // Map the documented Oalur codes and recognized message meanings to locally controlled copy.
    static Halt rejected(String step,int status,JsonNode root,boolean issuing){
        String code=code(root);
        String msg=root==null?"":String.join(" ",root.path("message").asText(""),root.path("msg").asText(""),
            root.path("error_description").asText(""),root.path("error").asText("")).toLowerCase(Locale.ROOT);
        Failure failure;
        String reason=null;
        if(status==401||code.equals("401")){
            failure=Failure.AUTH;
        }else if(status==403||code.equals("403")){
            failure=Failure.PERMISSION;
            if(has(msg,"白名单","whitelist","allowlist"))reason="请求 IP 不在鸥鹭白名单内";
            else if(has(msg,"未开通","未授权","未订购","not subscribed"))reason="当前应用未开通或未获授权使用此接口";
        }else if(status==429||code.equals("429"))failure=Failure.RATE;
        else if(status==402||code.equals("402"))failure=Failure.QUOTA;
        else if(status>=500||code.equals("50500")){
            failure=Failure.UNAVAILABLE;
            reason=switch(status){case 502->"鸥鹭网关未收到有效的上游响应";case 503->"鸥鹭服务暂不可用";
                case 504->"鸥鹭网关等待上游超时";default->"鸥鹭接口内部错误";};
        }else if(status>=300&&status<400){
            failure=Failure.UNAVAILABLE;reason="网关返回重定向，已停止以保护令牌";
        }else if(code.equals("50404")||code.equals("50405")){
            failure=Failure.EMPTY;
            reason=code.equals("50405")?"该 ASIN 尚未收录到鸥鹭产品库":("商品详情".equals(step)?"近 30 天暂无详情":"本次查询暂无数据");
        }else if(code.equals("50535")){
            failure=Failure.BUSINESS;
            reason=msg.contains("关键词个数不能超过100")?"鸥鹭精准查词每批最多 100 个词":"鸥鹭判定请求参数错误";
            for(String field:List.of("marketplace","platform","asin","period","region","page_no")){
                if(msg.contains(field)){reason+="（"+field+"）";break;}
            }
        }else if(has(msg,"额度","次数不足","不足扣","余额","quota","用尽","用完"))failure=Failure.QUOTA;
        else if(has(msg,"限流","频繁","频率","rate limit","too many"))failure=Failure.RATE;
        else if(has(msg,"白名单","whitelist","allowlist")){
            failure=Failure.PERMISSION;reason="请求 IP 不在鸥鹭白名单内";
        }else if(has(msg,"未开通","未订购","没有开通","未购买","未授权","not subscribed","not enabled")){
            failure=Failure.PERMISSION;reason="当前应用未开通或未获授权使用此接口";
        }else if(has(msg,"权限","越权","授权范围","permission","forbidden","access denied"))failure=Failure.PERMISSION;
        else if(has(msg,"token","密钥","凭证","secret","鉴权","认证失败","unauthorized"))failure=Failure.AUTH;
        else if(has(msg,"暂无数据","未查询到","无此商品","asin不存在","no data","数据不存在"))failure=Failure.EMPTY;
        else if(status==404){failure=Failure.BUSINESS;reason="鸥鹭网关未找到请求的接口";}
        else if(issuing&&status==400)failure=Failure.AUTH;
        else if(status==400||has(msg,"参数","parameter","invalid argument")){
            failure=Failure.BUSINESS;reason="请求参数无效，请核对站点和查询条件";
        }else if(has(msg,"服务到期","套餐到期","服务已过期","套餐已过期")){
            failure=Failure.PERMISSION;reason="鸥鹭接口服务或套餐已过期";
        }else failure=Failure.BUSINESS;
        if((failure==Failure.BUSINESS||failure==Failure.PERMISSION)&&reason==null){
            String safe=safeReason(msg);
            if(!safe.isBlank())reason=safe;
        }
        if(issuing&&failure==Failure.AUTH)reason="鸥鹭未通过应用鉴权，请核对 AppID 和 Secret";
        Halt result=error(failure,step,status,code,reason==null?failure.message:reason);
        if(!issuing&&(status==401||(status/100==2&&code.equals("401"))))
            return new Halt(failure,result.detail,true);
        return result;
    }
    private static boolean has(String text,String... values){
        for(String value:values)if(text.contains(value))return true;
        return false;
    }
}
