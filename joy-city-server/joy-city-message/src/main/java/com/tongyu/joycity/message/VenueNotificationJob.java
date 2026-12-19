package com.tongyu.joycity.message;

import java.util.*;
import org.slf4j.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * MySQL is the durable outbox. Redis carries only identifiers. A lost XADD, Redis restart
 * or worker crash leaves an unfinished event eligible for redelivery after the lease.
 */
@Component
@ConditionalOnProperty(name="joycity.venue-jobs",havingValue="true",matchIfMissing=true)
class VenueNotificationJob {
    private static final Logger LOG = LoggerFactory.getLogger(VenueNotificationJob.class);
    private static final String GROUP = "inbox";
    private static final Consumer WORKER = Consumer.from(GROUP, "venue-monolith");
    private final JdbcTemplate db;
    private final StreamOperations<String,String,String> streams;
    private final TransactionTemplate tx;
    private String stream;
    private boolean ready;
    private int failures;
    private long retryAfter;

    VenueNotificationJob(JdbcTemplate db, StringRedisTemplate redis, TransactionTemplate tx) {
        this.db=db;
        this.streams=redis.opsForStream();
        this.tx=tx;
    }

    @Scheduled(fixedDelay=750,initialDelay=2000)
    void tick() {
        if (System.currentTimeMillis() < retryAfter) return;
        try {
            if (!ready) prepare();
            publish();
            // A fixed consumer name lets this single-process deployment revisit its own pending list.
            consume(ReadOffset.from("0-0"));
            consume(ReadOffset.lastConsumed());
            failures=0;
        } catch (RuntimeException ex) {
            ready=false;
            long delay = Math.min(30, 1L << Math.min(failures++, 5));
            retryAfter = System.currentTimeMillis() + delay * 1000;
            LOG.warn("订场通知将在 {} 秒后重试 ({})",delay,ex.getClass().getSimpleName());
        }
    }

    private void prepare() {
        stream="joycity:venue:inbox:"+db.queryForObject("SELECT DATABASE()",String.class);
        try {
            streams.createGroup(stream,ReadOffset.from("0-0"),GROUP);
        } catch (RuntimeException e) {
            Throwable root=e;
            while (root.getCause()!=null) root=root.getCause();
            if (!String.valueOf(root.getMessage()).contains("BUSYGROUP")) throw e;
        }
        ready=true;
    }

    private void publish() {
        var ids=db.queryForList("""
            SELECT id FROM jc_event WHERE topic='venue' AND status IN ('NEW','SENT','FAILED')
            AND next_at<=UTC_TIMESTAMP() ORDER BY id LIMIT 64
            """,Long.class);
        for (long id:ids) {
            int leased=db.update("""
                UPDATE jc_event SET status='SENT',next_at=UTC_TIMESTAMP()+INTERVAL 30 SECOND,
                retries=retries+1 WHERE id=? AND status<>'DONE' AND next_at<=UTC_TIMESTAMP()
                """,id);
            if (leased==0) continue;
            try {
                streams.add(stream,Map.of("id",Long.toString(id)));
            } catch (RuntimeException e) {
                db.update("""
                    UPDATE jc_event SET status='FAILED',next_at=UTC_TIMESTAMP()+INTERVAL 3 SECOND
                    WHERE id=? AND status<>'DONE'
                    """,id);
                throw e;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void consume(ReadOffset offset) {
        var rows=streams.read(WORKER,StreamReadOptions.empty().count(64),StreamOffset.create(stream,offset));
        if (rows==null) return;
        for (var row:rows) {
            String value=row.getValue().get("id");
            if (value!=null && value.matches("[0-9]{1,18}")) {
                long id=Long.parseLong(value);
                tx.executeWithoutResult(ignored->deliver(id));
            }
            // ACK after the transaction commits. Replayed messages cannot create a second inbox row.
            streams.acknowledge(stream,GROUP,row.getId());
            streams.delete(stream,row.getId());
        }
    }

    private void deliver(long id) {
        var states=db.queryForList(
                "SELECT status FROM jc_event WHERE id=? AND topic='venue' FOR UPDATE",String.class,id);
        if (states.isEmpty() || states.get(0).equals("DONE")) return;
        db.update("""
            INSERT INTO jc_message(user_id,event_key,title,content)
            SELECT CAST(payload->>'$.user' AS UNSIGNED),event_key,payload->>'$.title',payload->>'$.content'
            FROM jc_event WHERE id=? ON DUPLICATE KEY UPDATE title=jc_message.title
            """,id);
        db.update("UPDATE jc_event SET status='DONE' WHERE id=?",id);
    }
}
