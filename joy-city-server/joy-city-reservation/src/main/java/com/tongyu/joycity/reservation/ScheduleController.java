package com.tongyu.joycity.reservation;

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
@Access(MERCHANT)
class ScheduleController {
    private final CityDb db;
    ScheduleController(CityDb db){this.db=db;}

    record Batch(@NotBlank @Size(max=40) String court,@NotNull LocalDate day,
                 @Min(1) @Max(14) int days,@Min(0) @Max(23) int fromHour,
                 @Min(1) @Max(24) int toHour,@Min(1) @Max(10000000) int price){}

    @PostMapping("/merchant/venues/{shop}/schedule")
    @Transactional
    public ApiResult<?> create(@RequestAttribute Principal principal,@PathVariable long shop,@RequestBody @Valid Batch body){
        db.ownShop(principal.userId(),shop);
        db.id("""
            SELECT s.id FROM jc_shop s JOIN jc_category c ON c.id=s.category_id
            WHERE s.id=? AND c.name='运动场馆' FOR UPDATE
            """,shop);
        var today=LocalDate.now(VenueRules.CITY);
        require(body.fromHour<body.toHour && !body.day.isBefore(today) && body.day.plusDays(body.days).isBefore(today.plusDays(91)),
                INVALID,"请选择未来 90 天内的有效时段");
        db.exec("INSERT INTO jc_court(shop_id,name) VALUES(?,?) ON DUPLICATE KEY UPDATE id=id",shop,body.court.strip());
        long court=db.id("SELECT id FROM jc_court WHERE shop_id=? AND name=?",shop,body.court.strip());
        int count=0;
        var now=VenueRules.now();
        for(int day=0;day<body.days;day++)for(int hour=body.fromHour;hour<body.toHour;hour++){
            var start=body.day.plusDays(day).atTime(hour,0).atZone(VenueRules.CITY).toInstant();
            if(!start.isAfter(now))continue;
            count+=db.exec("""
                INSERT INTO jc_slot(court_id,starts_at,ends_at,opens_at,price)
                SELECT ?,?,?,?,? WHERE NOT EXISTS
                (SELECT 1 FROM jc_slot WHERE court_id=? AND starts_at<? AND ends_at>?)
                """,court,VenueRules.utc(start),VenueRules.utc(start.plusSeconds(3600)),VenueRules.utc(now),body.price,
                    court,VenueRules.utc(start.plusSeconds(3600)),VenueRules.utc(start));
        }
        require(count>0,CONFLICT,"这些时段已排期或已过开场时间");
        db.audit(principal.userId(),"SLOT_BATCH",shop,body.court+" 新增 "+count+" 个场次");
        return success(Map.of("count",count));
    }
}
