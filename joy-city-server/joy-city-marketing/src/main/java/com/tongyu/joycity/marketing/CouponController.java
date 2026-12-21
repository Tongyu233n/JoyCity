package com.tongyu.joycity.marketing;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.*;
import com.tongyu.joycity.framework.Sessions.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.tongyu.joycity.framework.Sessions.Scope.*;
import static com.tongyu.joycity.framework.CityDb.require;
import static com.tongyu.joycity.common.ApiResult.success;
import static com.tongyu.joycity.common.ErrorCode.*;

@RestController
class CouponController {
    private final CityDb db;
    CouponController(CityDb db){this.db=db;}
    private static final String SELECT="""
        SELECT CAST(c.id AS CHAR) id,c.name title,c.threshold,c.discount,c.stock,c.kind='FLASH' flash,
            CAST(c.shop_id AS CHAR) shop,s.name shopName,r.cost,i.paused,
            UNIX_TIMESTAMP(c.starts_at)*1000 starts,UNIX_TIMESTAMP(c.ends_at)*1000 ends,
            CAST(DATE(c.valid_until+INTERVAL 8 HOUR) AS CHAR) until,
            (SELECT COUNT(*) FROM jc_wallet w WHERE w.coupon_id=c.id) claimed
        FROM jc_coupon c JOIN jc_coupon_info i ON i.coupon_id=c.id
        LEFT JOIN jc_reward r ON r.coupon_id=c.id LEFT JOIN jc_shop s ON s.id=c.shop_id
        WHERE i.region_id=?
        """;

    @Access(PUBLIC)
    @GetMapping("/coupons")
    ApiResult<?> list(@RequestParam String city) {
        return success(db.rows(SELECT+"""
            AND i.paused=0 AND c.ends_at>NOW() AND (s.id IS NULL OR s.status='OPEN')
            ORDER BY c.kind='FLASH' DESC,c.starts_at<=NOW() DESC,c.id DESC
            """,db.city(city)));
    }

    @Access({MERCHANT,PLATFORM})
    @GetMapping("/staff/coupons")
    ApiResult<?> manage(@RequestAttribute Principal principal,@RequestParam String city,@RequestParam(required=false) Long shop){
        long region=db.city(city);
        if(principal.scope()==PLATFORM)return success(db.rows(SELECT+" AND c.shop_id IS NULL ORDER BY c.id DESC",region));
        require(shop!=null,INVALID,"请选择门店");
        db.ownShop(principal.userId(),shop);
        return success(db.rows(SELECT+" AND c.shop_id=? ORDER BY c.id DESC",region,shop));
    }

    record Batch(@NotBlank String city,Long shop,@NotBlank @Size(max=80) String title,
                 @Min(1) @Max(10000000) int threshold,@Min(1) @Max(10000000) int discount,
                 @Min(1) @Max(1000000) int stock, @Min(1) @Max(100000) Integer cost,
                 @NotNull Boolean flash, Instant starts,@Min(1) @Max(90) int days){}

    private void authorize(Principal principal,Long shop){
        if(principal.scope()==MERCHANT){
            require(shop!=null,INVALID,"请选择门店");
            db.ownShop(principal.userId(),shop);
        }else require(shop==null,INVALID,"平台券面向全城");
    }

    @Access({MERCHANT,PLATFORM})
    @PostMapping("/staff/coupons")
    @Transactional
    public ApiResult<?> issue(@RequestAttribute Principal principal,@Valid @RequestBody Batch body){
        authorize(principal,body.shop);
        long region=db.city(body.city);
        if(body.shop!=null){
            db.id("""
                SELECT s.id FROM jc_shop s JOIN jc_category c ON s.category_id=c.id
                WHERE s.id=? AND s.region_id=? AND c.name<>'运动场馆'
                """,body.shop,region);
            require(body.cost==null,INVALID,"门店券不支持扣除平台积分");
        }
        require(body.threshold>=body.discount,INVALID,"使用门槛不能低于抵扣金额");
        require(!(body.flash&&body.cost!=null),INVALID,"积分兑换不可同时设为限时抢券");
        Instant start=body.starts==null?Instant.now():body.starts;
        require(start.isAfter(Instant.now().minusSeconds(120))&&start.isBefore(Instant.now().plus(Duration.ofDays(365))),
                INVALID,"开抢时间须在未来一年内");
        var begin=LocalDateTime.ofInstant(start,ZoneOffset.UTC);
        var end=begin.plusDays(body.days);
        long id=db.insert("""
            INSERT INTO jc_coupon(shop_id,name,kind,threshold,discount,stock,starts_at,ends_at,valid_until)
            VALUES(?,?,?,?,?,?,?,?,?)
            """,body.shop,body.title.strip(),body.flash?"FLASH":"NORMAL",body.threshold,body.discount,body.stock,begin,end,
                end.plusHours(8).toLocalDate().plusDays(8).atStartOfDay().minusHours(8).minusSeconds(1));
        db.exec("INSERT INTO jc_coupon_info(coupon_id,region_id) VALUES(?,?)",id,region);
        if(body.cost!=null)db.exec("INSERT INTO jc_reward(coupon_id,cost,stock,status) VALUES(?,?,?,'ON')",id,body.cost,body.stock);
        db.audit(principal.userId(),"COUPON_CREATE",id,body.city+" · "+body.title+" · "+body.stock+" 张");
        String event="coupon-new-"+id;
        db.exec("""
            INSERT IGNORE INTO jc_message(user_id,event_key,title,content)
            SELECT user_id,?,'有新的优惠可领',? FROM jc_preference
            WHERE region_id=? AND label='优惠活动' AND enabled=1
            """,event,body.title,region);
        db.exec("INSERT INTO jc_message_link(message_id,path) SELECT id,? FROM jc_message WHERE event_key=?",
                body.cost==null?"/coupons":"/points",event);
        return success(Map.of("id",id));
    }

    @Access({MERCHANT,PLATFORM})
    @PutMapping("/staff/coupons/{id}")
    @Transactional
    public ApiResult<?> pause(@RequestAttribute Principal principal,@PathVariable long id,@RequestParam boolean paused){
        var c=db.one("SELECT shop_id,name FROM jc_coupon WHERE id=? FOR UPDATE",id);
        authorize(principal,c.get("shop_id") instanceof Number n?n.longValue():null);
        db.exec("UPDATE jc_coupon_info SET paused=? WHERE coupon_id=?",paused,id);
        db.audit(principal.userId(),"COUPON_STATE",id,(paused?"暂停发放 · ":"恢复发放 · ")+c.get("name"));
        return success(true);
    }

    @PostMapping("/coupons/{id}/claim")
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public ApiResult<?> claim(@RequestAttribute Principal principal,@PathVariable long id,
                              @RequestHeader("Idempotency-Key") @NotBlank @Size(max=128) String key){
        long uid=principal.userId();
        db.id("SELECT id FROM jc_user WHERE id=? FOR UPDATE",uid);
        var replay=db.find("SELECT coupon_id FROM jc_claim WHERE user_id=? AND request_key=?",uid,key);
        if(replay!=null){
            require(replay==id,CONFLICT,"请求已用于其他优惠券");
            return success(true);
        }
        require(db.find("SELECT id FROM jc_wallet WHERE user_id=? AND coupon_id=?",uid,id)==null,CONFLICT,"已领取过本批次");
        require(db.exec("""
            UPDATE jc_coupon c JOIN jc_coupon_info i ON i.coupon_id=c.id
            LEFT JOIN jc_shop s ON s.id=c.shop_id SET c.stock=c.stock-1
            WHERE c.id=? AND c.stock>0 AND c.starts_at<=NOW() AND c.ends_at>NOW() AND i.paused=0
            AND (c.shop_id IS NULL OR s.status='OPEN')
            """,id)==1,CONFLICT,"优惠券尚未开抢、已领完或已结束");
        long claim=db.insert("INSERT INTO jc_claim(user_id,coupon_id,request_key,status) VALUES(?,?,?,'SUCCESS')",uid,id,key);
        long wallet=db.insert("INSERT INTO jc_wallet(user_id,coupon_id,claim_id,status) VALUES(?,?,?,'AVAILABLE')",uid,id,claim);
        Long reward=db.find("SELECT id FROM jc_reward WHERE coupon_id=? FOR UPDATE",id);
        String title=db.text("SELECT name FROM jc_coupon WHERE id=?",id);
        if(reward!=null){
            long cost=db.id("SELECT cost FROM jc_reward WHERE id=?",reward);
            require(db.exec("UPDATE jc_reward SET stock=stock-1 WHERE id=? AND status='ON' AND stock>0",reward)==1,CONFLICT,"已兑完");
            require(db.exec("UPDATE jc_user SET points=points-? WHERE id=? AND points>=?",cost,uid,cost)==1,CONFLICT,"积分不足");
            db.exec("INSERT INTO jc_exchange(user_id,reward_id,wallet_id,request_key,cost) VALUES(?,?,?,?,?)",uid,reward,wallet,key,cost);
            db.exec("INSERT INTO jc_ledger(user_id,event_key,delta,growth,reason) VALUES(?,?,?,0,?)",
                    uid,"exchange-"+wallet,-cost,"兑换 · "+title);
        }
        db.exec("DELETE FROM jc_reminder WHERE user_id=? AND coupon_id=?",uid,id);
        db.message(uid,"wallet-"+wallet,"优惠券已到账",title,"/wallet");
        return success(true);
    }

    @PutMapping("/coupons/{id}/reminder")
    @Transactional
    public ApiResult<?> remind(@RequestAttribute Principal principal,@PathVariable long id,@RequestParam boolean enabled){
        if(enabled){
            db.id("""
                SELECT c.id FROM jc_coupon c JOIN jc_coupon_info i ON i.coupon_id=c.id
                 WHERE c.id=? AND c.kind='FLASH' AND c.starts_at>NOW() AND i.paused=0
                """,id);
            db.exec("INSERT IGNORE INTO jc_reminder(user_id,coupon_id) VALUES(?,?)",principal.userId(),id);
        }else db.exec("DELETE FROM jc_reminder WHERE user_id=? AND coupon_id=?",principal.userId(),id);
        return success(true);
    }

    record Deal(@NotNull Boolean active,@Min(1) @Max(10000000) Integer price,@Min(5) @Max(1440) Integer minutes){}

    @Access(MERCHANT)
    @PutMapping("/merchant/shops/{shop}/deal")
    @Transactional
    public ApiResult<?> deal(@RequestAttribute Principal principal,@PathVariable long shop,@Valid @RequestBody Deal deal){
        db.ownShop(principal.userId(),shop);
        var item=db.one("""
            SELECT p.id,p.price FROM jc_product p JOIN jc_shop s ON p.shop_id=s.id JOIN jc_category c ON c.id=s.category_id
            WHERE s.id=? AND c.name NOT IN ('运动场馆','景点购票') ORDER BY p.id LIMIT 1 FOR UPDATE
            """,shop);
        long product=((Number)item.get("id")).longValue();
        require(db.find("""
            SELECT t.id FROM jc_team t JOIN jc_deal d ON d.id=t.deal_id
            WHERE d.product_id=? AND t.status='FORMING' AND t.expires_at>NOW()
            """,product)==null,CONFLICT,"已有进行中的团，请等成团或到期后再调整");
        db.exec("UPDATE jc_deal SET status='OFF' WHERE product_id=? AND status='ON'",product);
        if(deal.active){
            require(deal.price!=null&&deal.minutes!=null&&deal.price<((Number)item.get("price")).intValue(),
                    INVALID,"拼团价需低于套餐售价");
            db.exec("INSERT INTO jc_deal(product_id,price,members,minutes,status) VALUES(?,?,2,?,'ON')",
                    product,deal.price,deal.minutes);
        }
        db.audit(principal.userId(),"SHOP_DEAL",shop,deal.active?"开启双人拼团":"暂停双人拼团");
        return success(true);
    }
}
