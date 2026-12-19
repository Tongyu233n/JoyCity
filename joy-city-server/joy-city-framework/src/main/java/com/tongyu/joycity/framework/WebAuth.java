package com.tongyu.joycity.framework;

import jakarta.servlet.http.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;

@Configuration(proxyBeanMethods = false)
class WebAuth implements WebMvcConfigurer {
    private final Sessions sessions;

    WebAuth(Sessions sessions) {
        this.sessions = sessions;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                request.setAttribute("principal", sessions.verify(request.getHeader("Authorization")));
                return true;
            }
        }).excludePathPatterns("/health", "/error", "/auth/codes", "/auth/register",
                "/auth/login", "/auth/sms-login", "/venue/catalog", "/venue/schedule/*",
                "/venue-demo/relay", "/venue-demo/operator");
    }
}
