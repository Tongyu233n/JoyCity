package com.tongyu.joycity.trade;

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
class TradeController {
    private final CityDb db;
    private final StoreOrders orders;
    TradeController(CityDb db,StoreOrders orders){this.db=db;this.orders=orders;}

    private static final String ORDERS="""
        SELECT CAST(o.id AS CHAR) id, CAST(o.shop_id AS CHAR) shop, COALESCE(l.title,CONCAT('场馆预约 · ',ct.name)) title, IFNULL(l.shop_name,s.name) shopName, o.slot_id venueSlot, o.original price,
               o.payable amount, CAST(l.visit_day AS CHAR) day, l.team_role AS `group`, CAST(o.team_id AS CHAR) teamId,
               UNIX_TIMESTAMP(o.created_at)*1000 created, UNIX_TIMESTAMP(o.paid_at)*1000 paid,
               UNIX_TIMESTAMP(v.created_at)*1000 used,UNIX_TIMESTAMP(p.created_at)*1000 refund,
               UNIX_TIMESTAMP(IF(o.status='PAID',t.expires_at,o.expires_at))*1000 expires,
               CASE o.status WHEN 'UNPAID' THEN '待支付' WHEN 'PAID' THEN '拼团中' WHEN 'READY' THEN '待核销'
               WHEN 'USED' THEN '已完成' WHEN 'CANCELLED' THEN '已取消' WHEN 'REFUNDED' THEN '已退款' END status,
               IF(? AND o.status='READY',o.verify_code,NULL) code,r.name city,
               rv.rating reviewRating,rv.content reviewContent,rv.reply reviewReply
        FROM jc_orders o LEFT JOIN jc_order_line l ON l.order_id=o.id
        LEFT JOIN jc_slot st ON st.id=o.slot_id LEFT JOIN jc_court ct ON ct.id=st.court_id
        JOIN jc_shop s ON o.shop_id=s.id JOIN jc_region r ON r.id=s.region_id
        LEFT JOIN jc_team t ON o.team_id=t.id LEFT JOIN jc_verification v ON v.order_id=o.id
        LEFT JOIN jc_payment p ON p.order_id=o.id AND p.kind='REFUND'
        LEFT JOIN jc_review rv ON rv.order_id=o.id
        """;

    @GetMapping("/me/trade")
    ApiResult<?> trade(@RequestAttribute Principal principal,@RequestParam String city) {
        long user=principal.userId(),region=db.city(city);
        return success(Map.of(
            "orders",db.rows(ORDERS+" WHERE o.user_id=? AND o.product_id IS NOT NULL ORDER BY o.id DESC",true,user),
            "wallet",db.rows("""
                SELECT CAST(c.id AS CHAR) id, CAST(c.shop_id AS CHAR) shop,c.name title,c.threshold,c.discount,
                CAST(DATE(c.valid_until+INTERVAL 8 HOUR) AS CHAR) until,UNIX_TIMESTAMP(w.created_at)*1000 claimed,
                CAST((SELECT o.id FROM jc_orders o WHERE o.wallet_id=w.id AND o.status NOT IN ('CANCELLED','REFUNDED')
                    ORDER BY o.id DESC LIMIT 1) AS CHAR) AS `order`
                FROM jc_wallet w JOIN jc_coupon c ON c.id=w.coupon_id JOIN jc_coupon_info i ON i.coupon_id=c.id
                WHERE w.user_id=? AND i.region_id=? ORDER BY w.id DESC
                """,user,region),
            "claims",db.rows("""
                SELECT CAST(a.id AS CHAR) id, CAST(c.id AS CHAR) batch,c.name title,
                UNIX_TIMESTAMP(a.created_at)*1000 created, a.reason,
                CASE a.status WHEN 'SUCCESS' THEN '领取成功' WHEN 'PENDING' THEN '排队中' ELSE '领取失败' END status
                FROM jc_claim a JOIN jc_coupon c ON a.coupon_id=c.id JOIN jc_coupon_info i ON i.coupon_id=c.id
                WHERE a.user_id=? AND i.region_id=? ORDER BY a.id DESC LIMIT 30
                """,user,region),
            "reminders",db.jdbc.queryForList("SELECT CAST(coupon_id AS CHAR) FROM jc_reminder WHERE user_id=?",String.class,user)));
    }

    @Access(PUBLIC)
    @GetMapping("/teams")
    ApiResult<?> forming(@RequestParam String city){
        return success(db.rows("""
            SELECT CAST(t.id AS CHAR) id,CAST(s.id AS CHAR) shop, CAST(t.leader_id AS CHAR) leaderId,
            u.nickname leader,UNIX_TIMESTAMP(t.expires_at)*1000 expires,d.price
            FROM jc_team t JOIN jc_deal d ON d.id=t.deal_id JOIN jc_product p ON p.id=d.product_id
            JOIN jc_shop s ON s.id=p.shop_id JOIN jc_user u ON u.id=t.leader_id
            WHERE s.region_id=? AND s.status='OPEN' AND d.status='ON' AND p.status='ON' AND t.status='FORMING'
            AND t.expires_at>NOW() AND p.stock>0 AND EXISTS(SELECT 1 FROM jc_orders o WHERE o.team_id=t.id
                  AND o.user_id=t.leader_id AND o.status='PAID')
            AND (SELECT COUNT(*) FROM jc_team_member WHERE team_id=t.id)<d.members ORDER BY t.expires_at
            """,db.city(city)));
    }

    record Buy(@Positive long productId, @Positive Long couponId, @Positive Long dealId,@Positive Long teamId,
               LocalDate day,@Min(0) int price,@Min(0) int due){}
    @PostMapping("/shop-orders")
    ApiResult<?> create(@RequestAttribute Principal principal,
                         @RequestHeader("Idempotency-Key") @NotBlank @Size(max=128) String key,
                         @Valid @RequestBody Buy body) {
        return success(Map.of("id",String.valueOf(orders.create(principal.userId(),key,body))));
    }

    @PostMapping("/shop-orders/{id}/pay")
    ApiResult<?> pay(@RequestAttribute Principal principal,@PathVariable long id){
        orders.pay(principal.userId(),id);
        return success(true);
    }

    @PostMapping("/shop-orders/{id}/cancel")
    ApiResult<?> cancel(@RequestAttribute Principal principal,@PathVariable long id){
        orders.release(principal.userId(),id,false);
        return success(true);
    }

    @PostMapping("/shop-orders/{id}/refund")
    ApiResult<?> refund(@RequestAttribute Principal principal,@PathVariable long id){
        orders.release(principal.userId(),id,true);
        return success(true);
    }

    @Access({MERCHANT,PLATFORM})
    @GetMapping("/staff/orders")
    ApiResult<?> manage(@RequestAttribute Principal principal,@RequestParam String city,@RequestParam(required=false) Long shop){
        if(principal.scope()==PLATFORM) return success(db.rows(ORDERS+" WHERE s.region_id=? ORDER BY o.id DESC LIMIT 1000",false,db.city(city)));
        require(shop!=null,INVALID,"请选择门店");
        db.ownShop(principal.userId(),shop);
        return success(db.rows(ORDERS+" WHERE o.shop_id=? AND o.product_id IS NOT NULL ORDER BY o.id DESC LIMIT 1000",false,shop));
    }

    record Verify(@Positive long shopId,@NotBlank @Pattern(regexp="[0-9a-fA-F]{12}") String code){}
    @Access(MERCHANT)
    @PostMapping("/merchant/shop-orders/verify")
    ApiResult<?> verify(@RequestAttribute Principal principal,@RequestBody @Valid Verify body){
        return success(Map.of("id",orders.verify(principal.userId(),body.shopId,body.code.toUpperCase(Locale.ROOT))));
    }
}
