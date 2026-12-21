package com.tongyu.joycity.marketing;

import com.tongyu.joycity.framework.CityDb;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CouponJobs {
    private final CityDb db;
    CouponJobs(CityDb db){this.db=db;}

    @Scheduled(fixedDelay=10000)
    @Transactional
    public void remind() {
        var rows=db.rows("""
            SELECT r.id,r.user_id,c.name,c.id coupon FROM jc_reminder r JOIN jc_coupon c ON c.id=r.coupon_id
            JOIN jc_coupon_info i ON i.coupon_id=c.id
            WHERE c.starts_at<=NOW() AND c.ends_at>NOW() AND c.stock>0 AND i.paused=0 LIMIT 200 FOR UPDATE SKIP LOCKED
            """);
        for(var row:rows) {
            db.message(((Number)row.get("user_id")).longValue(),"coupon-reminder-"+row.get("coupon"),
                    "你订阅的优惠券开抢了",row.get("name").toString(),"/coupons");
            db.exec("DELETE FROM jc_reminder WHERE id=?",row.get("id"));
        }
        db.exec("DELETE r FROM jc_reminder r JOIN jc_coupon c ON c.id=r.coupon_id WHERE c.ends_at<=NOW()");
    }
}

@Service
@ConditionalOnProperty(name="joycity.venue-demo",havingValue="true")
class FridayOffer {
    private final CityDb db;
    FridayOffer(CityDb db){this.db=db;}

    @Scheduled(fixedDelay=3600000)
    @Transactional
    public void prepare(){
        var today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var fri=today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY));
        if(db.exec("INSERT IGNORE INTO jc_seed(seed_key) VALUES(?)","friday-"+fri)==0)return;
        var start=fri.atTime(12,0);
        var end=fri.atTime(16,0);
        for(var city:db.jdbc.queryForList("SELECT id FROM jc_region WHERE level='CITY'",Long.class)){
            long coupon=db.insert("""
                INSERT INTO jc_coupon(name,kind,threshold,discount,stock,starts_at,ends_at,valid_until)
                VALUES('悦享星期五 · 城市券','FLASH',20000,10000,120,?,?,?)
                """,start,end,end.plusDays(7).minusSeconds(1));
            db.exec("INSERT INTO jc_coupon_info(coupon_id,region_id) VALUES(?,?)",coupon,city);
        }
    }
}
