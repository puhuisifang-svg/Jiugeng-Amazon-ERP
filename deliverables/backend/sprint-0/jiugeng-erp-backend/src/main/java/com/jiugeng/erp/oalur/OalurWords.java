package com.jiugeng.erp.oalur;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import static com.jiugeng.erp.oalur.MarketQuery.*;
import static com.jiugeng.erp.oalur.OalurChannel.*;
import static com.jiugeng.erp.oalur.OalurPool.*;

/** A page or batch is evidence for AI. Individual observations govern reuse, never the batch clock. */
final class OalurWords {
    private final JdbcClient db;
    private final OalurStore store;
    private final ObjectMapper json;
    private final Object[] locks=new Object[32];
    OalurWords(JdbcClient db,OalurStore store,ObjectMapper json){
        this.db=db;this.store=store;this.json=json;
        Arrays.setAll(locks,i->new Object());
    }
    private static String id(String kind,String period,String term){return hash("AMAZON/US/"+kind+"/"+period+"/"+term);}
    private static List<String> terms(MarketQuery q){
        var words=new TreeSet<String>();
        q.params().path("keywords").forEach(v->words.add(normalizeWord(v.asText())));
        return List.copyOf(words);
    }
    // Old groups retain their original timestamps. A partial discovery page proves only positive matches.
    void backfill(){
        if(db.sql("SELECT COUNT(*) FROM oalur_workspace WHERE owner_id='SYSTEM' AND item_type='WORD_SEED'").query(Long.class).single()>0)return;
        db.sql("""
            SELECT kind,query_json,payload,received,empty_at FROM oalur_pool
            WHERE kind IN ('EXACT_MONTH','EXACT_WEEK','MONTH','WEEK')
            ORDER BY COALESCE(empty_at,received),cache_id
            """).query((r,n)->{
                var q=new MarketQuery(r.getString(1),null,"",store.decode(r.getString(2)));
                Long empty=r.getObject(5,Long.class);
                var data=empty==null?store.decode(r.getString(3)):null;
                if(q.params()!=null&&(data==null||!data.has("_sources")))index(q,data,empty==null?r.getLong(4):empty);
                return n;
            }).list();
        db.sql("INSERT INTO oalur_workspace(owner_id,item_type,item_key,payload,changed_at) VALUES('SYSTEM','WORD_SEED','v1','{}',:t)")
            .param("t",Instant.now().toString()).update();
    }
    void index(MarketQuery q,ObjectNode data,long at){
        String period=q.params().path("period").asText("");
        if(period.isEmpty()||at<=0)return;
        var entries=new TreeMap<String,String>();
        if(q.exact())for(String term:terms(q))entries.put(term,null);
        if(data!=null)for(var row:data.path("rows")){
            String term=normalizeWord(row.path("term").asText(""));
            if(term.isEmpty()||term.length()>180||!period.equals(row.path("period").asText("")))continue;
            if(q.exact()){
                if(!entries.containsKey(term))continue;
            }else if(!period.equals(row.path("reported").asText(""))||!row.path("searches").isNumber())continue;
            entries.put(term,row.toString());
        }
        if(entries.isEmpty())return;
        var args=new ArrayList<Object>();
        entries.forEach((term,payload)->Collections.addAll(args,id(q.kind(),period,term),q.kind(),period,term,at,payload));
        db.sql("INSERT INTO oalur_word(word_id,kind,period_key,term,observed,payload) VALUES "+
            String.join(",",Collections.nCopies(entries.size(),"(?,?,?,?,?,?)"))+
            " ON DUPLICATE KEY UPDATE observed=VALUES(observed),payload=VALUES(payload)").params(args).update();
    }

    record Word(String source,String term,long at,ObjectNode data){
        long until(Map<String,Integer> ttl){
            if(data==null)return at+ttl.get("EMPTY")*3600L;
            int hours=ttl.get(source);
            if(!source.startsWith("EXACT"))hours=Math.min(hours,ttl.get("EXACT_"+source));
            return at+hours*3600L;
        }
    }
    private Map<String,Word> read(String kind,String period,List<String> terms,Map<String,Integer> ttl,long now){
        var ids=new ArrayList<String>();
        for(var term:terms){
            ids.add(id(kind,period,term));
            ids.add(id(kind.substring(6),period,term));
        }
        var result=new HashMap<String,Word>();
        // Keep fresh exact metrics ahead of a discovery page. A newer positive
        // page can end a prior no-data window, but an older page cannot revive a miss.
        var priority=Comparator.comparing((Word w)->w.until(ttl)>now)
            .thenComparing(w->w.source().equals(kind)).thenComparingLong(Word::at);
        db.sql("SELECT kind,term,observed,payload FROM oalur_word WHERE word_id IN (:ids)").param("ids",ids)
            .query((r,n)->new Word(r.getString(1),r.getString(2),r.getLong(3),store.decode(r.getString(4))))
            .list().forEach(w->result.merge(w.term(),w,(a,b)->{
                if(a.data()==null||b.data()==null){
                    if(a.at()!=b.at())return a.at()>b.at()?a:b;
                    return a.data()==null?a:b;
                }
                return priority.compare(a,b)>=0?a:b;
            }));
        return result;
    }
    private List<String> missing(List<String> terms,Map<String,Word> known,Mode mode,Map<String,Integer> ttl,long now){
        if(mode==Mode.FORCE)return terms;
        return terms.stream().filter(term->{
            var w=known.get(term);
            return w==null||w.until(ttl)<=now&&(mode!=Mode.MISSING||w.data()==null);
        }).toList();
    }
    int estimate(MarketQuery q,Mode mode,Map<String,Integer> ttl,long now){
        if(mode==Mode.LOCAL)return 0;
        var terms=terms(q);
        var known=read(q.kind(),q.params().path("period").asText(),terms,ttl,now);
        return Math.ceilDiv(missing(terms,known,mode,ttl,now).size(),BATCH_SIZE);
    }
    Result load(MarketQuery q,Mode mode,String module,Supplier<Access> auth,MarketGateway gateway){
        String period=q.params().path("period").asText();
        if(mode==Mode.LOCAL)return perform(q,period,mode,module,auth,gateway);
        // Overlapping sets must re-read the intersection after the first query commits.
        // No transaction or connection stays open while waiting for the gateway.
        synchronized(locks[Math.floorMod(Objects.hash(q.kind(),period),locks.length)]){
            return perform(q,period,mode,module,auth,gateway);
        }
    }
    private Result perform(MarketQuery q,String period,Mode mode,String module,Supplier<Access> auth,MarketGateway gateway){
        var ttl=store.policy();
        long now=Instant.now().getEpochSecond();
        var terms=terms(q);
        var known=read(q.kind(),period,terms,ttl,now);
        var needed=missing(terms,known,mode,ttl,now);
        int calls=0;
        String error="";
        if(mode!=Mode.LOCAL&&!needed.isEmpty()){
            var access=auth.get();
            for(int i=0;i<needed.size();i+=BATCH_SIZE){
                var chunk=needed.subList(i,Math.min(i+BATCH_SIZE,needed.size()));
                var batch=exactQuery(q.kind(),period,chunk,json);
                ObjectNode data;
                try{
                    calls++;
                    data=gateway.fetch(access,batch,Instant.now());
                }catch(Halt h){
                    if(h instanceof OalurBudget.Exhausted)throw h;
                    if(h.reason!=Failure.EMPTY){
                        store.count(module,q.kind(),"ERROR");
                        if(h.authentication()||!Set.of(Failure.UNAVAILABLE,Failure.BUSINESS,Failure.LAYOUT).contains(h.reason)
                            ||(calls==1&&known.isEmpty()))throw h;
                        error=h.detail;
                        break;
                    }
                    data=null;
                }
                // Commit each completed batch separately, so a retry resumes at the first gap.
                index(batch,data,Instant.now().getEpochSecond());
                store.count(module,q.kind(),data==null?"NO_DATA":"SUCCESS");
            }
            now=Instant.now().getEpochSecond();
            known=read(q.kind(),period,terms,ttl,now);
        }
        var answer=json.createObjectNode();
        var rows=answer.putArray("rows");
        var sources=json.createObjectNode();
        long last=0,first=Long.MAX_VALUE,until=Long.MAX_VALUE;
        int empty=0,unresolved=0;
        for(String term:terms){
            var w=known.get(term);
            if(w==null){unresolved++;continue;}
            if(w.until(ttl)<=now)unresolved++;
            first=Math.min(first,w.at());
            last=Math.max(last,w.at());
            until=Math.min(until,w.until(ttl));
            var key=w.data()==null?"EMPTY":w.source();
            sources.put(key,Math.min(w.at(),sources.path(key).asLong(Long.MAX_VALUE)));
            if(w.data()==null)empty++;
            else rows.add(w.data());
        }
        answer.put("total",rows.size());
        String state=!error.isEmpty()?"STALE":known.isEmpty()?"MISS":unresolved>0?"STALE":rows.isEmpty()?"EMPTY":calls>0?"UPDATED":"HIT";
        if(mode!=Mode.LOCAL){
            if(calls==0)store.count(module,q.kind(),rows.isEmpty()?"NEGATIVE":"HIT");
            if(unresolved==0&&error.isEmpty()){
                var previous=store.find(q);
                var snapshot=answer.deepCopy();
                snapshot.set("_sources",sources);
                if(rows.isEmpty()){
                    long oldest=sources.path("EMPTY").asLong();
                    if(previous==null||!Objects.equals(previous.empty(),oldest))store.absent(q,Instant.ofEpochSecond(oldest),"本批均暂无数据");
                }else if(previous==null||previous.empty()!=null||previous.at()!=last||!snapshot.equals(previous.data())){
                    store.store(q,snapshot,Instant.ofEpochSecond(last));
                }
            }
        }
        String note="共 "+terms.size()+" 词，复用 "+(terms.size()-needed.size())+" 词，返回 "+rows.size()+" 词"
            +(first<last?"，采集时间为本组最近一次，按词分别到期":"")
            +(empty>0?"，暂无数据 "+empty+" 词":"")
            +(unresolved>0?"，待补查 "+unresolved+" 词（预计 "+Math.ceilDiv(unresolved,BATCH_SIZE)+" 次）":"")
            +(error.isEmpty()?"":"，"+error+"，已保留成功批次");
        return new Result(state,rows.isEmpty()?null:answer,last==0?null:Instant.ofEpochSecond(last).toString(),
            until==Long.MAX_VALUE?null:Instant.ofEpochSecond(until).toString(),note,calls);
    }
    static long expiry(String kind,ObjectNode snapshot,long at,Map<String,Integer> ttl){
        long until=OalurStore.expiry(kind,at,ttl);
        if(snapshot!=null)for(var e:snapshot.path("_sources").properties()){
            long observed=e.getValue().asLong();
            until=Math.min(until,new Word(e.getKey(),"",observed,e.getKey().equals("EMPTY")?null:snapshot).until(ttl));
        }
        return until;
    }
    boolean current(String kind,String period,List<JsonNode> evidence,boolean legacy){
        var ttl=store.policy();long now=Instant.now().getEpochSecond();
        var terms=evidence.stream().map(row->normalizeWord(row.path("term").asText())).toList();
        var known=read(kind,period,terms,ttl,now);
        for(int i=0;i<terms.size();i++){
            var w=known.get(terms.get(i));
            // Legacy snapshots without query parameters have no index seed. They still
            // require the original group TTL, version and full row match in OpportunitySource.
            if(w==null&&legacy)continue;
            if(w==null||w.until(ttl)<=now||!evidence.get(i).equals(w.data()))return false;
        }
        return true;
    }
}
