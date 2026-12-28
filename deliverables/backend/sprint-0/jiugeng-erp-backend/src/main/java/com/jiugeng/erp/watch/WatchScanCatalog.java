package com.jiugeng.erp.watch;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** The shared index holds shop observations only. Decisions and AI results are always per reader. */
@Service @Profile("!mock")
class WatchScanCatalog {
    private final JdbcClient db;
    WatchScanCatalog(JdbcClient db){this.db=db;}

    record Store(String id,String name){}
    record Product(String asin,String title,String imageUrl,BigDecimal price,String priceType,String rating,
                   Integer ratingCount,String provider,Instant firstAt,LocalDate listedAt,String discovery,
                   Long sales30,List<Store> shops,String category,String color,@com.fasterxml.jackson.annotation.JsonIgnore String search){}
    record Mark(String choice,long version){}
    record Variant(Product product,Mark mark){}
    record Family(String key,List<Variant> variants){}
    record Index(Map<String,List<Product>> groups,Map<String,Product> asins,Set<String> categories,long expires){}
    private volatile Index cached;
    private record Label(Pattern pattern,String name){}
    private static Label label(String pattern,String name){
        return new Label(Pattern.compile(pattern,Pattern.CASE_INSENSITIVE),name);
    }
    // Display hints only. Text similarity never creates a product family.
    private static final List<Label> TYPES=List.of(
        label("play ?pens?|pen (liner|mat)|fenc(e|ing)|围栏","围栏"),
        label("litter|pee pad|potty|grooming|wipes?|清洁|尿垫|猫砂","清洁"),
        label("dog bed|cat bed|sofa|blanket|pillow|mattress|cushion|宠物床|猫窝|狗窝","寝具"),
        label("carrier|booster seat|leash|harness|backpack|pet stairs|出行|外出|车载","出行"),
        label("bowls?|feeder|feeding|water fountain|喂养|食盆","喂养"),
        label("toys?|snuffle|scratcher|cat tree|玩具|猫抓","玩具"),
        label("garden|patio|camping|outdoor|户外|庭院","户外"),
        label("storage|organizer|basket|shelf|rack|收纳|置物","收纳"),
        label("mat\\b|rugs?\\b|carpet|地毯|地垫","垫毯"));
    private static final Pattern COLOR=Pattern.compile(
        "(?i)\\b(black|white|gr[ae]y|blue|green|brown|red|pink|purple|yellow|orange|beige|navy|cream)\\b|黑色|白色|灰色|蓝色|绿色|棕色|红色|粉色|紫色|黄色|橙色|米色");
    private static final Map<String,String> COLORS=Map.ofEntries(
        Map.entry("black","黑色"),Map.entry("white","白色"),Map.entry("gray","灰色"),Map.entry("grey","灰色"),
        Map.entry("blue","蓝色"),Map.entry("green","绿色"),Map.entry("brown","棕色"),Map.entry("red","红色"),
        Map.entry("pink","粉色"),Map.entry("purple","紫色"),Map.entry("yellow","黄色"),Map.entry("orange","橙色"),
        Map.entry("beige","米色"),Map.entry("navy","藏蓝色"),Map.entry("cream","奶油色"));
    private static String color(String title){
        var m=COLOR.matcher(title);
        if(!m.find())return "";
        String value=m.group().toLowerCase(Locale.ROOT);
        return m.find()?"":COLORS.getOrDefault(value,value);
    }
    private record Seen(Store shop,String asin,String title,String image,BigDecimal price,String priceType,
                        String rating,Integer count,String provider,Instant first,LocalDate listed,String parent,
                        String discovery,Long sales){}
    private static final long TTL=30_000_000_000L;
    Index index(){
        Index local=cached;
        if(local==null||System.nanoTime()-local.expires()>=0)return reload();
        return local;
    }
    synchronized void invalidate(){cached=null;}
    private synchronized Index reload(){
        if(cached!=null&&System.nanoTime()-cached.expires()<0)return cached;
        var rows=db.sql("""
            SELECT s.id,s.store_name,p.asin,p.title,p.image_url,p.price,p.price_type,p.rating,p.rating_count,
              p.provider,p.first_at,p.listing_date,p.parent_asin,p.discovery,p.sales_30
            FROM watch_presence p JOIN watch_store s ON s.id=p.store_id AND s.removed=FALSE
            ORDER BY p.last_at DESC,p.provider,p.store_id,p.asin
            """).query((r,n)->new Seen(new Store(r.getString(1),r.getString(2)),r.getString(3),r.getString(4),
                r.getString(5),r.getBigDecimal(6),r.getString(7),r.getString(8),r.getObject(9,Integer.class),
                r.getString(10),r.getTimestamp(11).toInstant(),r.getObject(12,LocalDate.class),r.getString(13),
                r.getString(14),r.getObject(15,Long.class))).list();
        var unique=new LinkedHashMap<String,List<Seen>>();
        for(var row:rows)unique.computeIfAbsent(row.asin(),a->new ArrayList<>()).add(row);
        var groups=new LinkedHashMap<String,List<Product>>();
        var asins=new HashMap<String,Product>();
        var categories=new TreeSet<String>();
        for(var observations:unique.values()){
            var row=observations.getFirst();
            var shops=observations.stream().map(Seen::shop).distinct().toList();
            var first=observations.stream().min(Comparator.comparing(Seen::first)).orElseThrow();
            var parents=observations.stream().map(Seen::parent).filter(Objects::nonNull)
                .filter(p->p.matches("[A-Z0-9]{10}")).distinct().toList();
            String key=parents.size()==1?parents.getFirst():row.asin();
            String title=Objects.requireNonNullElse(row.title(),row.asin());
            String category=TYPES.stream().filter(t->t.pattern().matcher(title).find()).map(Label::name).findFirst().orElse("其他");
            String hue=color(title);
            String search=String.join(" ",title,key,row.asin(),category,hue,
                String.join(" ",shops.stream().map(Store::name).toList())).toLowerCase(Locale.ROOT);
            var product=new Product(row.asin(),title,row.image(),row.price(),row.priceType(),row.rating(),row.count(),
                row.provider(),first.first(),row.listed(),first.discovery(),row.sales(),shops,category,hue,search);
            categories.add(category);
            groups.computeIfAbsent(key,k->new ArrayList<>()).add(product);
            asins.put(row.asin(),product);
        }
        cached=new Index(groups,asins,categories,System.nanoTime()+TTL);
        return cached;
    }
    Map<String,Mark> marks(String actor){
        var result=new HashMap<String,Mark>();
        db.sql("SELECT asin,choice,version FROM watch_scan_state WHERE actor_id=:u")
            .param("u",actor).query((r,n)->result.put(r.getString(1),new Mark(r.getString(2),r.getLong(3)))).list();
        return result;
    }
    Mark mark(Product p,Map<String,Mark> marks){
        var saved=marks.get(p.asin());
        if(saved!=null)return saved;
        return new Mark("RECENT".equals(p.discovery())||"UNKNOWN".equals(p.discovery())?"UNREAD":"ARCHIVE",0);
    }
    Family family(String key,List<Product> products,Map<String,Mark> marks){
        return new Family(key,products.stream().map(p->new Variant(p,mark(p,marks))).toList());
    }
}
