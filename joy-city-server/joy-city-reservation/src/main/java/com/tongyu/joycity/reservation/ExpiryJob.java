package com.tongyu.joycity.reservation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name="joycity.venue-jobs",havingValue="true",matchIfMissing=true)
class ExpiryJob {
    private static final Logger LOG = LoggerFactory.getLogger(ExpiryJob.class);
    private final JdbcTemplate db;
    private final BookingService service;

    ExpiryJob(JdbcTemplate db, BookingService service) {
        this.db = db;
        this.service = service;
    }

    @Scheduled(fixedDelay=2000,initialDelay=1500)
    void sweep() {
        var due = db.queryForList("""
            SELECT slot_id FROM jc_orders WHERE status='UNPAID' AND expires_at<=UTC_TIMESTAMP() AND slot_id IS NOT NULL
            UNION
            SELECT w.slot_id FROM jc_waiting w JOIN jc_slot s ON w.slot_id=s.id
            WHERE w.status='WAITING' AND s.starts_at<=UTC_TIMESTAMP()
            UNION
            SELECT b.slot_id FROM jc_booking b JOIN jc_slot s ON b.slot_id=s.id
            WHERE b.status='CONFIRMED' AND s.ends_at<=UTC_TIMESTAMP()
            LIMIT 100
            """,Long.class);
        for (long id : due) {
            try { service.reconcile(id); }
            catch (RuntimeException ex) {
                LOG.warn("场次 {} 本轮释放失败，稍后重试 ({})", id, ex.getClass().getSimpleName());
            }
        }
    }
}
