package com.jiugeng.erp.collection;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service @Profile("!mock")
public class CollectionService {
    record Schedule(String id,String kind,String targetId,String provider,boolean enabled,long version,String nextAt,String sourceStatus,int intervalDays,String localTime,String timeZone,long timingVersion,boolean manualRequested) {}
    record Job(String id,String scheduleId,long scheduleVersion,long targetVersion,String status,int attempts,String reason) {}
    record Claim(Job job,Schedule schedule,CollectionAdapter.Target target,String lease) {}
    record Source(String provider,Set<String> kinds,boolean approved) {}
    private final JdbcClient jdbc;private final TransactionTemplate tx;private final List<CollectionAdapter> adapters;private final List<CollectionTarget> targets;
    CollectionService(JdbcClient jdbc,TransactionTemplate tx,List<CollectionAdapter> adapters,List<CollectionTarget> targets){this.jdbc=jdbc;this.tx=tx;this.adapters=adapters;this.targets=targets;}
    private void lock(){jdbc.sql("SELECT id FROM collection_guard WHERE id=1 FOR UPDATE").query(Integer.class).single();}
    List<Source> sources(){return adapters.stream().map(a->new Source(a.provider(),a.kinds(),a.approved())).toList();}
    @org.springframework.beans.factory.annotation.Value("${erp.collection.watch.automatic:true}")
    private boolean watchAutomatic=true;
    boolean watchAutomatic(){return watchAutomatic;}
    public void requireWatchSource(){
        if(adapter("oalur-us","STORE").isEmpty())throw error(409,"请先连接并验证鸥鹭 API，再开始巡店");
    }
    List<Schedule> schedules(){
        // Retired per-ASIN date schedules can outnumber the shops by orders of magnitude.
        record SourceKey(String provider,String kind){}
        var ready=new HashMap<SourceKey,Boolean>();
        return jdbc.sql("SELECT * FROM collection_schedule WHERE kind<>'WATCH_NOVELTY' ORDER BY next_at,id")
            .query((r,n)->{
                var key=new SourceKey(r.getString("provider"),r.getString("kind"));
                boolean connected=ready.computeIfAbsent(key,k->adapter(k.provider(),k.kind()).isPresent());
                return new Schedule(r.getString("id"),key.kind(),r.getString("target_id"),key.provider(),
                    r.getBoolean("enabled"),r.getLong("version"),r.getTimestamp("next_at").toInstant().toString(),
                    connected?"READY":"WAITING_SOURCE",r.getInt("interval_days"),r.getString("local_time"),
                    r.getString("time_zone"),r.getLong("timing_version"),r.getBoolean("manual_requested"));
            }).list();
    }
    List<Job> jobs(){return jdbc.sql("SELECT * FROM collection_job ORDER BY created_at DESC,id LIMIT 100").query((r,n)->new Job(r.getString("id"),r.getString("schedule_id"),r.getLong("schedule_version"),r.getLong("target_version"),r.getString("status"),r.getInt("attempts"),r.getString("reason"))).list();}
    Schedule configure(String kind,String id,String provider,boolean enabled,Long version){return tx.execute(s->{
        lock();
        if("WATCH_NOVELTY".equals(kind)||("STORE".equals(kind)&&!"oalur-us".equals(provider)))throw error(409,"上新监控仅支持鸥鹭巡店");
        port(kind); if(enabled)port(kind).prepare(id);
        if(provider==null||!provider.matches("[A-Za-z0-9_-]{1,100}"))throw error(400,"来源标识无效");
        var old=schedules().stream().filter(v->v.kind().equals(kind)&&v.targetId().equals(id)).findFirst();
        if(old.isPresent()&&(version==null||old.get().version()!=version))throw error(409,"调度配置已更新");
        if(enabled&&!"STORE".equals(kind)&&adapter(provider,kind).isEmpty())throw error(409,"来源待接入或未经批准，不能启用真实采集");
        String sid=old.map(Schedule::id).orElse(UUID.randomUUID().toString());
        if(old.isEmpty())jdbc.sql("INSERT INTO collection_schedule(id,kind,target_id,provider,enabled,next_at) VALUES(:sid,:kind,:target,:provider,:enabled,:now)").param("sid",sid).param("kind",kind).param("target",id).param("provider",provider).param("enabled",enabled).param("now",Timestamp.from(Instant.now())).update();
        else jdbc.sql("UPDATE collection_schedule SET provider=:provider,enabled=:enabled,version=version+1,next_at=:now WHERE id=:sid").param("provider",provider).param("enabled",enabled).param("sid",sid).param("now",Timestamp.from(Instant.now())).update();
        if(old.isEmpty()&&kind.equals("STORE"))
            jdbc.sql("UPDATE collection_schedule SET local_time='08:00',time_zone='Asia/Shanghai',interval_days=1 WHERE id=:sid").param("sid",sid).update();
        jdbc.sql("UPDATE collection_job SET status='CANCELLED',reason='配置已变更' WHERE schedule_id=:sid AND status IN ('QUEUED','RETRY','RUNNING')").param("sid",sid).update();
        return schedules().stream().filter(v->v.id().equals(sid)).findFirst().orElseThrow();
    });}
    /** Business action: enqueue a bounded read; never performs network I/O in the request. */
    public void enqueue(String kind,String targetId){
        String preferred="STORE".equals(kind)?"oalur-us":"PRODUCT".equals(kind)&&adapter(ApifyAdapter.SOURCE,kind).isPresent()?ApifyAdapter.SOURCE:AmazonPublicAdapter.SOURCE;
        if(!"STORE".equals(kind)&&adapter(preferred,kind).isEmpty())return;
        tx.executeWithoutResult(s->{lock();var target=port(kind).prepare(targetId);
            var existing=schedules().stream().filter(v->v.kind().equals(kind)&&v.targetId().equals(targetId)).findFirst();
            if(existing.isEmpty()){
                var created=configure(kind,targetId,preferred,true,null);
                if("STORE".equals(kind)&&"READY".equals(created.sourceStatus()))
                    jdbc.sql("UPDATE collection_schedule SET manual_requested=TRUE WHERE id=:id").param("id",created.id()).update();
                return;
            }
            var schedule=existing.get();
            jdbc.sql("UPDATE collection_job SET status='CANCELLED',reason='目标设置已更新' WHERE schedule_id=:id AND target_version<>:version AND status IN ('QUEUED','RUNNING','RETRY')").param("id",schedule.id()).param("version",target.version()).update();
            if(kind.equals("STORE")&&schedule.enabled()){
                if(active(schedule.id()))return;
                jdbc.sql("UPDATE collection_schedule SET manual_requested=TRUE WHERE id=:id").param("id",schedule.id()).update();
                return;
            }
            if(!schedule.provider().equals(preferred)||!schedule.enabled()){configure(kind,targetId,preferred,true,schedule.version());return;}
            if(jdbc.sql("SELECT COUNT(*) FROM collection_job WHERE schedule_id=:id AND status IN ('QUEUED','RUNNING','RETRY')").param("id",schedule.id()).query(Long.class).single()==0)
                jdbc.sql("UPDATE collection_schedule SET manual_requested=TRUE WHERE id=:id").param("id",schedule.id()).update();
        });
    }
    record Timing(int intervalDays,String localTime,String timeZone,long version,String nextAt,boolean enabled) {}
    Timing storeTiming(String id){
        var s=schedules().stream().filter(v->v.kind().equals("STORE")&&v.targetId().equals(id)).findFirst().orElseThrow(()->error(404,"店铺尚未建立自动采集计划"));
        return new Timing(s.intervalDays(),s.localTime(),s.timeZone(),s.timingVersion(),s.nextAt(),s.enabled());
    }
    Timing saveStoreTiming(String id,Timing input){return tx.execute(status->{
        lock();
        if(input==null||input.intervalDays()<1||input.intervalDays()>30||input.localTime()==null||!input.localTime().matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")||(input.timeZone()==null||!Set.of("Asia/Shanghai","America/Los_Angeles").contains(input.timeZone())))throw error(400,"请选择1–30天的频率、有效时间和时区");
        var old=storeTiming(id);if(old.version()!=input.version())throw error(409,"采集计划已更新，请重新打开后修改");
        var now=Instant.now();var zone=ZoneId.of(input.timeZone());
        Instant anchor=now.atZone(zone).toLocalDate().atTime(LocalTime.parse(input.localTime())).atZone(zone).toInstant();
        Instant next=nextOccurrence(now,anchor,input.intervalDays(),input.localTime(),input.timeZone());
        jdbc.sql("UPDATE collection_schedule SET interval_days=:days,local_time=:time,time_zone=:zone,timing_version=timing_version+1,next_at=:next WHERE kind='STORE' AND target_id=:id")
            .param("days",input.intervalDays()).param("time",input.localTime()).param("zone",input.timeZone()).param("next",Timestamp.from(next)).param("id",id).update();
        // Timing edits affect future starts, not the version fence of an active collection.
        return storeTiming(id);
    });}
    static Instant nextOccurrence(Instant now,Instant anchor,int days,String time,String zoneName){
        ZoneId zone=ZoneId.of(zoneName);LocalDate date=anchor.atZone(zone).toLocalDate();
        long elapsed=java.time.temporal.ChronoUnit.DAYS.between(date,now.atZone(zone).toLocalDate());
        if(elapsed>0)date=date.plusDays((elapsed/days)*days);
        Instant next=date.atTime(LocalTime.parse(time)).atZone(zone).toInstant();
        while(!next.isAfter(now)){date=date.plusDays(days);next=date.atTime(LocalTime.parse(time)).atZone(zone).toInstant();}
        return next;
    }
    List<Map<String,Object>> targetStatus(String kind){return jdbc.sql("SELECT s.target_id AS targetId,s.next_at AS nextAt,s.enabled,j.status,j.reason,j.created_at AS createdAt FROM collection_schedule s LEFT JOIN collection_job j ON j.id=(SELECT j2.id FROM collection_job j2 WHERE j2.schedule_id=s.id ORDER BY j2.created_at DESC,j2.id DESC LIMIT 1) WHERE s.kind=:kind").param("kind",kind).query().listOfRows();}
    record TargetState(String targetId,String jobId,String status,String reason,Instant createdAt) {}

    // Jobs change status in place. A creation-time cursor alone loses late completions.
    List<TargetState> targetChanges(String kind,Set<String> targets,Set<String> known) {
        if(targets.isEmpty())return List.of();
        return jdbc.sql("""
            SELECT s.target_id,j.id,j.status,j.reason,j.created_at
            FROM collection_schedule s JOIN collection_job j ON j.id=(
                SELECT recent.id FROM collection_job recent WHERE recent.schedule_id=s.id
                ORDER BY recent.created_at DESC,recent.id DESC LIMIT 1)
            WHERE s.kind=:kind AND s.target_id IN (:targets)
            """).param("kind",kind).param("targets",targets)
            .query((r,n)->new TargetState(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getTimestamp(5).toInstant()))
            .list().stream().filter(row->Set.of("QUEUED","RUNNING","RETRY").contains(row.status())
                || !known.contains(row.jobId()+":"+row.status())).toList();
    }
    private boolean active(String schedule){
        return jdbc.sql("SELECT COUNT(*) FROM collection_job WHERE schedule_id=:id AND status IN ('QUEUED','RETRY','RUNNING')")
            .param("id",schedule).query(Long.class).single()>0;
    }
    /** Called periodically; network collection happens outside transactions. Leases are fenced at result commit. */
    public void tick(){
        tx.executeWithoutResult(s->{lock();Instant now=Instant.now();
            for(Schedule old:schedules())if(old.enabled()) {
                String next=old.provider();
                if(Set.of("STORE","WATCH_NOVELTY").contains(old.kind()))continue;
                if(old.provider().equals(ApifyAdapter.SOURCE)&&!old.kind().equals("PRODUCT"))next=AmazonPublicAdapter.SOURCE;
                else if(old.provider().equals(AmazonPublicAdapter.SOURCE)&&old.kind().equals("PRODUCT")&&adapter(ApifyAdapter.SOURCE,"PRODUCT").isPresent())next=ApifyAdapter.SOURCE;
                if(next.equals(old.provider()))continue;
                jdbc.sql("UPDATE collection_schedule SET provider=:provider,version=version+1,manual_requested=TRUE WHERE id=:id").param("provider",next).param("id",old.id()).update();
                jdbc.sql("UPDATE collection_job SET status='CANCELLED',reason='采集来源已调整',lease_token=NULL WHERE schedule_id=:id AND status IN ('QUEUED','RETRY','RUNNING')").param("id",old.id()).update();
            }
            jdbc.sql("UPDATE collection_job SET status=CASE WHEN attempts>=4 THEN 'FAILED' ELSE 'RETRY' END,reason='执行租约过期',available_at=:now,lease_token=NULL WHERE status='RUNNING' AND lease_until<:now").param("now",Timestamp.from(now)).update();
            for(Schedule schedule:schedules()){
                if("STORE".equals(schedule.kind())&&!watchAutomatic&&!schedule.manualRequested())continue;
                if(!schedule.enabled()||(Instant.parse(schedule.nextAt()).isAfter(now)&&!schedule.manualRequested())||!"READY".equals(schedule.sourceStatus()))continue;
                if(jdbc.sql("SELECT COUNT(*) FROM collection_job WHERE schedule_id=:id AND status IN ('QUEUED','RETRY','RUNNING')").param("id",schedule.id()).query(Long.class).single()>0)continue;
                CollectionAdapter.Target target;
                try{target=port(schedule.kind()).prepare(schedule.targetId());}catch(ResponseStatusException e){continue;}
                jdbc.sql("INSERT INTO collection_job(id,schedule_id,schedule_version,target_version,status,available_at) VALUES(:id,:sid,:version,:tv,'QUEUED',:now)")
                    .param("id",UUID.randomUUID().toString()).param("sid",schedule.id()).param("version",schedule.version()).param("tv",target.version()).param("now",Timestamp.from(now)).update();
                Instant next=Instant.parse(schedule.nextAt()).isAfter(now)?Instant.parse(schedule.nextAt()):nextOccurrence(now,Instant.parse(schedule.nextAt()),schedule.intervalDays(),schedule.localTime(),schedule.timeZone());
                jdbc.sql("UPDATE collection_schedule SET next_at=:next,manual_requested=FALSE WHERE id=:id").param("next",Timestamp.from(next)).param("id",schedule.id()).update();
            }
        });
        Claim claim=tx.execute(s->{lock();var now=Timestamp.from(Instant.now());
            var id=jdbc.sql("SELECT j.id FROM collection_job j JOIN collection_schedule s ON s.id=j.schedule_id WHERE j.status IN ('QUEUED','RETRY') AND j.available_at<=:now ORDER BY CASE WHEN s.kind='PRODUCT' THEN 0 WHEN s.kind='STORE' THEN 1 ELSE 2 END,j.available_at,j.id LIMIT 1").param("now",now).query(String.class).optional();
            if(id.isEmpty())return null;
            Job job=jdbc.sql("SELECT * FROM collection_job WHERE id=:id").param("id",id.get()).query((r,n)->new Job(r.getString("id"),r.getString("schedule_id"),r.getLong("schedule_version"),r.getLong("target_version"),r.getString("status"),r.getInt("attempts"),r.getString("reason"))).single();
            if(job==null)return null;
            Schedule schedule=schedules().stream().filter(v->v.id().equals(job.scheduleId())).findFirst().orElseThrow();
            CollectionAdapter.Target target;
            try{target=port(schedule.kind()).prepare(schedule.targetId());}catch(ResponseStatusException e){cancel(job.id());return null;}
            if(!schedule.enabled()||schedule.version()!=job.scheduleVersion()||target.version()!=job.targetVersion()){cancel(job.id());return null;}
            if(adapter(schedule.provider(),schedule.kind()).isEmpty()){cancel(job.id());return null;}
            String lease=UUID.randomUUID().toString();
            jdbc.sql("UPDATE collection_job SET status='RUNNING',attempts=attempts+1,lease_token=:lease,lease_until=:until WHERE id=:id")
                .param("id",job.id()).param("lease",lease).param("until",Timestamp.from(Instant.now().plusSeconds(leaseSeconds(schedule.provider(),schedule.kind())))).update();
            return new Claim(job,schedule,target,lease);
        });
        if(claim==null)return;
        try{
            var source=adapter(claim.schedule().provider(),claim.schedule().kind()).orElseThrow();
            var reading=port(claim.schedule().kind()).read(source,claim.target(),claim.job().id(),claim.job().attempts()>=3);
            var observation=reading.observation();
            tx.executeWithoutResult(s->{lock();if(!owns(claim))return;
                Schedule current=schedules().stream().filter(v->v.id().equals(claim.schedule().id())).findFirst().orElseThrow();
                CollectionAdapter.Target target;
                try{target=port(current.kind()).prepare(current.targetId());}catch(ResponseStatusException e){cancel(claim.job().id());return;}
                if(adapter(current.provider(),current.kind()).isEmpty()||!current.enabled()||current.version()!=claim.job().scheduleVersion()||target.version()!=claim.job().targetVersion()){cancel(claim.job().id());return;}
                if(observation==null||observation.observedAt()==null||observation.observedAt().isAfter(Instant.now().plusSeconds(60))||observation.observedAt().isBefore(Instant.parse("2000-01-01T00:00:00Z")))throw error(400,"来源观测时间无效");
                boolean partialProduct=Set.of("PRODUCT","CANDIDATE").contains(current.kind())&&Set.of(AmazonPublicAdapter.SOURCE,ApifyAdapter.SOURCE).contains(current.provider())&&"PARTIAL".equals(observation.quality());
                if((!"COMPLETE".equals(observation.quality())&&!partialProduct)||!observation.pagesComplete()){finish(claim,"PARTIAL","分页或字段不完整，保留原基线");notify(claim,"采集不完整，保留原基线");return;}
                String message=port(current.kind()).apply(target,reading.provider(),claim.job().id(),observation);
                boolean incompleteMonitor=partialProduct&&current.kind().equals("PRODUCT");
                String windowReason=reading.reason();
                finish(claim,incompleteMonitor||reading.partial()?"PARTIAL":"SUCCEEDED",incompleteMonitor?"部分字段未观测，保留其历史值；已更新本次可见字段":windowReason);if(message!=null&&!message.isBlank())notify(claim,message);
            });
        }catch(Exception e){tx.executeWithoutResult(s->{lock();if(!owns(claim))return;
            if(e instanceof CollectionAdapter.CollectionPending) {
                finish(claim,"RETRY",e.getMessage());
                jdbc.sql("UPDATE collection_job SET attempts=GREATEST(0,attempts-1),available_at=:at WHERE id=:id")
                    .param("at",Timestamp.from(Instant.now().plusSeconds(20))).param("id",claim.job().id()).update();
                return;
            }
            boolean retry=e instanceof CollectionAdapter.CollectionFailure f&&f.retryable()&&claim.job().attempts()<3;
            long delay=retry?new long[]{60,300,1800}[Math.min(claim.job().attempts(),2)]:0;
            if(e instanceof CollectionAdapter.CollectionFailure f)delay=Math.max(delay,Math.min(Math.max(0,f.retryAfterSeconds()),86400));
            finish(claim,retry?"RETRY":"FAILED",e instanceof CollectionAdapter.CollectionFailure ? e.getMessage() : "采集或契约校验失败，保留原基线");
            jdbc.sql("UPDATE collection_job SET available_at=:at WHERE id=:id").param("id",claim.job().id()).param("at",Timestamp.from(Instant.now().plusSeconds(delay))).update();
            if(!retry)notify(claim,"采集失败，请核查来源和授权");
        });}
    }
    private Optional<CollectionAdapter> adapter(String provider,String kind){if("WATCH_NOVELTY".equals(kind)||"STORE".equals(kind)&&!"oalur-us".equals(provider)||ApifyAdapter.SOURCE.equals(provider)&&!"PRODUCT".equals(kind))return Optional.empty();return adapters.stream().filter(a->a.provider().equals(provider)&&a.approved()&&a.kinds().contains(kind)).findFirst();}
    private CollectionTarget port(String kind){return targets.stream().filter(t->t.kind().equals(kind)).findFirst().orElseThrow(()->error(400,"不支持的监控对象"));}
    static long leaseSeconds(String provider,String kind){return AmazonPublicAdapter.SOURCE.equals(provider)&&"STORE".equals(kind)?AmazonPublicAdapter.STORE_LEASE_SECONDS:300;}
    private boolean owns(Claim claim){return jdbc.sql("SELECT COUNT(*) FROM collection_job WHERE id=:id AND status='RUNNING' AND lease_token=:lease AND lease_until>=:now").param("id",claim.job().id()).param("lease",claim.lease()).param("now",Timestamp.from(Instant.now())).query(Long.class).single()>0;}
    private void cancel(String id){jdbc.sql("UPDATE collection_job SET status='CANCELLED',reason='目标或配置已变更' WHERE id=:id").param("id",id).update();}
    private void finish(Claim claim,String status,String reason){jdbc.sql("UPDATE collection_job SET status=:status,reason=:reason,lease_token=NULL WHERE id=:id").param("id",claim.job().id()).param("status",status).param("reason",reason==null?null:reason.substring(0,Math.min(200,reason.length()))).update();}
    private void notify(Claim c,String message){
        String capability=c.schedule().kind().equals("STORE")?"STORE":"PRODUCT";
        var users=jdbc.sql("SELECT s.user_id FROM collection_subscription s JOIN iam_user u ON u.id=s.user_id WHERE s.enabled=TRUE AND u.status='ENABLED'").query(String.class).list();
        for(String user:users)jdbc.sql("INSERT INTO collection_notice(id,user_id,job_id,kind,target_id,message) VALUES(:id,:user,:job,:kind,:target,:message)")
            .param("id",UUID.randomUUID().toString()).param("user",user).param("job",c.job().id()).param("kind",capability).param("target",c.target().id()).param("message",message.substring(0,Math.min(200,message.length()))).update();
    }
    private ResponseStatusException error(int status,String message){return new ResponseStatusException(HttpStatus.valueOf(status),message);}
}
