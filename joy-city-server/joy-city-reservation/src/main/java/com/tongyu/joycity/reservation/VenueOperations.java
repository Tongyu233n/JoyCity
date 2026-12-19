package com.tongyu.joycity.reservation;

import java.time.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.tongyu.joycity.common.ErrorCode.*;
import static com.tongyu.joycity.reservation.VenueRules.*;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
class VenueOperations {
    private final VenueData data;
    VenueOperations(VenueData data) {
        this.data=data;
    }

    void read(long user,long id) {
        data.active(user);
        data.id("SELECT id FROM jc_message WHERE id=? AND user_id=? AND event_key LIKE 'venue:%'",id,user);
        data.jdbc().update("UPDATE jc_message SET read_at=COALESCE(read_at,UTC_TIMESTAMP()) WHERE id=? AND user_id=?",id,user);
    }

    void readAll(long user) {
        data.active(user);
        data.jdbc().update("""
            UPDATE jc_message SET read_at=UTC_TIMESTAMP()
            WHERE user_id=? AND event_key LIKE 'venue:%' AND read_at IS NULL
            """,user);
    }

    void change(long user,long id,boolean open,Instant opens,Integer cents) {
        var slot=data.lock(id);
        data.merchant(user,slot.shop());
        require(now().isBefore(slot.start()),CONFLICT,"开场后不能调整排期");
        require(data.count("SELECT COUNT(*) FROM jc_booking WHERE occupied_slot=?",id)==0,
            CONFLICT,"已被占用，不能修改或关闭");
        require(data.count("SELECT COUNT(*) FROM jc_waiting WHERE slot_id=? AND status='WAITING'",id)==0,
            CONFLICT,"有用户正在候补，不能修改");
        Instant release=opens==null?slot.opens():opens.truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        require(release.isBefore(slot.start()),INVALID,"放号时间需要早于开场时间");
        int price=cents==null?slot.price():cents;
        require(price>=1 && price<=1000000,INVALID,"场次价格需在 0.01 到 10000 元之间");
        data.jdbc().update("UPDATE jc_slot SET state=?,opens_at=?,price=? WHERE id=?",
                open?"OPEN":"BLOCKED",utc(release),price,id);
        data.audit(user,open?"VENUE_OPEN":"VENUE_BLOCK",id,"放号 "+release+"，价格（分）"+price);
    }
}
