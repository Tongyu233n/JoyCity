package com.tongyu.joycity.reservation;

import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.tongyu.joycity.common.ErrorCode.*;
import static com.tongyu.joycity.reservation.VenueRules.*;
import static com.tongyu.joycity.reservation.VenueData.instant;

@Service
@Transactional(readOnly = true)
class VenueQueries {
    record Venue(long id, String name, String city, String address, String hours, boolean sample) {}
    record Catalog(Instant now, boolean playground, List<Venue> venues) {}
    record Cell(long id, long courtId, String court, Instant start, Instant end, Instant opens,
                int price, String state, int waiting) {}
    record Schedule(Instant now, Venue venue, List<Cell> slots) {}
    record Booking(long id, long slotId, String city, String venue, String court, Instant start, Instant end,
                   Instant expires, Instant paidAt, int amount, String status, boolean offered, String code) {}
    record Waiting(long id, long slotId, String venue, String court, Instant start, int rank) {}
    record Notice(long id, String title, String body, Instant created, boolean read, Long orderId) {}
    record Mine(Instant now, List<Booking> orders, List<Waiting> waiting, List<Notice> notices) {}
    record Sale(long id, long slotId, String court, Instant start, int amount, String status,
                boolean offered, Instant paidAt, Instant usedAt) {}
    record Report(Instant now, Venue venue, List<Cell> slots, List<Sale> orders, int cancellations,
                  int recovered, long recoveredCents, long netCents, int used) {}

    private static final String VENUES = """
        SELECT v.id,v.name,r.name AS city,v.address,v.hours,d.audience
        FROM jc_shop v JOIN jc_region r ON r.id=v.region_id
        JOIN jc_merchant m ON m.id=v.merchant_id
        LEFT JOIN jc_venue_demo d ON d.shop_id=v.id
        WHERE m.status='APPROVED' AND EXISTS (SELECT 1 FROM jc_court WHERE shop_id=v.id)
        """;
    private final VenueData data;
    private final boolean demo;

    VenueQueries(VenueData data,@Value("${joycity.venue-demo:false}") boolean demo) {
        this.data = data;
        this.demo = demo;
    }

    private List<Venue> venues(String filter, Object... args) {
        return data.jdbc().query(VENUES + filter + " ORDER BY v.id", (rs,i) ->
            new Venue(rs.getLong("id"),rs.getString("name"),rs.getString("city"),
                    rs.getString("address"),rs.getString("hours"),rs.getString("audience")!=null), args);
    }

    Catalog catalog(String city) {
        return new Catalog(now(),demo,venues("""
            AND v.status='OPEN' AND r.name=? AND (d.audience IS NULL OR d.audience='SAMPLE')
            """,city));
    }

    List<Venue> managed(long actor) {
        data.active(actor);
        return venues(" AND m.owner_id=?",actor);
    }

    Schedule schedule(long shop, LocalDate day) {
        var venue = venues(" AND v.status='OPEN' AND v.id=? AND (d.audience IS NULL OR d.audience='SAMPLE')",shop);
        require(!venue.isEmpty(),NOT_FOUND,"没有找到该场馆");
        return new Schedule(now(),venue.get(0),cells(shop,day));
    }

    private List<Cell> cells(long shop, LocalDate day) {
        Instant at = now();
        return data.jdbc().query("""
            SELECT s.*,c.name AS court,b.status AS occupancy,
            (SELECT COUNT(*) FROM jc_waiting w WHERE w.slot_id=s.id AND w.status='WAITING') AS waiting
            FROM jc_court c JOIN jc_slot s ON s.court_id=c.id
            LEFT JOIN jc_booking b ON b.occupied_slot=s.id
            WHERE c.shop_id=? AND s.starts_at>=? AND s.starts_at<? ORDER BY s.starts_at,c.id
            """, (rs,i) -> {
            Instant start=instant(rs,"starts_at"), opens=instant(rs,"opens_at");
            String holder=rs.getString("occupancy");
            String state = !at.isBefore(start) ? "PAST" : "BLOCKED".equals(rs.getString("state")) ? "BLOCKED"
                : at.isBefore(opens) ? "UPCOMING" : holder==null ? "FREE" : holder;
            return new Cell(rs.getLong("id"),rs.getLong("court_id"),rs.getString("court"),start,
                    instant(rs,"ends_at"),opens,rs.getInt("price"),state,rs.getInt("waiting"));
        },shop,utc(day.atStartOfDay(CITY).toInstant()),utc(day.plusDays(1).atStartOfDay(CITY).toInstant()));
    }

    Mine mine(long user) {
        data.active(user);
        var slots = data.jdbc().query("""
            SELECT o.*,s.starts_at,s.ends_at,c.name AS court,v.name AS venue,r.name AS city,
            b.status AS booking,w.id IS NOT NULL AS offered
            FROM jc_orders o JOIN jc_booking b ON b.order_id=o.id JOIN jc_slot s ON s.id=o.slot_id
            JOIN jc_court c ON c.id=s.court_id JOIN jc_shop v ON v.id=c.shop_id JOIN jc_region r ON r.id=v.region_id
            LEFT JOIN jc_waiting w ON w.order_id=o.id AND w.status='OFFERED'
            WHERE o.user_id=? ORDER BY b.status IN ('HELD','CONFIRMED') DESC,o.id DESC LIMIT 100
            """, (rs,i)->{
            String status = "NO_SHOW".equals(rs.getString("booking"))?"NO_SHOW":rs.getString("status");
            return new Booking(rs.getLong("id"),rs.getLong("slot_id"),rs.getString("city"),
              rs.getString("venue"),rs.getString("court"),instant(rs,"starts_at"),instant(rs,"ends_at"),
              instant(rs,"expires_at"),instant(rs,"paid_at"),rs.getInt("payable"),status,
              rs.getBoolean("offered"),"READY".equals(status)?rs.getString("verify_code"):null);
        },user);
        var waiting = data.jdbc().query("""
            SELECT w.id,w.slot_id,s.starts_at,c.name AS court,v.name AS venue,
             (SELECT COUNT(*) FROM jc_waiting x WHERE x.slot_id=w.slot_id AND x.status='WAITING' AND x.id<=w.id) AS pos
            FROM jc_waiting w JOIN jc_slot s ON s.id=w.slot_id JOIN jc_court c ON c.id=s.court_id
            JOIN jc_shop v ON v.id=c.shop_id WHERE w.user_id=? AND w.status='WAITING' ORDER BY s.starts_at,w.id
            """,(rs,i)->new Waiting(rs.getLong("id"),rs.getLong("slot_id"),rs.getString("venue"),
             rs.getString("court"),instant(rs,"starts_at"),rs.getInt("pos")),user);
        var messages = data.jdbc().query("""
            SELECT m.*,NULLIF(e.payload->>'$.orderId','null') AS order_id
            FROM jc_message m JOIN jc_event e ON m.event_key=e.event_key
            WHERE m.user_id=? AND e.topic='venue' ORDER BY m.id DESC LIMIT 50
            """,(rs,i)->new Notice(rs.getLong("id"),rs.getString("title").replace("已模拟退款","已退款"),
                rs.getString("content").replace("完成模拟支付","完成支付").replace("申请模拟退款","申请退款"),
                instant(rs,"created_at"),rs.getObject("read_at")!=null,
                rs.getString("order_id")==null?null:Long.valueOf(rs.getString("order_id"))),user);
        return new Mine(now(),slots,waiting,messages);
    }

    record Entry(long orderId, String city, String venue, String kind, int amount, Instant created) {}

    // Money is recognized on the payment/refund date, not on the day the court is used.
    List<Entry> ledger(long user, int year) {
        data.active(user);
        require(year>=2000 && year<=2100,INVALID,"账单年份超出范围");
        var start=LocalDate.of(year,1,1).atStartOfDay(CITY);
        var from=utc(start.toInstant());
        var to=utc(start.plusYears(1).toInstant());
        return data.jdbc().query("""
            SELECT o.id,r.name,v.name,p.kind,p.amount,p.created_at
            FROM jc_orders o JOIN jc_payment p ON p.order_id=o.id
            JOIN jc_shop v ON v.id=o.shop_id JOIN jc_region r ON r.id=v.region_id
            WHERE o.user_id=? AND o.slot_id IS NOT NULL AND p.created_at>=? AND p.created_at<?
            UNION ALL
            SELECT o.id,r.name,v.name,'USE',0,f.created_at
            FROM jc_orders o JOIN jc_verification f ON f.order_id=o.id
            JOIN jc_shop v ON v.id=o.shop_id JOIN jc_region r ON r.id=v.region_id
            WHERE o.user_id=? AND o.slot_id IS NOT NULL AND f.created_at>=? AND f.created_at<?
            ORDER BY created_at DESC
            """,(rs,i)->new Entry(rs.getLong(1),rs.getString(2),rs.getString(3),
                rs.getString(4),rs.getInt(5),instant(rs,"created_at")),user,from,to,user,from,to);
    }

    Report report(long actor,long shop, LocalDate day) {
        data.merchant(actor,shop);
        var venue=venues(" AND v.id=?",shop);
        require(!venue.isEmpty(),NOT_FOUND,"找不到场馆");
        var cells=cells(shop,day);
        var rows = data.jdbc().query("""
            SELECT o.id,o.slot_id,c.name AS court,s.starts_at,o.payable,o.status,b.status AS booking,
              w.id IS NOT NULL AS offered,o.paid_at,f.created_at AS used_at
            FROM jc_orders o JOIN jc_booking b ON b.order_id=o.id JOIN jc_slot s ON s.id=o.slot_id
            JOIN jc_court c ON c.id=s.court_id
            LEFT JOIN jc_waiting w ON w.order_id=o.id AND w.status='OFFERED'
            LEFT JOIN jc_verification f ON f.order_id=o.id
            WHERE o.shop_id=? AND s.starts_at>=? AND s.starts_at<? ORDER BY o.id DESC
            """,(rs,i)->new Sale(rs.getLong("id"),rs.getLong("slot_id"),rs.getString("court"),
                instant(rs,"starts_at"),rs.getInt("payable"),
                "NO_SHOW".equals(rs.getString("booking"))?"NO_SHOW":rs.getString("status"),
                rs.getBoolean("offered"),instant(rs,"paid_at"),instant(rs,"used_at")),
                shop,utc(day.atStartOfDay(CITY).toInstant()),utc(day.plusDays(1).atStartOfDay(CITY).toInstant()));
        int cancellations=0, recovered=0, used=0;
        long recoveredCents=0, net=0;
        for (Sale sale:rows) {
            if (sale.status.equals("REFUNDED") || sale.status.equals("CANCELLED")) cancellations++;
            if (sale.usedAt!=null) used++;
            if (sale.paidAt==null || sale.status.equals("REFUNDED")) continue;
            net+=sale.amount;
            if (sale.offered) {
                recovered++;
                recoveredCents+=sale.amount;
            }
        }
        return new Report(now(),venue.get(0),cells,rows,cancellations,recovered,recoveredCents,net,used);
    }
}
