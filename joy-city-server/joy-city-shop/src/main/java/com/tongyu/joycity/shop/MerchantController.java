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
class MerchantController {
    private final CityDb db;
    private final Images images;
    MerchantController(CityDb db,Images images){this.db=db;this.images=images;}

    private static final String APPLICATIONS="""
        SELECT m.id,m.name, m.status,m.reason,m.license_file_id licenseId,a.shop_name shop,
               r.name city,c.name category,a.address,a.contact, q.shop_id claimId,
               UNIX_TIMESTAMP(m.created_at)*1000 created
        FROM jc_merchant m JOIN jc_application a ON a.merchant_id=m.id
        JOIN jc_region r ON r.id=a.region_id JOIN jc_category c ON c.id=a.category_id
        LEFT JOIN jc_shop_request q ON q.merchant_id=m.id
        """;
    private static final String UNCLAIMED="""
        SELECT s.id,s.name,c.name category,s.address FROM jc_shop s
        JOIN jc_merchant m ON s.merchant_id=m.id JOIN jc_user u ON m.owner_id=u.id
        JOIN jc_category c ON c.id=s.category_id
        WHERE u.phone LIKE 'D-%' AND u.password_hash IS NULL AND s.region_id=?
        """;

    @Access(APPLICANT)
    @GetMapping("/merchants")
    ApiResult<?> mine(@RequestAttribute Principal principal){
        return success(db.rows(APPLICATIONS+" WHERE m.owner_id=? ORDER BY m.id DESC",principal.userId()));
    }

    @Access(APPLICANT)
    @GetMapping("/merchants/available")
    ApiResult<?> available(@RequestParam String city){
        return success(db.rows(UNCLAIMED+" ORDER BY s.id",db.city(city)));
    }

    record Apply(@NotBlank @Size(max=90) String name,@NotBlank String city,@NotBlank String category,
                 @NotBlank @Size(max=90) String shop,@NotBlank @Size(max=180) String address,
                 @NotBlank @Pattern(regexp="[0-9 +()-]{6,32}") String contact,@Positive long licenseId, Long claimId){}

    @Access(APPLICANT)
    @PostMapping("/merchants")
    @Transactional
    public ApiResult<?> apply(@RequestAttribute Principal principal,@Valid @RequestBody Apply form) {
        long uid=principal.userId();
        db.id("SELECT id FROM jc_user WHERE id=? FOR UPDATE",uid);
        images.owned(form.licenseId,uid,"private");
        long region=db.city(form.city);
        long category=db.id("SELECT id FROM jc_category WHERE name=?",form.category);
        require(db.find("""
            SELECT m.id FROM jc_merchant m JOIN jc_application a ON a.merchant_id=m.id
            WHERE m.owner_id=? AND a.region_id=? AND a.shop_name=? AND m.status IN ('PENDING','APPROVED')
            """,uid,region,form.shop.strip())==null,CONFLICT,"该门店已提交，请查看审核进度");
        if(form.claimId!=null) {
            var found=db.one(UNCLAIMED+" AND s.id=?",region,form.claimId);
            require(form.shop.equals(found.get("name"))&&form.category.equals(found.get("category"))&&form.address.equals(found.get("address")),
                    INVALID,"门店信息已变化，请重新选择");
        } else {
            require(db.find("SELECT id FROM jc_shop WHERE region_id=? AND name=? AND address=?",
                    region,form.shop.strip(),form.address.strip())==null,CONFLICT,"门店已存在，请选择认领已有门店");
        }
        long id=db.insert("INSERT INTO jc_merchant(owner_id,name,license_file_id,status) VALUES(?,?,?,'PENDING')",
                uid,form.name.strip(),form.licenseId);
        db.exec("INSERT INTO jc_application(merchant_id,region_id,category_id,shop_name,address,contact) VALUES(?,?,?,?,?,?)",
                id,region,category,form.shop.strip(),form.address.strip(),form.contact.strip());
        if(form.claimId!=null)db.exec("INSERT INTO jc_shop_request(merchant_id,shop_id) VALUES(?,?)",id,form.claimId);
        return success(Map.of("id",id));
    }

    @Access(PLATFORM)
    @GetMapping("/admin/merchants")
    ApiResult<?> pending(@RequestParam String city){
        return success(db.rows(APPLICATIONS+" WHERE a.region_id=? ORDER BY m.status='PENDING' DESC,m.id DESC",db.city(city)));
    }

    record Audit(@NotNull Boolean approved,@Size(max=180) String reason) {}

    @Access(PLATFORM)
    @PostMapping("/admin/merchants/{id}/audit")
    @Transactional
    public ApiResult<?> audit(@RequestAttribute Principal principal,@PathVariable long id,@Valid @RequestBody Audit form){
        var info=db.one("""
            SELECT m.owner_id,m.status,a.region_id,a.category_id,a.shop_name,a.address,a.contact,c.name category,q.shop_id
            FROM jc_merchant m JOIN jc_application a ON m.id=a.merchant_id JOIN jc_category c ON c.id=a.category_id
            LEFT JOIN jc_shop_request q ON q.merchant_id=m.id WHERE m.id=? FOR UPDATE
            """,id);
        long owner=((Number)info.get("owner_id")).longValue();
        require(owner!=principal.userId(),FORBIDDEN,"不允许审核本人的入驻申请");
        require("PENDING".equals(info.get("status")),CONFLICT,"申请已处理");
        require(form.approved || (form.reason!=null&&!form.reason.isBlank()),INVALID,"请填写需要补充的资料");
        db.exec("UPDATE jc_merchant SET status=?,reason=? WHERE id=?",form.approved?"APPROVED":"REJECTED",
                form.approved?null:form.reason.strip(),id);
        long shop=0;
        if(form.approved) {
            if(info.get("shop_id") instanceof Number target){
                shop=target.longValue();
                require(db.exec("""
                    UPDATE jc_shop s JOIN jc_merchant m ON m.id=s.merchant_id JOIN jc_user u ON u.id=m.owner_id
                    SET s.merchant_id=? WHERE s.id=? AND u.phone LIKE 'D-%' AND u.password_hash IS NULL
                    """,id,shop)==1,CONFLICT,"门店已被认领，请重新核实");
            } else {
                db.id("SELECT id FROM jc_region WHERE id=? FOR UPDATE",info.get("region_id"));
                require(db.find("SELECT id FROM jc_shop WHERE region_id=? AND name=? AND address=? FOR UPDATE",
                        info.get("region_id"),info.get("shop_name"),info.get("address"))==null,CONFLICT,"已有相同门店");
                shop=db.insert("""
                    INSERT INTO jc_shop(merchant_id,region_id,category_id,name,address,lng,lat,hours,avg_price,status)
                    VALUES(?,?,?,?,?,0,0,'09:00 – 21:00',0,'CLOSED')
                    """,id,info.get("region_id"),info.get("category_id"),info.get("shop_name"),info.get("address"));
                db.exec("INSERT INTO jc_shop_card(shop_id,picture) VALUES(?,?)",shop,
                        switch(info.get("category").toString()){
                            case "咖啡茶饮" -> "coffee";
                            case "景点购票" -> "lake";
                            case "运动场馆" -> "sky";
                            case "休闲娱乐" -> "live";
                            default -> "eat";
                        });
                if(!"运动场馆".equals(info.get("category"))) db.exec("""
                    INSERT INTO jc_product(shop_id,name,description,price,stock,status) VALUES(?,'','',0,0,'OFF')
                    """,shop);
            }
            db.exec("""
                INSERT INTO jc_shop_contact(shop_id,telephone) VALUES(?,?)
                ON DUPLICATE KEY UPDATE telephone=VALUES(telephone)
                """,shop,info.get("contact"));
            db.exec("INSERT IGNORE INTO jc_user_role(user_id,role_id) SELECT ?,id FROM jc_role WHERE code='MERCHANT'",owner);
        }
        db.audit(principal.userId(),"MERCHANT_AUDIT",id,(form.approved?"通过入驻 · ":"退回申请 · ")+info.get("shop_name"));
        return success(Map.of("shopId",shop));
    }
}
