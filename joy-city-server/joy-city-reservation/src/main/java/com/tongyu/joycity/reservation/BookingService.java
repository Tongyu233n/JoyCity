package com.tongyu.joycity.reservation;

import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.tongyu.joycity.common.ErrorCode.*;
import static com.tongyu.joycity.reservation.VenueRules.*;
import static com.tongyu.joycity.reservation.VenueData.instant;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class BookingService {
    private final VenueData data;
    private final SecureRandom random = new SecureRandom();

    private final com.tongyu.joycity.framework.CityDb db;
    BookingService(VenueData data,com.tongyu.joycity.framework.CityDb db) {
        this.db=db;
        this.data = data;
    }

    private record Order(long id, long user, String status, int price, Instant expires) {}
    private record Ticket(long id, long user) {}

    private Order current(long orderId) {
        return data.one("SELECT * FROM jc_orders WHERE id=? AND slot_id IS NOT NULL FOR UPDATE",
                (rs,i)->new Order(orderId,rs.getLong("user_id"),rs.getString("status"),
                    rs.getInt("payable"),instant(rs,"expires_at")),orderId);
    }

    private Slot ownedSlot(long order, long user) {
        return data.lock(data.id("SELECT slot_id FROM jc_orders WHERE id=? AND user_id=? AND slot_id IS NOT NULL",
                order,user));
    }

    private String occupancy(long slot) {
        return data.jdbc().queryForObject(
                "SELECT COALESCE(MAX(status),'FREE') FROM jc_booking WHERE occupied_slot=?",String.class,slot);
    }

    private long hold(Slot slot, long user, Instant at, String orderKey, boolean promoted) {
        long order = data.insert("""
            INSERT INTO jc_orders(user_id,shop_id,slot_id,request_key,original,payable,status,expires_at)
            VALUES(?,?,?,?,?,?,'UNPAID',?)
            """, user,slot.shop(),slot.id(),orderKey,slot.price(),slot.price(),utc(deadline(at,slot.start())));
        data.jdbc().update("INSERT INTO jc_booking(slot_id,user_id,order_id,status) VALUES(?,?,?,'HELD')",
                slot.id(),user,order);
        data.event(slot,user,promoted?"OFFERED":"HELD",order,order,
                promoted?"候补成功，已为你锁场":"场地已锁定","请在 5 分钟内且开场前完成支付，超时自动释放。");
        return order;
    }

    public Receipt book(long user, long slotId, String key, Integer expectedPrice) {
        return data.once(user,key,"BOOK",slotId,()->{
            var slot = data.lock(slotId);
            data.participant(user,slot.shop());
            slot.checkOpen(now());
            require(expectedPrice==null || expectedPrice==slot.price(),CONFLICT,"价格已调整，请重新选场");
            require(occupancy(slotId).equals("FREE"),CONFLICT,"场次已被订走，可以加入候补");
            require(!data.hasConflict(user,slot),CONFLICT,"你已有同时段预约，请先处理已有订单");
            Instant at = now();
            slot.checkOpen(at);
            return hold(slot,user,at,"venue:"+UUID.randomUUID(),false);
        });
    }

    public Receipt join(long user, long slotId, String key) {
        return data.once(user,key,"JOIN",slotId,()->{
            var slot = data.lock(slotId);
            data.participant(user,slot.shop());
            slot.checkOpen(now());
            require(Set.of("HELD","CONFIRMED").contains(occupancy(slotId)),CONFLICT,"场次状态已变，请刷新后选场");
            require(!data.hasConflict(user,slot),CONFLICT,"你已有同时段预约");
            require(data.count("SELECT COUNT(*) FROM jc_waiting WHERE slot_id=? AND active_user=?",slotId,user)==0,
                    CONFLICT,"你已在候补队列中");
            long ticket = data.insert("INSERT INTO jc_waiting(slot_id,user_id,status) VALUES(?,?,'WAITING')",slotId,user);
            data.event(slot,user,"QUEUED",ticket,null,"已加入候补","按加入顺序递补，无需预付。");
            return ticket;
        });
    }

    public Receipt leave(long user, long id, String key) {
        return data.once(user,key,"LEAVE",id,()->{
            var slot = data.lock(data.id("SELECT slot_id FROM jc_waiting WHERE id=? AND user_id=?",id,user));
            int changed = data.jdbc().update("""
                UPDATE jc_waiting SET status='CANCELLED' WHERE id=? AND user_id=? AND status='WAITING'
                """,id,user);
            require(changed==1,CONFLICT,"候补已结束，请查看最新预约");
            data.event(slot,user,"LEFT",id,null,"已退出候补","再次加入将从队尾开始。");
            return id;
        });
    }

    public Receipt pay(long user, long id, String key) {
        return data.once(user,key,"PAY",id,()->{
            var slot = ownedSlot(id,user);
            var order = current(id);
            var time = now();
            require(order.status.equals("UNPAID"),CONFLICT,"仅待支付订单可付款");
            require(order.expires.isAfter(time),CONFLICT,"锁场已过期，请重新选择");
            slot.checkOpen(time);
            byte[] bytes = new byte[6];
            random.nextBytes(bytes);
            String code = HexFormat.of().withUpperCase().formatHex(bytes);
            data.jdbc().update("""
                UPDATE jc_orders SET status='READY',paid_at=?,verify_code=? WHERE id=?
                """,utc(time),code,id);
            data.jdbc().update("UPDATE jc_booking SET status='CONFIRMED' WHERE order_id=?",id);
            data.jdbc().update("INSERT INTO jc_payment(order_id,kind,amount) VALUES(?,'PAY',?)",id,order.price);
            data.event(slot,user,"PAID",id,id,"预约成功","到店请出示核销码，开场前可以申请退款。");
            return id;
        });
    }

    public Receipt release(long user, long id, boolean refund, String key) {
        return data.once(user,key,refund?"REFUND":"CANCEL",id,()->{
            var slot = ownedSlot(id,user);
            var order = current(id);
            require(order.status.equals(refund?"READY":"UNPAID"),CONFLICT,"当前订单状态不能执行该操作");
            require(now().isBefore(slot.start()),CONFLICT,"开场后不可退订");
            releaseLocked(slot,order,refund,false);
            return id;
        });
    }

    private void releaseLocked(Slot slot, Order order, boolean refund, boolean expired) {
        int changed = data.jdbc().update("""
            UPDATE jc_booking SET status='CANCELLED' WHERE order_id=? AND status IN ('HELD','CONFIRMED')
            """,order.id);
        require(changed==1,CONFLICT,"该预约已处理");
        data.jdbc().update("UPDATE jc_orders SET status=?,verify_code=NULL WHERE id=?",
                refund?"REFUNDED":"CANCELLED",order.id);
        if (refund) data.jdbc().update("""
            INSERT INTO jc_payment(order_id,kind,amount,reason) VALUES(?,'REFUND',?,'开场前退订')
            """,order.id,order.price);
        data.event(slot,order.user,refund?"REFUNDED":expired?"EXPIRED":"CANCELLED",order.id,order.id,
                refund?"退订成功，已退款":expired?"支付超时，预约已释放":"预约已取消","场地已释放。");
        promote(slot);
    }

    // The slot stays locked across cancellation, queue selection and the new hold.
    // A direct booking can never observe a free gap between these operations.
    private void promote(Slot slot) {
        while (slot.open() && now().isBefore(slot.start())) {
            var first = data.jdbc().query("""
                SELECT id,user_id FROM jc_waiting WHERE slot_id=? AND status='WAITING'
                ORDER BY id LIMIT 1 FOR UPDATE
                """,(rs,i)->new Ticket(rs.getLong(1),rs.getLong(2)),slot.id());
            if (first.isEmpty()) return;
            var ticket = first.get(0);
            if (data.hasConflict(ticket.user,slot)) {
                endWait(slot,ticket,"已有同时段预约或账号不可用，本次已顺延。");
                continue;
            }
            Instant at = now();
            if (!at.isBefore(slot.start())) break;
            long order = hold(slot,ticket.user,at,"offer:"+ticket.id,true);
            data.jdbc().update("UPDATE jc_waiting SET status='OFFERED',order_id=? WHERE id=?",order,ticket.id);
            return;
        }
        closeQueue(slot);
    }

    private void endWait(Slot slot, Ticket ticket, String reason) {
        data.jdbc().update("UPDATE jc_waiting SET status='CANCELLED' WHERE id=?",ticket.id);
        data.event(slot,ticket.user,"WAIT_ENDED",ticket.id,null,"候补结束",reason);
    }

    private void closeQueue(Slot slot) {
        var remaining = data.jdbc().query("""
            SELECT id,user_id FROM jc_waiting WHERE slot_id=? AND status='WAITING' ORDER BY id
            """,(rs,i)->new Ticket(rs.getLong(1),rs.getLong(2)),slot.id());
        for (var t : remaining) endWait(slot,t,"场次已核销、开场或关闭，未产生费用。");
    }

    public Receipt verify(long actor, long shop, String code, String key) {
        data.merchant(actor,shop);
        long id = data.id("""
            SELECT id FROM jc_orders WHERE shop_id=? AND verify_code=? AND slot_id IS NOT NULL
            """,shop,code);
        return data.once(actor,key,"VERIFY",id,()->{
            var slot = data.lock(data.id("SELECT slot_id FROM jc_orders WHERE id=?",id));
            var order = current(id);
            require(order.status.equals("READY"),CONFLICT,"该凭证已核销或不可用");
            require(canVerify(now(),slot.start(),slot.end()),CONFLICT,"可核销时间为开场前 30 分钟至本场结束");
            int changed = data.jdbc().update("UPDATE jc_booking SET status='USED' WHERE order_id=? AND status='CONFIRMED'",id);
            require(changed==1,CONFLICT,"该预约已处理");
            data.jdbc().update("UPDATE jc_orders SET status='USED' WHERE id=?",id);
            data.jdbc().update("INSERT INTO jc_verification(order_id,operator_id) VALUES(?,?)",id,actor);
            db.credit(order.user,"purchase",order.price/100,"order-"+id,"场馆核销 · "+slot.venue());
            data.audit(actor,"VENUE_VERIFY",slot.id(),"核销订单 "+id);
            data.event(slot,order.user,"VERIFIED",id,id,"入场核销成功","祝你运动愉快！");
            closeQueue(slot);
            return id;
        });
    }

    // Scheduled work rechecks the current holder under the same lock as payment and refund.
    public void reconcile(long slotId) {
        var slot = data.lock(slotId);
        var active = data.jdbc().query("SELECT order_id FROM jc_booking WHERE occupied_slot=?",
                (rs,i)->rs.getLong(1),slotId);
        if (!active.isEmpty()) {
            var order = current(active.get(0));
            if (order.status.equals("UNPAID") && !now().isBefore(order.expires))
                releaseLocked(slot,order,false,true);
            if (order.status.equals("READY") && !now().isBefore(slot.end())) {
                if (data.jdbc().update("UPDATE jc_booking SET status='NO_SHOW' WHERE order_id=? AND status='CONFIRMED'",
                        order.id)==1) {
                    data.event(slot,order.user,"NO_SHOW",order.id,order.id,"场次已结束","未在可用时间内核销。");
                }
            }
        }
        if (!now().isBefore(slot.start())) closeQueue(slot);
    }
}
