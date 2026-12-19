package com.tongyu.joycity.reservation;

import com.tongyu.joycity.common.*;
import java.sql.*;
import java.time.*;
import java.util.function.LongSupplier;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static com.tongyu.joycity.reservation.VenueRules.*;
import static com.tongyu.joycity.common.ErrorCode.*;

@Repository
class VenueData {
    private final JdbcTemplate db;

    public JdbcTemplate jdbc() {
        return db;
    }

    VenueData(JdbcTemplate db) {
        this.db = db;
    }

    static Instant instant(ResultSet rs, String name) throws SQLException {
        var time = rs.getObject(name, LocalDateTime.class);
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }

    long insert(String sql, Object... args) {
        var holder = new GeneratedKeyHolder();
        db.update(connection -> {
            var stmt = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) stmt.setObject(i + 1, args[i]);
            return stmt;
        }, holder);
        return holder.getKey().longValue();
    }

    long count(String sql, Object... args) {
        return db.queryForObject(sql, Long.class, args);
    }

    <T> T one(String sql, RowMapper<T> mapper, Object... args) {
        return db.query(sql, mapper, args).stream().findFirst()
                .orElseThrow(() -> new BusinessException(NOT_FOUND, "记录不存在或无访问权限"));
    }

    long id(String sql, Object... args) {
        return one(sql, (rs, i) -> rs.getLong(1), args);
    }

    void active(long actor) {
        require(count("SELECT COUNT(*) FROM jc_user WHERE id=? AND status='ACTIVE'",actor) == 1,
                FORBIDDEN, "用户不可用");
    }

    void merchant(long actor, long shop) {
        require(count("""
            SELECT COUNT(*) FROM jc_shop s JOIN jc_merchant m ON s.merchant_id=m.id
            JOIN jc_user u ON m.owner_id=u.id
            WHERE s.id=? AND m.owner_id=? AND m.status='APPROVED' AND u.status='ACTIVE'
            """, shop, actor) == 1, FORBIDDEN, "只有该场馆的经营者可操作");
    }

    // One slot is the serialization boundary. Avoid a locking join that also locks the whole shop.
    Slot lock(long slotId) {
        id("SELECT id FROM jc_slot WHERE id=? FOR UPDATE", slotId);
        return one("""
            SELECT s.*, c.shop_id, c.name AS court, v.name AS venue,
              (s.state='OPEN' AND v.status='OPEN' AND m.status='APPROVED') AS available
            FROM jc_slot s JOIN jc_court c ON s.court_id=c.id
            JOIN jc_shop v ON v.id=c.shop_id JOIN jc_merchant m ON m.id=v.merchant_id WHERE s.id=?
            """, (rs,i) -> new Slot(slotId,rs.getLong("shop_id"),rs.getString("venue"),
                rs.getString("court"),instant(rs,"starts_at"),instant(rs,"ends_at"),
                instant(rs,"opens_at"),rs.getInt("price"),rs.getBoolean("available")),slotId);
    }

    void participant(long actor, long shop) {
        require(count("""
            SELECT COUNT(*) FROM jc_user u LEFT JOIN jc_venue_demo d ON d.shop_id=?
            WHERE u.id=? AND (
              (d.audience='PRIVATE' AND u.id IN (d.player_a,d.player_b,d.player_c))
              OR (COALESCE(d.audience,'PUBLIC')<>'PRIVATE' AND u.phone NOT LIKE 'D-%'))
            """, shop, actor)==1, NOT_FOUND, "体验场次不存在");
    }

    // Serialize only a given user's concurrent holds across courts. READ COMMITTED rechecks after waiting.
    boolean hasConflict(long actor, Slot slot) {
        String state = one("SELECT status FROM jc_user WHERE id=? FOR UPDATE", (rs,i)->rs.getString(1), actor);
        return !"ACTIVE".equals(state) || count("""
            SELECT COUNT(*) FROM jc_booking b JOIN jc_slot s ON b.slot_id=s.id
            WHERE b.user_id=? AND b.status IN ('HELD','CONFIRMED','USED')
            AND s.starts_at < ? AND s.ends_at > ?
            """, actor, utc(slot.end()), utc(slot.start())) > 0;
    }

    Receipt once(long actor, String key, String op, long target, LongSupplier work) {
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("场馆命令需要事务");
        require(key != null && key.matches("[A-Za-z0-9_-]{8,64}"),INVALID,"请求号需为 8 至 64 位字母、数字、横线或下划线");
        active(actor);
        db.update("""
            INSERT INTO jc_venue_command(user_id,request_key,operation,target_id) VALUES(?,?,?,?)
            ON DUPLICATE KEY UPDATE user_id=user_id
            """, actor,key,op,target);
        long completed = one("""
            SELECT operation,target_id,result_id FROM jc_venue_command
            WHERE user_id=? AND request_key=? FOR UPDATE
            """, (rs,i) -> {
            require(op.equals(rs.getString(1)) && target==rs.getLong(2),CONFLICT,"此请求号已用于其他操作");
            return rs.getLong(3);
        },actor,key);
        if (completed != 0) return new Receipt(completed,true);
        long result = work.getAsLong();
        db.update("UPDATE jc_venue_command SET result_id=? WHERE user_id=? AND request_key=?",
                result,actor,key);
        return new Receipt(result,false);
    }

    // Same transaction as the business change. Redis delivery happens only after commit.
    void event(Slot slot, long user, String kind, long resource, Long order,
               String title, String detail) {
        db.update("""
            INSERT INTO jc_event(event_key,topic,payload,status,retries,next_at)
            VALUES(?,'venue',JSON_OBJECT('user',?,'shop',?,'slot',?,'kind',?,'orderId',?,
            'title',?,'content',?), 'NEW',0,UTC_TIMESTAMP())
            """,codeFor(kind,resource),user,slot.shop(),slot.id(),kind,order,title,slot.label()+"。"+detail);
    }

    void audit(long actor, String action, long id, String detail) {
        db.update("INSERT INTO jc_audit(user_id,action,target,detail) VALUES(?,?,?,?)",
                actor,action,"slot:"+id,detail);
    }
}
