package com.tongyu.joycity.reservation;

import com.tongyu.joycity.common.BusinessException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static com.tongyu.joycity.reservation.VenueRules.*;

class VenueRulesTest {
    private final Instant start = Instant.parse("2026-01-01T12:00:00Z");
    private final Instant end = start.plusSeconds(3600);

    @Test
    void holdNeverCrossesTheStart() {
        assertThat(deadline(start.minusSeconds(600), start)).isEqualTo(start.minusSeconds(300));
        assertThat(deadline(start.minusSeconds(10), start)).isEqualTo(start);
    }

    @Test
    void verificationWindowIsHalfOpen() {
        assertThat(canVerify(start.minusSeconds(1801), start, end)).isFalse();
        assertThat(canVerify(start.minusSeconds(1800), start, end)).isTrue();
        assertThat(canVerify(end.minusSeconds(1), start, end)).isTrue();
        assertThat(canVerify(end, start, end)).isFalse();
    }

    @Test
    void releaseIsInclusiveAndStartIsExclusive() {
        Instant release = start.minusSeconds(900);
        var slot = new Slot(1, 1, "球馆", "场地", start, end, release, 6800, true);
        assertThatThrownBy(() -> slot.checkOpen(release.minusSeconds(1))).isInstanceOf(BusinessException.class);
        assertThatCode(() -> slot.checkOpen(release)).doesNotThrowAnyException();
        assertThatThrownBy(() -> slot.checkOpen(start)).isInstanceOf(BusinessException.class);
    }
}
