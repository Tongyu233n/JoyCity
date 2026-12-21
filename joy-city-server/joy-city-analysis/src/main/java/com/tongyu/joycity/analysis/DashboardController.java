package com.tongyu.joycity.analysis;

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
class DashboardController {
    private final CityDb db;
    DashboardController(CityDb db){this.db=db;}
    @Access(PLATFORM)
    @GetMapping("/admin/audit")
    ApiResult<?> audit(){
        return success(db.rows("""
           SELECT a.id,UNIX_TIMESTAMP(a.created_at)*1000 time,u.nickname operator,a.action,a.target,a.detail
           FROM jc_audit a JOIN jc_user u ON u.id=a.user_id ORDER BY a.id DESC LIMIT 500
           """));
    }

    @Access({MERCHANT,PLATFORM})
    @GetMapping("/staff/dashboard")
    ApiResult<?> metrics(@RequestAttribute Principal principal,@RequestParam String city,@RequestParam(required=false) Long shop){
        long region=db.city(city);
        boolean merchant=principal.scope()==MERCHANT;
        if(merchant){
            require(shop!=null,INVALID,"请选择当前门店");
            db.ownShop(principal.userId(),shop);
            db.id("SELECT id FROM jc_shop WHERE region_id=? AND id=?",region,shop);
        } else shop=null;
        Map<String,Object> stats=new LinkedHashMap<>();
        var start=LocalDate.now(ZoneId.of("Asia/Shanghai")).atStartOfDay().minusHours(8);
        stats.put("sales",db.rows("""
            SELECT CAST(DATE(p.created_at+INTERVAL 8 HOUR) AS CHAR) day,
            SUM(IF(p.kind='PAY',p.amount,-CAST(p.amount AS SIGNED))) value
            FROM jc_payment p JOIN jc_orders o ON o.id=p.order_id JOIN jc_shop s ON s.id=o.shop_id
            WHERE s.region_id=? AND (? IS NULL OR s.id=?) AND p.created_at>=?
            GROUP BY day ORDER BY day
            """,region,shop,shop,start.minusDays(6)));
        stats.put("orders",db.id("""
            SELECT COUNT(*) FROM jc_orders o JOIN jc_shop s ON s.id=o.shop_id
            WHERE s.region_id=? AND (? IS NULL OR s.id=?) AND o.created_at>=?
            """,region,shop,shop,start));
        stats.put("ready",db.id("""
            SELECT COUNT(*) FROM jc_orders o JOIN jc_shop s ON s.id=o.shop_id
            WHERE s.region_id=? AND (? IS NULL OR s.id=?) AND o.status='READY'
            """,region,shop,shop));
        stats.put("recent",db.rows("""
            SELECT o.id,s.name shop, COALESCE(l.title,'场馆预约') title, o.status, o.payable amount,
                   UNIX_TIMESTAMP(o.created_at)*1000 created, o.slot_id slot
            FROM jc_orders o JOIN jc_shop s ON s.id=o.shop_id LEFT JOIN jc_order_line l ON l.order_id=o.id
            WHERE s.region_id=? AND (? IS NULL OR s.id=?) ORDER BY o.id DESC LIMIT 8
            """,region,shop,shop));
        stats.put("issued",db.id("""
            SELECT COUNT(*) FROM jc_wallet w JOIN jc_coupon c ON c.id=w.coupon_id JOIN jc_coupon_info i ON i.coupon_id=c.id
            WHERE i.region_id=? AND (? IS NULL OR c.shop_id=?)
            """,region,shop,shop));
        if(merchant){
            stats.put("visible",db.id("SELECT COUNT(*) FROM jc_shop WHERE id=? AND status='OPEN'",shop));
            stats.put("reviews",db.id("SELECT COUNT(*) FROM jc_review WHERE shop_id=? AND reply IS NULL",shop));
            stats.put("free",db.id("""
                SELECT COUNT(*) FROM jc_slot s JOIN jc_court c ON c.id=s.court_id
                LEFT JOIN jc_booking b ON b.occupied_slot=s.id
                WHERE c.shop_id=? AND s.starts_at>NOW() AND s.starts_at<? AND s.state='OPEN' AND b.id IS NULL
                """,shop,start.plusDays(1)));
        }else{
            stats.put("shops",db.id("SELECT COUNT(*) FROM jc_shop WHERE region_id=? AND status='OPEN'",region));
            stats.put("applications",db.id("""
                SELECT COUNT(*) FROM jc_application a JOIN jc_merchant m ON m.id=a.merchant_id
                WHERE a.region_id=? AND m.status='PENDING'
                """,region));
            stats.put("reports",db.id("""
                SELECT COUNT(*) FROM jc_report f LEFT JOIN jc_comment c ON c.id=f.target_id AND f.kind='COMMENT'
                JOIN jc_note_card n ON n.note_id=IF(f.kind='NOTE',f.target_id,c.note_id)
                WHERE n.region_id=? AND f.status='OPEN'
                """,region));
            stats.put("slides",db.id("""
                SELECT COUNT(*) FROM jc_news n JOIN jc_news_card k ON k.news_id=n.id
                WHERE n.region_id=? AND n.status='PUBLISHED' AND k.featured=1 AND k.deleted=0
                """,region));
        }
        return success(stats);
    }
}
