package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.JsonNode;
import com.jiugeng.erp.iam.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static com.jiugeng.erp.oalur.OalurChannel.*;

@Service @Profile("!mock")
class OalurSync {
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    private final JdbcClient db;
    private final List<OalurTargets> sources;
    private final OalurSnapshots snapshots;
    private final TransactionTemplate tx;
    private final OalurChannel api;
    private final OalurVault vault;
    private final AuditTrail audit;
    private final OalurPool pool;
    Access marketAccess(){
        var c=config(false);
        check("READY".equals(c.connection)&&c.sealed!=null,"请先验证鸥鹭应用");
        return access(c.sealed,c.accessKind);
    }
    int estimate(OalurPool.Mode mode){
        var s=config(false).settings;
        var queries=new ArrayList<MarketQuery>();
        var selected=targets(s.monitoring,s.candidates);
        selected.forEach((a,src)->queries.addAll(pool.requests(a,(src.mask&2)!=0?s.extras():Extras.NONE)));
        int fallback=selected.entrySet().stream().mapToInt(e->pool.archiveEstimate(e.getKey(),e.getValue().title,e.getValue().image)).sum();
        return pool.estimate(queries,mode)+fallback;
    }
    private final AtomicBoolean busy=new AtomicBoolean();
    OalurSync(JdbcClient db,List<OalurTargets> sources,OalurSnapshots snapshots,TransactionTemplate tx,
              OalurChannel api,OalurVault vault,AuditTrail audit){
        this(db,sources,snapshots,tx,api,vault,audit,null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    OalurSync(JdbcClient db,List<OalurTargets> sources,OalurSnapshots snapshots,TransactionTemplate tx,
              OalurChannel api,OalurVault vault,AuditTrail audit,OalurPool pool){
        this.pool=pool;
        this.db=db;this.sources=sources;this.snapshots=snapshots;this.tx=tx;
        this.api=api;this.vault=vault;this.audit=audit;
    }
    record Settings(boolean automatic,int hour,boolean monitoring,boolean candidates,long revision,
                    boolean monthly,boolean keywords,boolean dailyPoint){
        Extras extras(){return new Extras(monthly,keywords,dailyPoint);}
    }
    record Status(Settings settings,String account,String connection,String verifiedAt,String completedAt,
                  boolean installed,Run run,Long invokes,Long remaining,String quotaAt,String accessKind,String keyState){}
    record Run(String id,String started,String finished,String kind,String state,String detail,int total,int done,
               int sales,int partial,int empty,int skipped,int failed,int warnings,String channel){}
    record Item(String asin,String title,String image,int scope,String state,String note,JsonNode data){}
    record Page(int total,int candidateCount,List<Item> items){}
    private record Work(String id,String token,String sealed,String accessKind,Extras extras){
        @Override public String toString(){return "[private work]";}
    }
    private record Task(String asin,int mask){}
    private record Source(String title,String image,int mask){}
    private record Config(Settings settings,String account,String connection,String verified,String completed,String day,
                          String sealed,Long invokes,Long remaining,String quotaAt,String accessKind,boolean hasApplication){
        @Override public String toString(){return "[private config]";}
    }
    private Config config(boolean lock){
        return db.sql("""
            SELECT c.automatic,c.sync_hour,c.monitor_scope,c.candidate_scope,c.revision,a.app_hint,a.connection,a.verified_at,a.completed_at,a.plan_day,
              a.access_sealed,a.access_kind,a.invokes,a.remaining,a.quota_at,a.monthly,a.keywords,a.daily_point,
              a.sealed IS NOT NULL AS has_application
            FROM oalur_config c JOIN oalur_api a ON a.id=c.id WHERE c.id=1
            """+(lock?" FOR UPDATE":"")).query((r,n)->
            new Config(new Settings(r.getBoolean("automatic"),r.getInt("sync_hour"),r.getBoolean("monitor_scope"),
                r.getBoolean("candidate_scope"),r.getLong("revision"),r.getBoolean("monthly"),r.getBoolean("keywords"),r.getBoolean("daily_point")),
                r.getString("app_hint"),r.getString("connection"),r.getString("verified_at"),r.getString("completed_at"),
                r.getString("plan_day"),r.getString("access_sealed"),r.getObject("invokes",Long.class),
                r.getObject("remaining",Long.class),r.getString("quota_at"),r.getString("access_kind"),r.getBoolean("has_application"))).single();
    }
    List<Run> runs(int limit){return runs(limit,false);}
    private List<Run> runs(int limit,boolean apiOnly){
        return db.sql("""
          SELECT r.*,(SELECT COUNT(*) FROM oalur_task t WHERE t.run_id=r.id) amount,
          (SELECT COUNT(*) FROM oalur_task t WHERE t.run_id=r.id AND t.state<>'PENDING') processed,
          (SELECT COUNT(*) FROM oalur_task t WHERE t.run_id=r.id AND t.state='DONE') sales,
          (SELECT COUNT(*) FROM oalur_task t WHERE t.run_id=r.id AND t.state='PARTIAL') incomplete,
          (SELECT COUNT(*) FROM oalur_task t WHERE t.run_id=r.id AND t.state='EMPTY') no_data,
          (SELECT COUNT(*) FROM oalur_task t WHERE t.run_id=r.id AND t.state='SKIPPED') skipped,
          (SELECT COUNT(*) FROM oalur_task t WHERE t.run_id=r.id AND t.state='FAILED') failures,
          (SELECT COUNT(*) FROM oalur_task t WHERE t.run_id=r.id AND t.state='DONE' AND t.note IS NOT NULL AND t.note<>'复用本地数据，未请求鸥鹭') warnings
          FROM oalur_run r
          """+(apiOnly?" WHERE r.channel='API'":"")+" ORDER BY r.started_at DESC LIMIT :lim")
            .param("lim",limit).query((r,n)->new Run(r.getString("id"),r.getString("started_at"),r.getString("finished_at"),
            r.getString("trigger_kind"),r.getString("state"),r.getString("detail"),r.getInt("amount"),r.getInt("processed"),
            r.getInt("sales"),r.getInt("incomplete"),r.getInt("no_data"),r.getInt("skipped"),r.getInt("failures"),r.getInt("warnings"),r.getString("channel"))).list();
    }
    Status status(){
        var c=config(false);
        String state=keyState(c);
        return new Status(c.settings,c.account,c.connection,c.verified,c.completed,installed()&&!"RESTORE".equals(state),
            runs(1,true).stream().findFirst().orElse(null),c.invokes,c.remaining,c.quotaAt,c.accessKind,state);
    }
    private String keyState(Config c){
        if(installed()){
            try{
                if(c.sealed!=null)vault.open(c.sealed);
                if("APP".equals(c.accessKind)&&c.hasApplication)storedApplication();
            }catch(Halt unreadable){return "RESTORE";}
        }
        return vault.state(c.hasApplication||c.sealed!=null||!"UNBOUND".equals(c.connection));
    }
    void initializeKey(long revision,AuthenticatedActor actor){
        tx.executeWithoutResult(t->{
            var c=config(true);
            check(c.settings.revision==revision,"配置已变化，请刷新后重试");
            check("NEW".equals(keyState(c)),"已有密钥或绑定记录，不能重新生成。请核对原密钥。");
            check(!busy.get()&&!Set.of("RUNNING","QUEUED").contains(active().orElse("")),"正在同步或验证，请稍后再试");
            db.sql("UPDATE oalur_config SET revision=revision+1 WHERE id=1").update();
            log(actor,"OALUR_KEY_INIT","初始化本环境的鸥鹭加密密钥");
            try{vault.initialize();}
            catch(java.io.IOException|SecurityException|UnsupportedOperationException ex){
                throw new ResponseStatusException(HttpStatus.CONFLICT,"无法初始化密钥，请检查服务器私有目录权限或配置独立密钥文件，勿覆盖已有文件。");
            }
        });
    }
    boolean watchReady(){
        var c=config(false);
        return installed()&&"READY".equals(c.connection)&&c.sealed!=null;
    }
    private boolean installed(){return vault.ready();}
    private static void check(boolean ok,String why){
        if(!ok)throw new ResponseStatusException(HttpStatus.CONFLICT,why);
    }
    private void log(AuthenticatedActor actor,String action,String note){
        audit.record(new AuditTrail.BusinessOperation(actor.userId(),actor.loginName(),actor.displayName(),
            action,"OALUR_SYNC","1",true,Map.of(),Map.of("source","OALUR"),note));
    }
    private Optional<String> active(){
        return db.sql("SELECT state FROM oalur_run WHERE channel='API' AND state IN ('QUEUED','RUNNING','PAUSED','ERROR') ORDER BY started_at DESC LIMIT 1")
            .query(String.class).optional();
    }
    void settings(Settings s,AuthenticatedActor actor){
        check(s.hour>=0&&s.hour<24&&(s.monitoring||s.candidates),"请核对时间和同步范围");
        tx.executeWithoutResult(t->{
            var c=config(true);
            check(c.settings.revision==s.revision,"设置已变化，请刷新");
            check(active().isEmpty()||(s.monitoring==c.settings.monitoring&&s.candidates==c.settings.candidates&&(s.extras().equals(c.settings.extras())||active().orElse("").equals("ERROR"))),"当前任务结束前不能更改同步范围");
            db.sql("UPDATE oalur_config SET automatic=:a,sync_hour=:h,monitor_scope=:m,candidate_scope=:c,revision=revision+1 WHERE id=1")
                .param("a",s.automatic).param("h",s.hour).param("m",s.monitoring).param("c",s.candidates).update();
            db.sql("UPDATE oalur_api SET monthly=:m,keywords=:k,daily_point=:d WHERE id=1")
                .param("m",s.monthly).param("k",s.keywords).param("d",s.dailyPoint).update();
            log(actor,"OALUR_SETTINGS","修改鸥鹭同步计划");
        });
    }
    private void quota(Quota q){
        db.sql("UPDATE oalur_api SET invokes=:used,remaining=:rest,quota_at=:at WHERE id=1")
            .param("used",q.invokes()).param("rest",q.remaining()).param("at",Instant.now().toString()).update();
    }
    private void expire(String detail){
        db.sql("""
            UPDATE oalur_run SET state='PAUSED',detail=:detail,owner_token=NULL,lease_until=0
            WHERE channel='API' AND state='QUEUED'
            """).param("detail",limit(detail,160)).update();
        db.sql("UPDATE oalur_api SET connection='EXPIRED' WHERE id=1").update();
        db.sql("UPDATE oalur_config SET revision=revision+1 WHERE id=1").update();
    }
    private Application storedApplication(){
        var sealed=db.sql("SELECT sealed FROM oalur_api WHERE id=1").query(String.class).optional().orElse(null);
        return vault.application(sealed);
    }
    private Access access(String sealed,String kind){
        var login=vault.open(sealed);
        if(!"APP".equals(kind))return new Access(login,null);
        return new Access(login,()->tx.execute(t->{
            var cfg=config(true);
            if(!"APP".equals(cfg.accessKind)||!"READY".equals(cfg.connection))throw new Halt(Failure.SESSION);
            // Another owner may have refreshed while this request was in flight.
            if(!Objects.equals(sealed,cfg.sealed)){
                var newer=vault.open(cfg.sealed);
                if(!Objects.equals(login.appId(),newer.appId()))throw new Halt(Failure.SESSION);
                return newer;
            }
            var app=storedApplication();
            if(!app.appId().equals(login.appId()))throw new Halt(Failure.SESSION);
            var next=api.issue(app);
            db.sql("UPDATE oalur_api SET access_sealed=:v,verified_at=:at WHERE id=1")
                .param("v",vault.seal(next)).param("at",Instant.now().toString()).update();
            return next;
        }));
    }
    private boolean currentBinding(Config cfg,String sealed,Access access){
        return Objects.equals(cfg.sealed,sealed)||(access!=null&&cfg.sealed!=null&&vault.open(cfg.sealed).equals(access.current()));
    }
    void refreshQuota(){
        check(busy.compareAndSet(false,true),"正在同步或验证，请稍后再试");
        try{
            var c=config(false);
            check("READY".equals(c.connection),"请先验证鸥鹭应用或访问令牌");
            Access access=null;
            try{
                access=access(c.sealed,c.accessKind);
                var q=api.verify(access);
                var used=access;
                tx.executeWithoutResult(t->{if(currentBinding(config(true),c.sealed,used))quota(q);});
            }catch(Halt h){
                var used=access;
                if(h.authentication())tx.executeWithoutResult(t->{if(currentBinding(config(true),c.sealed,used))expire(h.detail);});
                throw new ResponseStatusException(HttpStatus.CONFLICT,h.detail);
            }
        }finally{busy.set(false);}
    }
    void bindToken(String token,long revision,AuthenticatedActor actor){
        String value=Objects.toString(token,"").strip();
        check(OalurApi.valid(value),"请输入已有的 access_token，不要填写 App Secret 或 Bearer 前缀");
        bind(null,false,value,revision,actor);
    }
    void bindApplication(String appId,String secret,boolean useSaved,boolean confirmed,long revision,AuthenticatedActor actor){
        check(confirmed,"需明确确认获取令牌并允许按需续期");
        if(useSaved){
            check(appId==null&&secret==null,"使用原绑定时请勿提交其他应用凭据");
            bind(null,true,null,revision,actor);
            return;
        }
        String id=Objects.toString(appId,"").strip();
        check(id.matches("[A-Za-z0-9_-]{6,128}"),"请核对鸥鹭 AppID");
        check(secret!=null&&!secret.isBlank()&&secret.length()<=512&&
            secret.chars().noneMatch(Character::isISOControl),"请输入有效的 App Secret");
        bind(new Application(id,secret),false,null,revision,actor);
    }
    private void bind(Application supplied,boolean useSaved,String token,long revision,AuthenticatedActor actor){
        check(installed(),"本机尚未配置加密密钥");
        check(busy.compareAndSet(false,true),"正在同步或验证，请稍后再试");
        try{
            var cfg=config(false);
            check(!"RESTORE".equals(keyState(cfg)),"已保存的授权无法读取，请先恢复本环境原密钥");
            check(cfg.settings.revision==revision&&!Set.of("RUNNING","QUEUED").contains(active().orElse("")),"状态有变化，请刷新");
            if(useSaved)check("TOKEN_REQUIRED".equals(cfg.connection)||"APP".equals(cfg.accessKind),"当前没有可复用的应用绑定");
            Application app=useSaved?storedApplication():supplied;
            var verified=app==null?new Login("",token):api.issue(app);
            // A just-issued token is checked once. Never enter a grant loop during binding.
            var q=api.verify(verified);
            String sealed=vault.seal(verified);
            String id=verified.appId();
            String hint=id.isBlank()?null:"•••• "+id.substring(id.length()-4);
            tx.executeWithoutResult(t->{
                check(config(true).settings.revision==revision&&!Set.of("RUNNING","QUEUED").contains(active().orElse("")),"状态有变化，请刷新");
                if(supplied!=null)db.sql("UPDATE oalur_api SET sealed=:v WHERE id=1")
                    .param("v",vault.sealApplication(supplied)).update();
                db.sql("""
                    UPDATE oalur_api SET access_sealed=:v,access_kind=:kind,app_hint=:h,verified_at=:at,
                      connection='READY',plan_day=:day WHERE id=1
                    """).param("v",sealed).param("kind",app==null?"SHARED":"APP").param("h",hint).param("at",Instant.now().toString())
                    .param("day",LocalDate.now(ZONE).toString()).update();
                db.sql("UPDATE oalur_config SET revision=revision+1 WHERE id=1").update();
                quota(q);
                db.sql("UPDATE oalur_run SET state='ERROR' WHERE channel='API' AND state='PAUSED'").update();
                log(actor,"OALUR_BIND",app==null?"验证已有鸥鹭令牌":"获取并验证鸥鹭应用令牌，允许按需续期");
            });
        }catch(Halt h){throw new ResponseStatusException(HttpStatus.CONFLICT,h.detail);}
        finally{busy.set(false);}
    }
    private Map<String,Source> targets(boolean monitor,boolean candidate){
        Map<String,Source> result=new TreeMap<>();
        for(var src:sources){
            if(src.scope()==1?!monitor:!candidate)continue;
            for(var row:src.targets()){
                if(row.asin()==null)continue;
                String asin=row.asin().trim().toUpperCase(Locale.ROOT);
                if(!asin.matches("[A-Z0-9]{10}"))continue;
                result.merge(asin,new Source(Objects.toString(row.title(),""),row.image(),src.scope()),
                    (a,b)->new Source(a.title.isBlank()?b.title:a.title,a.image.isBlank()?b.image:a.image,a.mask|b.mask));
            }
        }
        return result;
    }
    Page page(int page){
        var s=config(false).settings;
        var targets=targets(s.monitoring,s.candidates);
        var latest=runs(1,true).stream().findFirst().orElse(null);
        var keys=targets.keySet().stream().skip(20L*Math.max(0,page)).limit(20).toList();
        Map<String,String> states=new HashMap<>(),notes=new HashMap<>();
        if(latest!=null&&!keys.isEmpty())db.sql("SELECT asin,state,note FROM oalur_task WHERE run_id=:run AND asin IN (:ids)")
            .param("run",latest.id).param("ids",keys).query((r,n)->{
                String asin=r.getString(1);states.put(asin,r.getString(2));notes.put(asin,r.getString(3));return n;
            }).list();
        var data=snapshots.latestFor(keys);
        return new Page(targets.size(),(int)targets.values().stream().filter(src->(src.mask&2)!=0).count(),
            keys.stream().map(a->new Item(a,targets.get(a).title,targets.get(a).image,targets.get(a).mask,
            states.getOrDefault(a,"NONE"),notes.get(a),data.get(a))).toList());
    }
    Map<String,JsonNode> facts(List<String> ids,int scope){
        check(ids.size()<=100,"最多查询 100 个 ASIN");
        var allowed=targets(scope==1,scope==2);
        return snapshots.latestFor(ids.stream().filter(Objects::nonNull).filter(allowed::containsKey).distinct().toList());
    }
    private void enqueue(Config c,Instant now,boolean daily,OalurPool.Mode mode){
        var targets=targets(c.settings.monitoring,c.settings.candidates);
        String id=UUID.randomUUID().toString();
        db.sql("INSERT INTO oalur_run(id,started_at,trigger_kind,state,detail,channel,refresh_mode) VALUES(:id,:at,:kind,'QUEUED','等待同步','API',:mode)").param("mode",mode.name())
            .param("id",id).param("at",now.toString()).param("kind",daily?"DAILY":"MANUAL").update();
        targets.forEach((a,src)->db.sql("INSERT INTO oalur_task(run_id,asin,scope_mask) VALUES(:r,:a,:s)")
            .param("r",id).param("a",a).param("s",src.mask).update());
        db.sql("UPDATE oalur_api SET plan_day=:d WHERE id=1").param("d",now.atZone(ZONE).toLocalDate().toString()).update();
    }
    void manual(AuthenticatedActor actor){manual(actor,OalurPool.Mode.SMART);}
    void manual(AuthenticatedActor actor,OalurPool.Mode mode){
        check(mode!=OalurPool.Mode.LOCAL,"同步方式无效");
        tx.executeWithoutResult(t->{
            var c=config(true);
            check(installed()&&c.connection.equals("READY")&&!"RESTORE".equals(keyState(c)),"请先连接鸥鹭 API");
            var state=active();
            if(state.isEmpty())enqueue(c,Instant.now(),false,mode);
            else{
                check(state.get().equals("ERROR"),"有未完成的同步任务");
                db.sql("""
                    UPDATE oalur_task SET state='PENDING',note=NULL WHERE state='FAILED'
                    AND run_id IN (SELECT id FROM oalur_run WHERE channel='API' AND state='ERROR')
                    """).update();
                db.sql("UPDATE oalur_run SET state='QUEUED',refresh_mode='SMART',finished_at=NULL,detail='等待重试' WHERE channel='API' AND state='ERROR'").update();
                db.sql("UPDATE oalur_api SET plan_day=:day WHERE id=1").param("day",LocalDate.now(ZONE).toString()).update();
            }
            log(actor,"OALUR_SYNC","手动同步鸥鹭");
        });
    }
    private Work claim(Instant now){
        var c=config(true);var time=now.atZone(ZONE);
        if(!c.connection.equals("READY")||c.sealed==null||"RESTORE".equals(keyState(c)))return null;
        LocalDate today=time.toLocalDate();
        if(c.settings.automatic&&time.getHour()>=c.settings.hour&&!today.toString().equals(c.day)){
            // A temporary network or layout failure must not block every future day.
            // Paused sessions, including those that span days, retain their checkpoint.
            db.sql("""
                UPDATE oalur_run SET state='FAILED',finished_at=:at
                WHERE channel='API' AND state='ERROR' AND started_at<:midnight
                """).param("at",now.toString()).param("midnight",today.atStartOfDay(ZONE).toInstant().toString()).update();
            if(active().isEmpty())enqueue(c,now,true,OalurPool.Mode.SMART);
        }
        String token=UUID.randomUUID().toString();
        int changed=db.sql("""
            UPDATE oalur_run SET state='RUNNING',owner_token=:token,lease_until=:until,detail='同步中'
            WHERE channel='API' AND (state='QUEUED' OR (state='RUNNING' AND lease_until<:now))
            """).param("token",token).param("until",now.getEpochSecond()+240).param("now",now.getEpochSecond()).update();
        if(changed==0)return null;
        return new Work(db.sql("SELECT id FROM oalur_run WHERE owner_token=:t").param("t",token).query(String.class).single(),token,c.sealed,c.accessKind,c.settings.extras());
    }
    private boolean owns(Work w){
        return db.sql("SELECT id FROM oalur_run WHERE id=:id AND owner_token=:t AND state='RUNNING' FOR UPDATE")
            .param("id",w.id).param("t",w.token).query(String.class).optional().isPresent();
    }
    private Reading readOne(Access login,String asin,Extras extras){
        try{return api.lookup(login,asin,extras);}
        catch(Halt h){
            if(h.reason==Failure.LAYOUT)return new Reading(null,h.detail.contains(" · ")?h.detail:"商品详情 · "+h.detail);
            throw h;
        }
    }
    private void execute(Work w){
        var tasks=db.sql("SELECT asin,scope_mask FROM oalur_task WHERE run_id=:id AND state='PENDING' ORDER BY asin")
            .param("id",w.id).query((r,n)->new Task(r.getString(1),r.getInt(2))).list();
        String quotaWarning="";
        if(!tasks.isEmpty()){
            var valid=targets(true,true);
            var login=access(w.sealed,w.accessKind);
            var mode=OalurPool.Mode.valueOf(db.sql("SELECT refresh_mode FROM oalur_run WHERE id=:id").param("id",w.id).query(String.class).single());
            var checked=new AtomicBoolean();
            java.util.function.Supplier<Access> auth=()->{
                if(checked.compareAndSet(false,true)){
                    var initial=api.verify(login);quota(initial);
                    if(initial.remaining()==0)throw new Halt(Failure.QUOTA,"查询额度 · 剩余额度为 0，未查询商品");
                }
                return login;
            };
            if(pool==null)auth.get();
            for(Task task:tasks){
                var current=valid.get(task.asin);
                boolean skip=current==null||(current.mask&task.mask)==0;
                Extras extras=!skip&&(task.mask&current.mask&2)!=0?w.extras:Extras.NONE;
                Reading read=null;
                if(!skip)try{read=pool==null?readOne(login,task.asin,extras):pool.collect(task.asin,extras,mode,auth,current.title,current.image,true);}
                catch(Halt h){if(h.reason!=Failure.LAYOUT)throw h;read=new Reading(null,h.detail);}
                final var reading=read;
                boolean ok=Boolean.TRUE.equals(tx.execute(t->{
                    if(!owns(w))return false;
                    Instant at=Instant.now();
                    String state=skip?"SKIPPED":reading.data()==null?"FAILED":reading.observed()!=null
                        ?snapshots.save(w.id,task.asin,reading.observed(),at)
                        :reading.data().has("sales30")?"DONE":reading.data().size()>2?"PARTIAL":"EMPTY";
                    // A new extension snapshot can coexist with current sales already in the pool.
                    if("PARTIAL".equals(state)&&reading.data().has("sales30"))state="DONE";
                    String note=skip?"已移出同步范围":reading.note();
                    db.sql("UPDATE oalur_task SET state=:s,note=:note,updated_at=:at WHERE run_id=:id AND asin=:a")
                        .param("s",state).param("note",note.isBlank()?null:limit(note,200)).param("at",at.toString())
                        .param("id",w.id).param("a",task.asin).update();
                    db.sql("UPDATE oalur_run SET lease_until=:until WHERE id=:id").param("until",at.getEpochSecond()+240).param("id",w.id).update();
                    return true;
                }));
                if(!ok)return;
            }
            try{if(checked.get())quota(api.verify(login));}
            catch(Halt h){
                quotaWarning=" · "+h.detail;
                if(h.authentication())tx.executeWithoutResult(t->{if(currentBinding(config(true),w.sealed,login))expire(h.detail);});
            }
        }
        String warning=quotaWarning;
        tx.executeWithoutResult(t->{
            config(true);
            if(!owns(w))return;
            var run=runs(1,true).getFirst();
            boolean empty=run.sales+run.partial==0;
            String state=run.failed>0?"ERROR":empty?"NO_DATA":run.sales==run.total&&run.warnings==0?"DONE":"PARTIAL";
            String detail=run.failed>0?"部分商品返回异常，可单独重试失败项":run.total==0?"当前范围没有可同步商品":empty?"本次未获取到有效数据":
                run.sales==0?"仅获取到部分资料，未返回近 30 天销量":"DONE".equals(state)?"全部商品已返回销量":"部分数据缺失，请查看明细";
            if(!state.equals("DONE")){
                var first=db.sql("""
                    SELECT note FROM oalur_task WHERE run_id=:id AND note IS NOT NULL
                    ORDER BY CASE state WHEN 'FAILED' THEN 0 WHEN 'EMPTY' THEN 2 ELSE 1 END, asin LIMIT 1
                    """).param("id",w.id).query(String.class).optional();
                if(first.isPresent())detail+=" · "+first.get();
            }
            String time=Instant.now().toString();
            db.sql("UPDATE oalur_run SET state=:s,finished_at=:at,detail=:d,owner_token=NULL WHERE id=:id")
                .param("s",state).param("d",limit(detail+warning,160)).param("at",time).param("id",w.id).update();
            if(run.sales>0)db.sql("UPDATE oalur_api SET completed_at=:at WHERE id=1").param("at",time).update();
        });
    }
    private static String limit(String text,int length){
        return text.length()<=length?text:text.substring(0,length-1)+"…";
    }
    void tick(Instant now){
        if(!installed()||!busy.compareAndSet(false,true))return;
        try{
            var w=tx.execute(t->claim(now));
            if(w==null)return;
            try{execute(w);}
            catch(RuntimeException e){
                Halt halt=e instanceof Halt h?h:null;
                Failure f=halt==null?null:halt.reason;
                String detail=halt!=null?halt.detail:e instanceof org.springframework.dao.DataAccessException?
                    "ERP 本地数据库操作失败，进度已保留":"ERP 处理商品数据时发生内部错误，进度已保留";
                boolean auth=f==Failure.AUTH||f==Failure.SESSION;
                tx.executeWithoutResult(t->{
                    config(true);
                    if(!owns(w))return;
                    db.sql("UPDATE oalur_run SET state=:s,refresh_mode='SMART',detail=:d,owner_token=NULL WHERE id=:id")
                        .param("s",auth?"PAUSED":"ERROR").param("d",limit(detail,160)).param("id",w.id).update();
                    // An endpoint rejection cannot establish the total remaining balance. Keep the last measured quota.
                    if(auth)expire(detail);
                });
            }
        }finally{busy.set(false);}
    }
}
