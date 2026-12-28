package com.jiugeng.erp.watch;

import com.jiugeng.erp.iam.AuthenticatedActor;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.jiugeng.erp.watch.WatchScanCatalog.*;

@RestController @Profile("!mock") @RequestMapping("/api/v1/watch/discovery")
@PreAuthorize("hasAuthority('watch.read')")
class WatchDiscoveryController {
    private final JdbcClient db;
    private final WatchScanCatalog catalog;
    WatchDiscoveryController(JdbcClient db,WatchScanCatalog catalog){this.db=db;this.catalog=catalog;}

    static class Counts {
        public int unread,processed,all,archive;
        void add(int flags){
            if((flags&1)!=0)unread++;
            if((flags&2)!=0)processed++;
            if((flags&4)!=0)archive++;
            all++;
        }
    }
    record Page(Map<String,Counts> counts,Set<String> categories,int total,List<Family> items){}
    record Match(String key,List<Product> products,Instant first,LocalDate listed,BigDecimal price){}
    private int flags(Product p,Map<String,Mark> marks){
        return switch(catalog.mark(p,marks).choice()){case "UNREAD"->1;case "ARCHIVE"->4;default->2;};
    }
    @GetMapping @Transactional(readOnly=true)
    Page list(@AuthenticationPrincipal AuthenticatedActor actor,@RequestParam(defaultValue="") String store,
              @RequestParam(defaultValue="UNREAD") String view,@RequestParam(defaultValue="") String q,
              @RequestParam(defaultValue="0") int days,@RequestParam(defaultValue="") String muted,
              @RequestParam(defaultValue="first") String sort,@RequestParam(defaultValue="1") int page,
              @RequestParam(defaultValue="10") int size,@RequestParam(defaultValue="false") boolean refresh){
        if(q.length()>100||page<1||page>100000||size<1||size>10||muted.length()>300||
           !Set.of(0,1,7,30).contains(days))throw invalid();
        int wanted=switch(view){case "UNREAD"->1;case "PROCESSED"->2;case "ARCHIVE"->4;case "ALL"->7;default->throw invalid();};
        Comparator<Match> cmp=switch(sort){
            case "first"->Comparator.comparing(Match::first).reversed();
            case "listed"->Comparator.comparing(Match::listed,Comparator.nullsLast(Comparator.reverseOrder()));
            case "price"->Comparator.comparing(Match::price,Comparator.nullsLast(Comparator.naturalOrder()));
            default->throw invalid();
        };
        if(refresh)catalog.invalidate();
        var source=catalog.index();
        var marks=catalog.marks(actor.userId());
        var counts=new HashMap<String,Counts>();
        var total=new Counts();
        counts.put("all",total);
        var hidden=new HashSet<>(Arrays.asList(muted.split(",")));
        String term=q.strip().toLowerCase(Locale.ROOT);
        ZoneId zone=ZoneId.of("Asia/Shanghai");
        Instant start=days==0?Instant.MIN:LocalDate.now(zone).minusDays(days-1L).atStartOfDay(zone).toInstant();
        var matches=new ArrayList<Match>();
        var byShop=new HashMap<String,Integer>();
        for(var entry:source.groups().entrySet()){
            byShop.clear();
            int aggregate=0;
            Instant newest=Instant.MIN;
            LocalDate listed=null;
            BigDecimal lowest=null;
            var eligible=new ArrayList<Product>();
            for(var p:entry.getValue()){
                if(p.firstAt().isBefore(start)||hidden.contains(p.category())||!p.search().contains(term))continue;
                int state=flags(p,marks);
                aggregate|=state;
                boolean include=store.isEmpty();
                for(var shop:p.shops()){
                    byShop.merge(shop.id(),state,(a,b)->a|b);
                    if(store.equals(shop.id()))include=true;
                }
                if(!include||(state&wanted)==0)continue;
                eligible.add(p);
                if(p.firstAt().isAfter(newest))newest=p.firstAt();
                if(p.listedAt()!=null&&(listed==null||p.listedAt().isAfter(listed)))listed=p.listedAt();
                if(p.price()!=null&&(lowest==null||p.price().compareTo(lowest)<0))lowest=p.price();
            }
            if(aggregate!=0)total.add(aggregate);
            byShop.forEach((id,f)->counts.computeIfAbsent(id,k->new Counts()).add(f));
            if(!eligible.isEmpty())matches.add(new Match(entry.getKey(),eligible,newest,listed,lowest));
        }
        var rows=matches.stream().sorted(cmp.thenComparing(Match::key)).skip((long)(page-1)*size).limit(size)
            .map(m->catalog.family(m.key(),m.products(),marks)).toList();
        return new Page(counts,source.categories(),matches.size(),rows);
    }

    record Change(String asin,long version,String choice){}
    private WatchException stale(){return new WatchException(409,"WATCH_SCAN_STALE","处理状态已变化，请刷新后再试");}
    @PutMapping("/decisions") @Transactional
    void choose(@AuthenticationPrincipal AuthenticatedActor actor,Authentication auth,@RequestBody List<Change> changes){
        if(changes==null||changes.isEmpty()||changes.size()>2000)throw invalid();
        var known=catalog.index().asins();
        var unique=new TreeMap<String,Change>();
        var permissions=auth.getAuthorities().stream().map(a->a.getAuthority()).toList();
        for(var c:changes){
            if(c==null||c.asin()==null||c.version()<0||!known.containsKey(c.asin())||unique.put(c.asin(),c)!=null||
                    c.choice()==null||!Set.of("UNREAD","SEEN","MONITOR","CANDIDATE","ARCHIVE").contains(c.choice()))throw invalid();
            if(("MONITOR".equals(c.choice())&&!permissions.containsAll(List.of("watch.write","monitoring.write")))||
               ("CANDIDATE".equals(c.choice())&&!permissions.contains("selection.write")))
                throw new WatchException(403,"WATCH_SCAN_DENIED","没有对应操作权限");
        }
        var prior=catalog.marks(actor.userId());
        for(var c:unique.values()){
            var before=catalog.mark(known.get(c.asin()),prior);
            if(c.version()!=before.version())throw stale();
            String choice=c.choice();
            if("MONITOR".equals(before.choice())||"CANDIDATE".equals(before.choice())||"BOTH".equals(before.choice())){
                if(!Set.of("MONITOR","CANDIDATE").contains(choice))throw stale();
                if(!before.choice().equals(choice))choice="BOTH";
            }
            if(c.version()==0){
                try{
                    db.sql("INSERT INTO watch_scan_state(actor_id,asin,choice,version) VALUES(:u,:asin,:choice,1)")
                        .param("u",actor.userId()).param("asin",c.asin()).param("choice",choice).update();
                }catch(DuplicateKeyException e){throw stale();}
            }else if(db.sql("""
                    UPDATE watch_scan_state SET choice=:choice,version=version+1
                     WHERE actor_id=:u AND asin=:asin AND version=:version
                    """).param("u",actor.userId()).param("asin",c.asin()).param("choice",choice)
                        .param("version",c.version()).update()!=1)throw stale();
        }
    }
    private WatchException invalid(){return new WatchException(400,"WATCH_DISCOVERY_INPUT","请核对商品、筛选项或标记");}
}
