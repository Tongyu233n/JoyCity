package com.tongyu.joycity.reservation;

import com.tongyu.joycity.common.*;
import java.time.*;
import java.time.temporal.ChronoUnit;

final class VenueRules {
    static final ZoneId CITY = ZoneId.of("Asia/Shanghai");
    static final Duration HOLD = Duration.ofMinutes(5);
    static final Duration CHECK_IN = Duration.ofMinutes(30);

    private VenueRules() {}

    static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    static LocalDateTime utc(Instant time) {
        return LocalDateTime.ofInstant(time, ZoneOffset.UTC);
    }

    static Instant deadline(Instant now, Instant start) {
        var limit = now.plus(HOLD);
        return start.isBefore(limit) ? start : limit;
    }

    static boolean canVerify(Instant now, Instant start, Instant end) {
        return !now.isBefore(start.minus(CHECK_IN)) && now.isBefore(end);
    }

    static void require(boolean ok, ErrorCode code, String message) {
        if (!ok) throw new BusinessException(code, message);
    }

    record Slot(long id, long shop, String venue, String court, Instant start, Instant end,
                Instant opens, int price, boolean open) {
        void checkOpen(Instant at) {
            require(open, ErrorCode.CONFLICT, "该场次暂未开放");
            require(!at.isBefore(opens), ErrorCode.CONFLICT, "还没到放号时间");
            require(at.isBefore(start), ErrorCode.CONFLICT, "该场次已经开始");
        }

        String label() {
            var local = start.atZone(CITY);
            return venue + " · " + court + " · " + local.getMonthValue() + "月"
                    + local.getDayOfMonth() + "日 " + local.toLocalTime();
        }
    }

    record Receipt(long id, boolean replayed) {}

    static String codeFor(String action, long target) {
        return "venue:" + action + ":" + target;
    }
}
