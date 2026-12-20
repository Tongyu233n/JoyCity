package com.tongyu.joycity.framework;

import com.tongyu.joycity.common.*;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import javax.crypto.SecretKey;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class Sessions {
    public record Session(String token, long expiresIn, long userId) {}
    public enum Scope { USER, PLATFORM, MERCHANT, APPLICANT, PUBLIC }
    public record Principal(long userId, String jti, Scope scope) {}

    private final SecretKey key;
    private final StringRedisTemplate redis;
    private final Duration ttl;
    private static final String PREFIX = "joycity:session:";

    public Sessions(StringRedisTemplate redis, @Value("${joycity.jwt-key}") String secret,
                    @Value("${joycity.session-ttl}") Duration ttl) {
        this.redis = redis;
        this.ttl = ttl;
        key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret));
    }

    public Session issue(long id) {return issue(id,Scope.USER);}

    public Session issue(long id,Scope scope) {
        var now = Instant.now();
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder().issuer("joy-city").subject(Long.toString(id)).id(jti).claim("scope",scope.name())
                .issuedAt(Date.from(now)).expiration(Date.from(now.plus(ttl))).signWith(key).compact();
        redis.opsForValue().set(PREFIX + jti, Long.toString(id), ttl);
        return new Session(token, ttl.toSeconds(), id);
    }

    Principal verify(String header) {
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = Jwts.parser().verifyWith(key).requireIssuer("joy-city").build()
                        .parseSignedClaims(header.substring(7)).getPayload();
                if (claims.getExpiration() != null && claims.getId() != null && claims.getSubject() != null
                        && claims.getSubject().equals(redis.opsForValue().get(PREFIX + claims.getId())))
                    return new Principal(Long.parseLong(claims.getSubject()), claims.getId(),
                            Scope.valueOf(claims.getOrDefault("scope","USER").toString()));
            } catch (JwtException | IllegalArgumentException ignored) {
                // 统一返回 401。
            }
        }
        throw new BusinessException(ErrorCode.UNAUTHORIZED);
    }

    public void logout(Principal principal) {
        redis.delete(PREFIX + principal.jti());
    }
}