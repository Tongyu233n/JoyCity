package com.tongyu.joycity.user;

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
class LifeController {
    private final CityDb db;
    LifeController(CityDb db){this.db=db;}

    @GetMapping("/me/life")
    ApiResult<?> life(@RequestAttribute Principal principal,@RequestParam String city){
        long uid=principal.userId(),region=db.city(city);
        return success(Map.of(
            "profile",db.one("SELECT points,growth FROM jc_user WHERE id=?",uid),
            "subscriptions",db.jdbc.queryForList("""
                SELECT label FROM jc_preference WHERE user_id=? AND region_id=? AND enabled=1
                """,String.class,uid,region),
            "checked",db.jdbc.queryForList("""
                SELECT CONCAT(day,shop_id) FROM jc_checkin WHERE user_id=? AND day=DATE(NOW()+INTERVAL 8 HOUR)
                """,String.class,uid),
            "signs",db.jdbc.queryForList("SELECT CAST(day AS CHAR) FROM jc_sign WHERE user_id=? ORDER BY day DESC",String.class,uid),
            "ledger",db.rows("""
                SELECT CAST(id AS CHAR) id,delta,growth,reason,UNIX_TIMESTAMP(created_at)*1000 time
                FROM jc_ledger WHERE user_id=? ORDER BY id DESC LIMIT 200
                """,uid),
            "history",db.jdbc.queryForList("""
                SELECT CAST(v.target_id AS CHAR) FROM jc_visit v JOIN jc_shop s ON s.id=v.target_id
                WHERE v.user_id=? AND s.region_id=? GROUP BY v.target_id ORDER BY MAX(v.id) DESC LIMIT 100
                """,String.class,uid,region),
            "inbox",db.rows("""
                SELECT CAST(m.id AS CHAR) id,title,content body,l.path, UNIX_TIMESTAMP(created_at)*1000 time,
                       read_at IS NOT NULL AS `read`
                FROM jc_message m JOIN jc_message_link l ON l.message_id=m.id
                WHERE m.user_id=? ORDER BY m.id DESC LIMIT 200
                """,uid)));
    }

    @DeleteMapping("/me/history")
    ApiResult<?> clear(@RequestAttribute Principal principal){
        db.exec("DELETE FROM jc_visit WHERE user_id=?",principal.userId());
        return success(true);
    }

    @PostMapping("/me/messages/read")
    ApiResult<?> read(@RequestAttribute Principal principal,@RequestParam(required=false) Long id){
        db.exec("""
            UPDATE jc_message SET read_at=NOW() WHERE user_id=? AND read_at IS NULL AND (? IS NULL OR id=?)
            """,principal.userId(),id,id);
        return success(true);
    }

    record Preference(@NotBlank String city,@NotBlank @Pattern(regexp="区域快讯|优惠活动|关注动态") String label,@NotNull Boolean enabled){}
    @PutMapping("/me/subscriptions")
    ApiResult<?> subscribe(@RequestAttribute Principal principal,@Valid @RequestBody Preference p){
        db.exec("""
            INSERT INTO jc_preference(user_id,region_id,label,enabled) VALUES(?,?,?,?)
            ON DUPLICATE KEY UPDATE enabled=VALUES(enabled)
            """,principal.userId(),db.city(p.city),p.label,p.enabled);
        return success(true);
    }

    @Transactional
    @PostMapping("/me/sign")
    public ApiResult<?> sign(@RequestAttribute Principal principal) {
        long uid=principal.userId();
        LocalDate day=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        require(db.exec("INSERT IGNORE INTO jc_sign(user_id,day) VALUES(?,?)",uid,day)>0,CONFLICT,"今天已签到");
        db.credit(uid,"sign",1,"sign-"+day,"每日签到");
        return success(true);
    }

    @PostMapping("/shops/{id}/checkin")
    @Transactional
    public ApiResult<?> visit(@PathVariable long id,@RequestAttribute Principal principal){
        long uid=principal.userId();
        LocalDate day=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        require(db.find("""
            SELECT v.id FROM jc_verification v JOIN jc_orders o ON o.id=v.order_id
            WHERE o.shop_id=? AND o.user_id=? AND DATE(v.created_at+INTERVAL 8 HOUR)=?
            """,id,uid,day)!=null,CONFLICT,"请在到店核销当天打卡");
        require(db.exec("INSERT IGNORE INTO jc_checkin(user_id,shop_id,day) VALUES(?,?,?)",uid,id,day)>0,CONFLICT,"本店今日已打卡");
        db.credit(uid,"checkin",1,"checkin-"+day+"-"+id,"到店打卡 · "+db.text("SELECT name FROM jc_shop WHERE id=?",id));
        return success(true);
    }

    @Access(PUBLIC)
    @GetMapping("/membership/rules")
    ApiResult<?> rules(){
        var data=new LinkedHashMap<String,Object>();
        for(var row:db.rows("SELECT code,points,growth FROM jc_rule"))data.put(row.remove("code").toString(),row);
        data.put("levels",db.rows("SELECT name,min_growth AS min,benefits FROM jc_level ORDER BY min_growth"));
        return success(data);
    }

    record Rule(@Min(0) @Max(1000) int points,@Min(0) @Max(1000) int growth){}
    record Level(@NotBlank @Size(max=45) String name,@Min(0) @Max(99999) int min,@NotBlank @Size(max=240) String benefits){}
    record Rules(@Valid @NotNull Rule sign,@Valid @NotNull Rule checkin,@Valid @NotNull Rule purchase,
                 @Valid @NotEmpty @Size(max=12) List<@NotNull Level> levels){}
    @Access(PLATFORM)
    @PutMapping("/admin/membership")
    @Transactional
    public ApiResult<?> update(@RequestAttribute Principal principal,@Valid @RequestBody Rules rules){
        var list=rules.levels;
        require(list.get(0).min==0,INVALID,"第一级成长值需为 0");
        for(int i=1;i<list.size();i++)require(list.get(i).min>list.get(i-1).min,INVALID,"成长值应递增");
        for(String code:List.of("sign","checkin","purchase")){
            Rule rule=code.equals("sign")?rules.sign:code.equals("checkin")?rules.checkin:rules.purchase;
            db.exec("UPDATE jc_rule SET points=?,growth=? WHERE code=?",rule.points,rule.growth,code);
        }
        db.exec("DELETE FROM jc_level");
        for(Level level:list)db.exec("INSERT INTO jc_level(name,min_growth,benefits) VALUES(?,?,?)",level.name,level.min,level.benefits);
        db.audit(principal.userId(),"MEMBER_RULES","global","调整积分与会员等级");
        return success(true);
    }
}
