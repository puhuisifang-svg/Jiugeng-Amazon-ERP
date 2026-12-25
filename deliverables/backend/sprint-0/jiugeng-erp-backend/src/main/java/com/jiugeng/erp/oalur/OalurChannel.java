package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.function.Supplier;

interface OalurChannel {
    enum Failure {
        AUTH("访问令牌无效或已过期，请重新验证"),
        PERMISSION("请核对接口权限和 IP 白名单"),
        QUOTA("鸥鹭 API 额度不足"),
        RATE("鸥鹭请求频率超限，请稍后重试"),
        UNAVAILABLE("鸥鹭服务暂时不可用"),
        BUSINESS("鸥鹭拒绝了请求，请按业务码核对接口授权和参数"),
        EMPTY("鸥鹭未收录该商品或暂无数据"),
        LAYOUT("响应格式或商品标识与请求不符"),
        SESSION("已保存的授权无法读取，请重新验证");
        final String message;
        Failure(String message){this.message=message;}
    }
    class Halt extends RuntimeException {
        final Failure reason;
        final String detail;
        final boolean rejectedToken;
        Halt(Failure reason){this(reason,reason.message);}
        Halt(Failure reason,String detail){this(reason,detail,false);}
        Halt(Failure reason,String detail,boolean rejectedToken){
            super(reason.name());this.reason=reason;this.detail=detail;this.rejectedToken=rejectedToken;
        }
        boolean authentication(){return reason==Failure.AUTH||reason==Failure.SESSION;}
    }
    record Application(String appId,String secret){
        @Override public String toString(){return "[private]";}
    }
    // A grant can be spent once per operation, including all optional reads and the last quota check.
    final class Access {
        private Login login;
        private Supplier<Login> renewal;
        Access(Login login,Supplier<Login> renewal){this.login=login;this.renewal=renewal;}
        Login current(){return login;}
        boolean renew(){
            if(renewal==null)return false;
            var grant=renewal;
            renewal=null;
            login=grant.get();
            return true;
        }
        @Override public String toString(){return "[private]";}
    }
    record Login(String appId,String token,long expiresAt){
        Login(String appId,String token){this(appId,token,0);}
        @Override public String toString(){return "[private]";}
    }
    record Extras(boolean monthly,boolean keywords,boolean dailyPoint){
        static final Extras NONE=new Extras(false,false,false);
        int calls(){return (monthly?1:0)+(keywords?1:0)+(dailyPoint?1:0);}
    }
    record Quota(long invokes,long remaining){}
    record Reading(JsonNode data,String note,JsonNode observed){
        Reading(JsonNode data,String note){this(data,note,data);}
    }
    Quota verify(Access login);
    default Quota verify(Login login){return verify(new Access(login,null));}
    Reading lookup(Access login,String asin,Extras extras);
    default Reading lookup(Login login,String asin,Extras extras){return lookup(new Access(login,null),asin,extras);}
    default Login issue(Application app){throw new UnsupportedOperationException();}
}
