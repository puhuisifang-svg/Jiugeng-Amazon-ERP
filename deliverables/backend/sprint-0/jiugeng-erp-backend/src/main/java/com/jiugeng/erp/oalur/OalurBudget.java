package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.JsonNode;
import com.jiugeng.erp.iam.AuditTrail;
import com.jiugeng.erp.iam.AuthenticatedActor;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Per-database business quota. Never derive ERP usage from an AppID shared with other systems. */
@Service @Profile("!mock")
class OalurBudget {
    record Balance(long total,long consumed,long requests,long reserved,long remaining,long revision,Instant startedAt) {}
    static final class Exhausted extends OalurChannel.Halt {
        Exhausted(){super(OalurChannel.Failure.QUOTA,"九更ERP额度不足，请在「设置 → 鸥鹭额度设置」调整总额度后重试");}
    }
    private final JdbcClient db;
    private final AuditTrail audit;
    private final TransactionTemplate independent;
    OalurBudget(JdbcClient db,PlatformTransactionManager manager,AuditTrail audit){
        this.db=db;
        this.audit=audit;
        independent=new TransactionTemplate(manager);
        independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    Balance current(){
        return db.sql("""
            SELECT allowance,consumed,requests,revision,started_at,
                (SELECT COUNT(*) FROM oalur_erp_hold WHERE expires_at>:now) AS pending
            FROM oalur_erp_quota WHERE id=1
            """).param("now",Instant.now().getEpochSecond()).query((r,n)->{
                long total=r.getLong("allowance"),consumed=r.getLong("consumed"),reserved=r.getLong("pending");
                return new Balance(total,consumed,r.getLong("requests"),reserved,total-consumed-reserved,
                    r.getLong("revision"),r.getTimestamp("started_at").toInstant());
            }).single();
    }

    private void lock(){
        db.sql("SELECT id FROM oalur_erp_quota WHERE id=1 FOR UPDATE").query(Integer.class).single();
    }

    // Neither the database lock nor a transaction is held during HTTP. A crashed caller's
    // reservation expires well after the gateway timeout, without erasing completed charges.
    String reserve(){
        return independent.execute(tx->{
            lock();
            long now=Instant.now().getEpochSecond();
            db.sql("DELETE FROM oalur_erp_hold WHERE expires_at<=:now").param("now",now).update();
            if(current().remaining()<=0)throw new Exhausted();
            String ticket=UUID.randomUUID().toString();
            db.sql("INSERT INTO oalur_erp_hold(ticket,expires_at) VALUES(:id,:expiry)")
                .param("id",ticket).param("expiry",now+300).update();
            db.sql("UPDATE oalur_erp_quota SET requests=requests+1 WHERE id=1").update();
            return ticket;
        });
    }

    void settle(String ticket,boolean charged){
        independent.executeWithoutResult(tx->{
            lock();
            int present=db.sql("DELETE FROM oalur_erp_hold WHERE ticket=:id AND expires_at>:now")
                .param("id",ticket).param("now",Instant.now().getEpochSecond()).update();
            if(present==1&&charged)db.sql("UPDATE oalur_erp_quota SET consumed=consumed+1 WHERE id=1").update();
        });
    }

    Balance configure(JsonNode input,AuthenticatedActor actor){
        var total=input.path("total");
        var revision=input.path("revision");
        if(!total.isIntegralNumber()||!total.canConvertToLong()||total.asLong()<0||total.asLong()>999_999_999L
                ||!revision.isIntegralNumber()||!revision.canConvertToLong()||revision.asLong()<0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"总额度须为 0 至 999,999,999 的整数，请核对后重试");
        return independent.execute(tx->{
            lock();
            var old=current();
            if(old.revision()!=revision.longValue())
                throw new ResponseStatusException(HttpStatus.CONFLICT,"额度设置已被修改，请刷新后重新确认");
            if(total.longValue()<old.consumed()+old.reserved())
                throw new ResponseStatusException(HttpStatus.CONFLICT,"总额度不能低于已消耗与查询中预留的额度之和，请刷新后重试");
            if(old.total()==total.longValue())return old;
            db.sql("UPDATE oalur_erp_quota SET allowance=:n, revision=revision+1 WHERE id=1")
                .param("n",total.longValue()).update();
            audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),
                "OALUR_QUOTA_UPDATE","OALUR_ERP_QUOTA","1",true,
                Map.of("total",old.total()),Map.of("total",total.longValue()),"调整当前环境的鸥鹭总额度"));
            return current();
        });
    }
}
