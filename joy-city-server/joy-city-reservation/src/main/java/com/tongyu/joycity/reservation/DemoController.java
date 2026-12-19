package com.tongyu.joycity.reservation;

import com.tongyu.joycity.common.ApiResult;
import com.tongyu.joycity.framework.Sessions;
import jakarta.servlet.http.*;
import java.net.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;
import static com.tongyu.joycity.common.ErrorCode.*;
import static com.tongyu.joycity.reservation.VenueRules.require;

/** Only explicitly enabled, loopback-only development instances can provision short-lived role sessions. */
@RestController
@RequestMapping("/venue-demo")
@ConditionalOnProperty(name="joycity.venue-demo",havingValue="true")
class DemoController {
    private final VenueFixtures fixtures;
    private final Sessions sessions;
    private final boolean loopback;

    DemoController(VenueFixtures fixtures, Sessions sessions, @Value("${server.address:}") String address) {
        this.fixtures=fixtures;
        this.sessions=sessions;
        this.loopback="127.0.0.1".equals(address) || "::1".equals(address);
    }

    private static boolean local(String host) {
        return "127.0.0.1".equals(host)||"localhost".equals(host)||"[::1]".equals(host)||"::1".equals(host);
    }

    @ModelAttribute
    void restrict(HttpServletRequest request,HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store");
        String origin=request.getHeader("Origin");
        String site=request.getHeader("Sec-Fetch-Site");
        boolean trusted=loopback && local(request.getRemoteAddr()) && local(request.getServerName())
                && "local".equals(request.getHeader("X-JoyCity-Demo"))
                && (site==null || site.equals("same-origin"));
        if (origin!=null) {
            try { trusted &= local(URI.create(origin).getHost()); }
            catch (IllegalArgumentException e) { trusted=false; }
        }
        require(trusted, FORBIDDEN,"体验入口仅在本机开发环境可用");
    }

    record Trial(long shopId, long slotId, LocalDate day, List<Sessions.Session> players, Sessions.Session operator) {}

    @PostMapping("/relay")
    ApiResult<Trial> relay() {
        var round=fixtures.createRound();
        return ApiResult.success(new Trial(round.shopId(),round.slotId(),round.day(),
                round.players().stream().map(sessions::issue).toList(),sessions.issue(round.operator())));
    }

    @PostMapping("/operator")
    ApiResult<Sessions.Session> operator() {
        return ApiResult.success(sessions.issue(fixtures.sampleOperator()));
    }
}
