package com.tongyu.joycity.shop;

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
class ShopController {
    private static final String CITY_SHOPS="""
        SELECT CAST(s.id AS CHAR) id, s.name, r.name city, cat.name category, s.address,s.hours, s.cover image,
               IFNULL(k.picture,'eat') picture, k.slug, k.distance_m distance, t.telephone,t.intro,
               COALESCE(t.revision,0) revision, COALESCE(rev.rating,k.rating,0) rating,
               IFNULL(rev.reviewCount,0) reviewCount, s.status='OPEN' AS `open`,
               p.id productId, COALESCE(p.price,s.avg_price) price, COALESCE(k.original_price,s.avg_price) original,
               COALESCE(p.name,'羽毛球场 1 小时') product,COALESCE(p.description,t.intro,'室内球场，按小时预约。') description,
               IFNULL(p.stock,0) stock, p.status='ON' selling, d.id dealId,d.price groupPrice,d.minutes groupMinutes,
               (SELECT COUNT(*) FROM jc_slot st JOIN jc_court court ON court.id=st.court_id
                 LEFT JOIN jc_booking b ON b.occupied_slot=st.id
                 WHERE court.shop_id=s.id AND st.state='OPEN' AND st.opens_at<=NOW() AND st.starts_at>NOW()
                 AND st.starts_at < DATE(NOW()+INTERVAL 8 HOUR)+INTERVAL 16 HOUR AND b.id IS NULL) available
        FROM jc_shop s JOIN jc_merchant m ON m.id=s.merchant_id AND m.status='APPROVED'
        JOIN jc_region r ON r.id=s.region_id JOIN jc_category cat ON cat.id=s.category_id
        LEFT JOIN jc_shop_card k ON k.shop_id=s.id LEFT JOIN jc_shop_contact t ON t.shop_id=s.id
        LEFT JOIN jc_product p ON p.id=(SELECT MIN(id) FROM jc_product WHERE shop_id=s.id)
        LEFT JOIN jc_deal d ON d.id=(SELECT MAX(id) FROM jc_deal WHERE product_id=p.id AND status='ON')
        LEFT JOIN (SELECT shop_id,ROUND(AVG(rating),1) rating,COUNT(*) reviewCount FROM jc_review GROUP BY shop_id) rev
        ON rev.shop_id=s.id
        WHERE 1=1
        """;
    private final CityDb db;
    private final Images images;

    ShopController(CityDb db, Images images) {this.db=db;this.images=images;}

    @Access(PUBLIC)
    @GetMapping("/shops")
    ApiResult<?> shops(@RequestParam String city){
        return success(db.rows(CITY_SHOPS+"""
             AND s.region_id=? AND s.status='OPEN'
             ORDER BY k.distance_m IS NULL,k.distance_m,s.id
             """,db.city(city)));
    }

    @Access(PUBLIC)
    @GetMapping("/shops/{id}")
    ApiResult<?> shop(@PathVariable long id){
        return success(db.one(CITY_SHOPS+" AND s.id=? AND s.status='OPEN'",id));
    }

    @Access(PUBLIC)
    @GetMapping("/shops/{id}/tickets")
    ApiResult<?> tickets(@PathVariable long id) {
        return success(db.rows("""
            WITH RECURSIVE days(dt) AS (
             SELECT DATE(NOW()+INTERVAL 8 HOUR)
             UNION ALL SELECT dt+INTERVAL 1 DAY FROM days WHERE dt<DATE(NOW()+INTERVAL 8 HOUR)+INTERVAL 29 DAY)
            SELECT CAST(dt AS CHAR) day,COALESCE(k.capacity-k.reserved,p.stock) remaining FROM days
            JOIN jc_product p ON p.shop_id=? AND p.status='ON'
            JOIN jc_shop s ON s.id=p.shop_id AND s.status='OPEN'
            JOIN jc_category c ON c.id=s.category_id AND c.name='景点购票'
            LEFT JOIN jc_shop_stock k ON k.product_id=p.id AND k.visit_day=days.dt ORDER BY dt
            """,id));
    }

    @Access(MERCHANT)
    @GetMapping("/merchant/shops/{id}")
    ApiResult<?> own(@PathVariable long id,@RequestAttribute Principal principal){
        db.ownShop(principal.userId(),id);
        return success(db.one(CITY_SHOPS+" AND s.id=?",id));
    }

    record Store(@NotBlank @Size(max=90) String name, @NotBlank @Size(max=180) String address,
                 @NotBlank @Pattern(regexp="([01][0-9]|2[0-3]):[0-5][0-9] – ([01][0-9]|2[0-3]):[0-5][0-9]") String hours,
                 @Pattern(regexp="[0-9 +()-]{0,32}") String telephone,@Size(max=600) String intro,
                 Long coverId, Boolean removeCover, @NotNull Boolean open,
                 @Size(max=90) String product, @Size(max=3000) String description, @Max(10000000) @Min(0) Integer price,
                 @Max(10000000) @Min(0) Integer original, @Max(1000000) @Min(0) Integer stock,
                 @Min(0) @Max(1000000) Integer initialStock, Boolean selling, @NotNull Integer revision) {}

    @Access(MERCHANT)
    @PutMapping("/merchant/shops/{id}")
    @Transactional
    public ApiResult<?> save(@PathVariable long id,@RequestAttribute Principal principal,@Valid @RequestBody Store body){
        long uid=principal.userId();
        db.ownShop(uid,id);
        var shop=db.one("""
            SELECT s.cover,c.name category FROM jc_shop s JOIN jc_category c ON s.category_id=c.id
            WHERE s.id=? FOR UPDATE
            """,id);
        var version=db.find("SELECT revision FROM jc_shop_contact WHERE shop_id=? FOR UPDATE",id);
        require(Objects.equals(body.revision.longValue(),version==null?0L:version),CONFLICT,"门店资料已更新，请刷新后再修改");
        String cover=body.coverId!=null?images.owned(body.coverId,uid,"store"):
                Boolean.TRUE.equals(body.removeCover)?null:(String)shop.get("cover");
        boolean venue="运动场馆".equals(shop.get("category"));
        if(!venue){
            require(body.product!=null&&!body.product.isBlank() && body.description!=null&&!body.description.isBlank()
                    && body.original!=null && body.price!=null && body.price>0 && body.original>=body.price && body.stock!=null,
                    INVALID,"请填写套餐名称、说明、价格与库存，原价需不低于售价");
            long product=db.id("SELECT id FROM jc_product WHERE shop_id=? ORDER BY id LIMIT 1 FOR UPDATE",id);
            long current=db.id("SELECT stock FROM jc_product WHERE id=? FOR UPDATE",product);
            // Preserve concurrent reservations when the merchant edits unrelated fields.
            long stock=Objects.equals(body.initialStock,body.stock)?current:body.stock;
            if (stock!=current)
                require(body.initialStock!=null && body.initialStock==current,CONFLICT,"库存已变化，请刷新门店后再调整数量");
            require(db.find("SELECT id FROM jc_deal WHERE product_id=? AND status='ON' AND price>=?",product,body.price)==null,
                    CONFLICT,"请先调整拼团价，拼团价需低于售价");
            db.exec("UPDATE jc_product SET name=?,description=?,price=?,stock=?,status=? WHERE id=?",
                    body.product.strip(),body.description.strip(),body.price,stock,Boolean.TRUE.equals(body.selling)?"ON":"OFF",product);
            db.exec("UPDATE jc_shop_card SET original_price=? WHERE shop_id=?",body.original,id);
        }
        db.exec("""
            UPDATE jc_shop SET name=?,address=?,hours=?,cover=?,avg_price=COALESCE(?,avg_price),status=? WHERE id=?
            """,body.name.strip(),body.address.strip(),body.hours,cover,venue?null:body.price,body.open?"OPEN":"CLOSED",id);
        db.exec("""
            INSERT INTO jc_shop_contact(shop_id,telephone,intro) VALUES(?,?,?)
            ON DUPLICATE KEY UPDATE telephone=VALUES(telephone),intro=VALUES(intro),revision=revision+1
            """,id,body.telephone,Objects.toString(body.intro,""));
        db.audit(uid,"SHOP_EDIT",id,"更新门店 · "+body.name+(body.open?" · 已营业":" · 已休息"));
        return own(id,principal);
    }

    @Access(MERCHANT)
    @GetMapping("/merchant/shops/{id}/tickets")
    ApiResult<?> capacity(@PathVariable long id,@RequestAttribute Principal principal) {
        db.ownShop(principal.userId(),id);
        return success(db.rows("""
            SELECT CAST(k.visit_day AS CHAR) day,k.capacity,k.reserved
            FROM jc_product p JOIN jc_shop_stock k ON k.product_id=p.id
            WHERE p.shop_id=? AND k.visit_day>=DATE(NOW()+INTERVAL 8 HOUR)
            ORDER BY k.visit_day
            """,id));
    }

    @Access(MERCHANT)
    @PutMapping("/merchant/shops/{id}/tickets")
    @Transactional
    public ApiResult<?> capacity(@PathVariable long id,@RequestAttribute Principal principal,
                                 @RequestBody @Valid Quota quota){
        db.ownShop(principal.userId(),id);
        var today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        require(!quota.day.isBefore(today)&&quota.day.isBefore(today.plusDays(30)),INVALID,"仅能调整未来 30 天的余票");
        long product=db.id("""
            SELECT p.id FROM jc_product p JOIN jc_shop s ON p.shop_id=s.id JOIN jc_category c ON c.id=s.category_id
            WHERE p.shop_id=? AND c.name='景点购票' ORDER BY p.id LIMIT 1 FOR UPDATE
            """,id);
        Long booked=db.find("SELECT reserved FROM jc_shop_stock WHERE product_id=? AND visit_day=? FOR UPDATE",product,quota.day);
        require(booked==null || quota.capacity>=booked,CONFLICT,"当日已有 "+booked+" 张订单占用，不能低于已订数量");
        db.exec("""
            INSERT INTO jc_shop_stock(product_id,visit_day,capacity) VALUES(?,?,?)
            ON DUPLICATE KEY UPDATE capacity=VALUES(capacity)
            """,product,quota.day,quota.capacity);
        db.audit(principal.userId(),"TICKET_QUOTA",id,quota.day+" 调整余票上限为 "+quota.capacity);
        return success(true);
    }
    record Quota(@NotNull LocalDate day,@NotNull @Min(0) @Max(1000000) Integer capacity) {}

    @Access(PUBLIC)
    @GetMapping("/reviews")
    ApiResult<?> reviews(@RequestParam String city){
        return success(db.rows("""
            SELECT CAST(v.id AS CHAR) id,CAST(v.shop_id AS CHAR) shop, CAST(v.order_id AS CHAR) AS `order`,
            u.nickname author,v.rating,v.content,v.reply,UNIX_TIMESTAMP(v.created_at)*1000 created
            FROM jc_review v JOIN jc_user u ON u.id=v.user_id JOIN jc_shop s ON s.id=v.shop_id
            WHERE s.region_id=? ORDER BY v.id DESC LIMIT 500
            """,db.city(city)));
    }

    record Review(@NotNull @Min(1) @Max(5) Integer rating,@NotBlank @Size(max=1500) String content) {}
    @PostMapping("/orders/{id}/review")
    @Transactional
    public ApiResult<?> review(@RequestAttribute Principal principal,@PathVariable long id,@Valid @RequestBody Review body){
        long uid=principal.userId();
        long shop=db.id("SELECT shop_id FROM jc_orders WHERE id=? AND user_id=? AND status='USED' FOR UPDATE",id,uid);
        db.exec("INSERT INTO jc_review(order_id,user_id,shop_id,rating,content) VALUES(?,?,?,?,?)",id,uid,shop,body.rating,body.content.strip());
        return success(true);
    }

    record Reply(@NotBlank @Size(max=1000) String reply) {}
    @Access(MERCHANT)
    @GetMapping("/merchant/shops/{shop}/reviews")
    ApiResult<?> shopReviews(@RequestAttribute Principal principal,@PathVariable long shop){
        db.ownShop(principal.userId(),shop);
        return success(db.rows("""
            SELECT v.id, v.rating,v.content,v.reply,u.nickname author,UNIX_TIMESTAMP(v.created_at)*1000 created
            FROM jc_review v JOIN jc_user u ON u.id=v.user_id WHERE v.shop_id=? ORDER BY v.id DESC
            """,shop));
    }

    @Access(MERCHANT)
    @PutMapping("/merchant/reviews/{id}/reply")
    @Transactional
    public ApiResult<?> reply(@RequestAttribute Principal principal,@PathVariable long id,@Valid @RequestBody Reply body){
        var data=db.one("SELECT shop_id,user_id FROM jc_review WHERE id=? FOR UPDATE",id);
        long shop=((Number)data.get("shop_id")).longValue();
        db.ownShop(principal.userId(),shop);
        db.exec("UPDATE jc_review SET reply=? WHERE id=?",body.reply.strip(),id);
        db.message(((Number)data.get("user_id")).longValue(),"reply-"+id,"商家回复了你的评价",body.reply,"/shop/"+shop);
        db.audit(principal.userId(),"REVIEW_REPLY",id,"回复门店评价");
        return success(true);
    }
}
