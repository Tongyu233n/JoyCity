package com.tongyu.joycity.framework;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.Sessions.Scope;
import jakarta.servlet.http.*;
import java.util.Arrays;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import static com.tongyu.joycity.framework.Sessions.Scope.*;

@Configuration(proxyBeanMethods = false)
class WebAuth implements WebMvcConfigurer {
    private final Sessions sessions;
    private final CityDb db;

    WebAuth(Sessions sessions, CityDb db) {
        this.sessions = sessions;
        this.db = db;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
                res.setHeader("Cache-Control","no-store");
                if (!(handler instanceof HandlerMethod method)) return true;
                Access access = method.getMethodAnnotation(Access.class);
                if (access == null) access = method.getBeanType().getAnnotation(Access.class);
                Scope[] allowed = access == null ? new Scope[]{USER} : access.value();
                if (Arrays.asList(allowed).contains(PUBLIC)) return true;
                var principal = sessions.verify(req.getHeader("Authorization"));
                if (!Arrays.asList(allowed).contains(principal.scope()))
                    throw new BusinessException(ErrorCode.FORBIDDEN, "当前账号无权访问此功能");
                db.checkAccess(principal.userId(), principal.scope());
                req.setAttribute("principal",principal);
                return true;
            }
        }).excludePathPatterns("/error");
    }
}
