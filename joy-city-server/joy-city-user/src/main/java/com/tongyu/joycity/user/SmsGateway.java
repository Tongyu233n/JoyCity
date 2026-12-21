package com.tongyu.joycity.user;

import com.tongyu.joycity.common.BusinessException;
import com.tongyu.joycity.common.ErrorCode;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** A delivery adapter for an operator-controlled SMS service. Never echo gateway responses or codes. */
@Component
final class SmsGateway {
    private final URI endpoint;
    private final String token;
    private final HttpClient client;

    SmsGateway(@Value("${joycity.sms-endpoint:}") String url,
               @Value("${joycity.sms-token:}") String token) {
        this.endpoint = url.isBlank() ? null : URI.create(url);
        this.token = token;
        this.client = enabled() ? HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build() : null;
    }

    boolean enabled() {
        return endpoint != null && "https".equalsIgnoreCase(endpoint.getScheme())
                && endpoint.getHost() != null && endpoint.getUserInfo() == null && !token.isBlank();
    }

    void send(String phone, String code) {
        if (!enabled()) throw new BusinessException(ErrorCode.UNAVAILABLE, "短信服务暂不可用");
        // The controller accepts only digits for phone, code is generated locally.
        var body = "{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\",\"ttlSeconds\":300}";
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        try {
            int status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status >= 200 && status < 300) return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException ignored) {
            // Suppress provider-specific details.
        }
        throw new BusinessException(ErrorCode.UNAVAILABLE, "验证码发送失败，请稍后重试");
    }
}
