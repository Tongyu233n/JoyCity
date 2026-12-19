package com.tongyu.joycity.reservation;

import java.time.*;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.tongyu.joycity.reservation.VenueRules.*;

/** Opt-in, fictional fixtures. Demo phones contain letters, so the normal login paths cannot issue these roles. */
@Service
@ConditionalOnProperty(name="joycity.venue-demo",havingValue="true")
class VenueFixtures {
    private static final List<String> CITIES = List.of("长春","杭州","深圳","哈尔滨");
    private static final List<String> STREETS = List.of("红旗街","湖滨路","海岸城","中央大街");
    private final VenueData data;

    VenueFixtures(VenueData data) {
        this.data=data;
    }

    record Round(long shopId,long slotId, LocalDate day, List<Long> players,long operator) {}

    private long user(String name) {
        String alias="D-"+UUID.randomUUID().toString().replace("-","").substring(0,18);
        return data.insert("INSERT INTO jc_user(phone,nickname,status,points,growth) VALUES(?,?,'ACTIVE',0,0)",
                alias,name);
    }

    private long merchant(long owner) {
        long file=data.insert("INSERT INTO jc_file(owner_id,path,mime,bytes) VALUES(?,?,?,0)",
                owner,"demo/venue/"+owner,"application/x-joycity-sample");
        return data.insert("""
            INSERT INTO jc_merchant(owner_id,name,license_file_id,status) VALUES(?,'悦享运动 · 体验商户',?,'APPROVED')
            """,owner,file);
    }

    private long shop(long merchant, String city, String name, String address, String seed, List<Long> players) {
        var regions=data.jdbc().queryForList(
                "SELECT id FROM jc_region WHERE name=? AND level='CITY' ORDER BY id LIMIT 1",Long.class,city);
        long region=regions.isEmpty()?data.insert("INSERT INTO jc_region(name,level) VALUES(?,'CITY')",city):regions.get(0);
        data.jdbc().update("INSERT INTO jc_category(name) VALUES('运动场馆') ON DUPLICATE KEY UPDATE name=name");
        long category=data.id("SELECT id FROM jc_category WHERE name='运动场馆'");
        long shop=data.insert("""
            INSERT INTO jc_shop(merchant_id,region_id,category_id,name,address,lng,lat,hours,avg_price,status)
            VALUES(?,?,?,?,?,0,0,'09:00 – 22:00',4800,'OPEN')
            """,merchant,region,category,name,address);
        if (players.isEmpty()) {
            data.jdbc().update("INSERT INTO jc_venue_demo(shop_id,seed_key,audience) VALUES(?,?,'SAMPLE')",shop,seed);
        } else {
            data.jdbc().update("""
                INSERT INTO jc_venue_demo(shop_id,seed_key,audience,player_a,player_b,player_c)
                VALUES(?,?,'PRIVATE',?,?,?)
                """,shop,seed,players.get(0),players.get(1),players.get(2));
        }
        return shop;
    }

    // Every round has a private venue, operator and players. No real shop or user is repurposed.
    @Transactional
    public Round createRound() {
        var players=List.of(user("小满"),user("阿川"),user("小鹿"));
        long operator=user("值班员");
        long shop=shop(merchant(operator),"长春","新羽运动中心 · 体验场","独立体验场，不对外售卖",
                "trial-"+UUID.randomUUID(),players);
        long court=data.insert("INSERT INTO jc_court(shop_id,name) VALUES(?,'1 号场')",shop);
        var at=now();
        // Keep the whole demonstration inside the same real check-in window as normal bookings.
        var start=Instant.ofEpochSecond((at.getEpochSecond()/300+5)*300);
        long slot=data.insert("""
            INSERT INTO jc_slot(court_id,starts_at,ends_at,opens_at,price) VALUES(?,?,?,?,6800)
            """,court,utc(start),utc(start.plusSeconds(3600)),utc(at));
        return new Round(shop,slot,start.atZone(CITY).toLocalDate(),players,operator);
    }

    long sampleOperator() {
        return data.id("""
            SELECT m.owner_id FROM jc_venue_demo d JOIN jc_shop v ON v.id=d.shop_id
            JOIN jc_merchant m ON v.merchant_id=m.id JOIN jc_user u ON u.id=m.owner_id
            WHERE d.audience='SAMPLE' AND d.seed_key='sample-0' AND u.phone LIKE 'D-%'
              AND NOT EXISTS (SELECT 1 FROM jc_merchant other WHERE other.owner_id=u.id AND other.id<>m.id)
              AND NOT EXISTS (SELECT 1 FROM jc_shop s LEFT JOIN jc_venue_demo x ON s.id=x.shop_id
                 WHERE s.merchant_id=m.id AND (x.audience IS NULL OR x.audience<>'SAMPLE'))
            """);
    }

    @Transactional
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron="0 0 0 * * *",zone="Asia/Shanghai")
    public void prepareWeek() {
        var sample=data.jdbc().queryForList("""
            SELECT s.merchant_id FROM jc_venue_demo d JOIN jc_shop s ON s.id=d.shop_id
            WHERE d.seed_key='sample-0' AND d.audience='SAMPLE'
            """,Long.class);
        long merchant=sample.isEmpty()?merchant(user("示例球馆值班员")):sample.get(0);
        LocalDate today=LocalDate.now(CITY);
        for(int i=0;i<CITIES.size();i++) {
            String seed="sample-"+i;
            var existing=data.jdbc().queryForList("SELECT shop_id FROM jc_venue_demo WHERE seed_key=?",Long.class,seed);
            long shop=existing.isEmpty()?shop(merchant,CITIES.get(i),"新羽运动中心",
                STREETS.get(i)+" 体育公园 · 示例场馆",seed,List.of()):existing.get(0);
            for(int c=1;c<=4;c++) {
                data.jdbc().update("INSERT INTO jc_court(shop_id,name) VALUES(?,?) ON DUPLICATE KEY UPDATE name=name",
                        shop,c+" 号场");
                long court=data.id("SELECT id FROM jc_court WHERE shop_id=? AND name=?",shop,c+" 号场");
                var batch=new ArrayList<Object[]>();
                for(int day=0;day<7;day++) for(int h=9;h<=21;h++) {
                    var start=today.plusDays(day).atTime(h,0).atZone(CITY);
                    var opens=start.toLocalDate().minusDays(5).atTime(8,0).atZone(CITY);
                    int price=h>=18 && h<=20?6800:h<12?3800:4800;
                    batch.add(new Object[]{court,utc(start.toInstant()),utc(start.plusHours(1).toInstant()),
                            utc(opens.toInstant()),price});
                }
                // Re-running the seed never overwrites price, state or release time chosen at the desk.
                data.jdbc().batchUpdate("""
                    INSERT INTO jc_slot(court_id,starts_at,ends_at,opens_at,price) VALUES(?,?,?,?,?)
                    ON DUPLICATE KEY UPDATE id=id
                    """,batch);
            }
        }
    }
}
