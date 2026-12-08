package com.jiugeng.erp.collection;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component @Profile("!mock")
class ApifyRuns {
    record Run(String id,String state,Instant createdAt,boolean fresh) {}
    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    ApifyRuns(JdbcClient jdbc,TransactionTemplate tx){this.jdbc=jdbc;this.tx=tx;}
    Run reserve(String job,String actor,BigDecimal maximum,BigDecimal daily) {
        return tx.execute(status->{
            jdbc.sql("SELECT id FROM collection_guard WHERE id=1 FOR UPDATE").query(Integer.class).single();
            var old=jdbc.sql("SELECT run_id,state,created_at FROM collection_external_run WHERE job_id=:job").param("job",job)
                .query((r,n)->new Run(r.getString(1),r.getString(2),r.getTimestamp(3).toInstant(),false)).optional();
            if(old.isPresent())return old.get();
            var start=LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
            var used=jdbc.sql("SELECT COALESCE(SUM(reserved_usd),0) FROM collection_external_run WHERE created_at>=:start")
                .param("start",Timestamp.from(start)).query(BigDecimal.class).single();
            if(maximum.signum()<=0||daily.signum()<=0||used.add(maximum).compareTo(daily)>0)
                throw new CollectionAdapter.CollectionFailure("今日采集预算预留已达保护上限（已预留 US$"+used.toPlainString()+"，上限 US$"+daily.toPlainString()+"）；这不代表账户余额耗尽，可调整日限额或 UTC 次日重试",false,0);
            jdbc.sql("INSERT INTO collection_external_run(job_id,actor,reserved_usd,state) VALUES(:job,:actor,:cost,'STARTING')")
                .param("job",job).param("actor",actor).param("cost",maximum).update();
            return new Run(null,"STARTING",Instant.now(),true);
        });
    }
    void started(String job,String run){jdbc.sql("UPDATE collection_external_run SET run_id=:run,state='STARTED' WHERE job_id=:job").param("run",run).param("job",job).update();}
    void state(String job,String state){jdbc.sql("UPDATE collection_external_run SET state=:state WHERE job_id=:job").param("state",state).param("job",job).update();}
}
