package com.tongyu.joycity.bootstrap;

import com.tongyu.joycity.framework.CityDb;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Imports the starter catalog once. Edits in the portals always survive a restart. */
@Component
@ConditionalOnProperty(name="joycity.venue-demo",havingValue="true")
class CityCatalog {
    private final CityDb db;
    private final ObjectMapper mapper;
    CityCatalog(CityDb db,ObjectMapper mapper){this.db=db;this.mapper=mapper;}

    record Place(String city,String park,String street,String mall,String spot) {}
    record Shop(String id,String name,String category,String picture,double rating,int distance,String address,
                String hours,String product,int price,int original,String description,String cover) {}
    record News(String title,String subtitle,String category,String body,boolean featured) {}
    record Note(String title,String author,String topic,String content,int height,String shop,String image) {}
    record Coupon(String title,int threshold,int discount,int stock,String shop,Integer cost,Boolean flash) {}
    record Catalog(List<Shop> shops,List<News> news,List<Note> notes,List<Coupon> coupons) {}

    private static final List<Place> PLACES=List.of(
        new Place("长春","南湖公园","桂林路","红旗街","净月潭"),
        new Place("杭州","西湖","湖滨路","武林广场","雷峰塔"),
        new Place("深圳","人才公园","东门老街","海岸城","世界之窗"),
        new Place("哈尔滨","太阳岛","中央大街","江畔路","冰雪大世界")
    );

    @EventListener(ApplicationReadyEvent.class)
    @Order(200)
    @Transactional(rollbackFor=Exception.class)
    public void load() throws IOException {
        if(db.exec("INSERT IGNORE INTO jc_seed(seed_key) VALUES('catalog-v1')")==0) return;
        String source=new ClassPathResource("city-catalog.json").getContentAsString(StandardCharsets.UTF_8);
        Map<String,Long> authors=new HashMap<>();
        for(Place p:PLACES){
            Catalog data=mapper.readValue(source.replace("{city}",p.city).replace("{park}",p.park)
                    .replace("{street}",p.street).replace("{mall}",p.mall).replace("{spot}",p.spot),Catalog.class);
            long region=db.city(p.city);
            long venue=db.id("SELECT shop_id FROM jc_venue_demo WHERE seed_key=?","sample-"+PLACES.indexOf(p));
            long merchant=db.id("SELECT merchant_id FROM jc_shop WHERE id=?",venue);
            Map<String,Long> shops=new HashMap<>();
            for(Shop s:data.shops){
                long shop=s.id.equals("sport")?venue:db.insert("""
                    INSERT INTO jc_shop(merchant_id,region_id,category_id,name,address,lng,lat,hours,cover,avg_price,status)
                    VALUES(?,?,?,?,?,0,0,?,?,?,'OPEN')
                    """,merchant,region,db.id("SELECT id FROM jc_category WHERE name=?",s.category),s.name,s.address,
                        s.hours,s.cover,s.price);
                shops.put(s.id,shop);
                db.exec("""
                    INSERT INTO jc_shop_card(shop_id,slug,picture,original_price,distance_m,rating)
                    VALUES(?,?,?,?,?,?)
                    """,shop,p.city+"-"+s.id,s.picture,s.original,s.distance,s.rating);
                if(shop==venue) continue;
                long product=db.insert("""
                    INSERT INTO jc_product(shop_id,name,description,price,stock,status) VALUES(?,?,?,?,200,'ON')
                    """,shop,s.product,s.description,s.price);
                if(Set.of("cafe","grill","live").contains(s.id))
                    db.exec("INSERT INTO jc_deal(product_id,price,members,minutes,status) VALUES(?,?,2,30,'ON')",
                            product,s.price*8/10);
            }
            for(int i=data.news.size()-1;i>=0;i--){
                var a=data.news.get(i);
                long news=db.insert("""
                    INSERT INTO jc_news(region_id,title,category,content,source_url,published_at,status)
                    VALUES(?,?,'HOT',?,'',NOW(),'PUBLISHED')
                    """,region,a.title,a.body);
                db.exec("INSERT INTO jc_news_card(news_id,subtitle,label,featured) VALUES(?,?,?,?)",
                        news,a.subtitle,a.category,a.featured);
            }
            for(int i=data.notes.size()-1;i>=0;i--){
                var n=data.notes.get(i);
                long author=authors.computeIfAbsent(n.author,name->db.insert("""
                    INSERT INTO jc_user(phone,nickname,status,points,growth) VALUES(?,?,'ACTIVE',0,0)
                    ""","D-"+UUID.randomUUID().toString().substring(0,18),name));
                long id=db.insert("""
                    INSERT INTO jc_note(user_id,shop_id,title,content,images,status) VALUES(?,?,?,?,JSON_ARRAY(?),'PUBLISHED')
                    """,author,shops.getOrDefault(n.shop,0L),n.title,n.content,n.image);
                db.exec("INSERT INTO jc_note_card(note_id,region_id,topic,height) VALUES(?,?,?,?)",id,region,n.topic,n.height);
            }
            for(Coupon c:data.coupons){
                if(Boolean.TRUE.equals(c.flash)) continue; // Weekly batches are created by the coupon service.
                long id=db.insert("""
                    INSERT INTO jc_coupon(shop_id,name,kind,threshold,discount,stock,starts_at,ends_at,valid_until)
                    VALUES(?,?,'NORMAL',?,?,?,NOW(),NOW()+INTERVAL 1 YEAR,NOW()+INTERVAL 1 YEAR+INTERVAL 30 DAY)
                    """,shops.get(c.shop),c.title,c.threshold,c.discount,c.stock);
                db.exec("INSERT INTO jc_coupon_info(coupon_id,region_id) VALUES(?,?)",id,region);
                if(c.cost!=null)db.exec("INSERT INTO jc_reward(coupon_id,cost,stock,status) VALUES(?,?,?,'ON')",id,c.cost,c.stock);
            }
        }
    }
}
