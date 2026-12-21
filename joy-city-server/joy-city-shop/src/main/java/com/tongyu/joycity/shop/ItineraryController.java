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
class ItineraryController {
    private final CityDb db;
    ItineraryController(CityDb db){this.db=db;}

    @GetMapping("/me/itinerary")
    ApiResult<?> plan(@RequestAttribute Principal principal,@RequestParam String city){
        return success(db.rows("""
            SELECT CAST(i.day AS CHAR) day,CAST(i.shop_id AS CHAR) shop,i.minute_of_day minutes,
            s.name,s.address,s.hours,s.status='OPEN' AS `open`
            FROM jc_itinerary i JOIN jc_shop s ON i.shop_id=s.id
            WHERE i.user_id=? AND i.region_id=? AND i.day>=DATE(NOW()+INTERVAL 8 HOUR)-INTERVAL 31 DAY
            ORDER BY i.day,i.minute_of_day
            """,principal.userId(),db.city(city)));
    }

    record Entry(@NotNull LocalDate day,@Positive long shop,@NotNull @Min(0) @Max(1439) Integer minutes){}

    @PutMapping("/me/itinerary")
    @Transactional
    public ApiResult<?> add(@RequestAttribute Principal principal,@Valid @RequestBody Entry body){
        long uid=principal.userId();
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        require(!body.day.isBefore(today)&&!body.day.isAfter(today.plusDays(90)),INVALID,"请安排在未来 90 天内");
        long city=db.id("SELECT region_id FROM jc_shop WHERE id=? AND status='OPEN'",body.shop);
        db.id("SELECT id FROM jc_user WHERE id=? FOR UPDATE",uid);
        require(db.find("SELECT shop_id FROM jc_itinerary WHERE user_id=? AND day=? AND minute_of_day=? AND shop_id<>?",
                        uid,body.day,body.minutes,body.shop)==null,CONFLICT,"这个时间已有安排，请换个时间");
        LocalDateTime at=body.day.atStartOfDay().plusMinutes(body.minutes).minusHours(8);
        require(db.find("""
            SELECT b.id FROM jc_booking b JOIN jc_slot s ON s.id=b.slot_id
            WHERE b.user_id=? AND b.status IN ('CONFIRMED','HELD') AND s.starts_at<=? AND s.ends_at>?
            """,uid,at,at)==null,CONFLICT,"此时段已预约球场，请调整时间");
        db.exec("""
            INSERT INTO jc_itinerary(user_id,region_id,day,shop_id,minute_of_day) VALUES(?,?,?,?,?)
            ON DUPLICATE KEY UPDATE minute_of_day=VALUES(minute_of_day)
            """,uid,city,body.day,body.shop,body.minutes);
        return success(true);
    }

    @DeleteMapping("/me/itinerary/{shop}")
    ApiResult<?> remove(@RequestAttribute Principal principal,@PathVariable long shop,@RequestParam LocalDate day){
        return success(db.exec("DELETE FROM jc_itinerary WHERE user_id=? AND shop_id=? AND day=?",principal.userId(),shop,day)>0);
    }
}
