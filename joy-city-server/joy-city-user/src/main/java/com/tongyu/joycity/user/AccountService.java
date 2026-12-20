package com.tongyu.joycity.user;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.Sessions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;

@Service
class AccountService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DefaultRedisScript<Long> CONSUME = new DefaultRedisScript<>("""
        if redis.call('get',KEYS[1]) == ARGV[1] then
            return redis.call('del',KEYS[1])
        end
        return 0
        """, Long.class);
    private static final DefaultRedisScript<Long> LIMIT = new DefaultRedisScript<>("""
        local n = redis.call('incr',KEYS[1])
        if n == 1 then redis.call('expire',KEYS[1],ARGV[1]) end
        return n
        """, Long.class);
    private final UserMapper users;
    private final Sessions sessions;
    private final StringRedisTemplate redis;
    private final BCryptPasswordEncoder encoder;
    private final boolean mockSms;

    AccountService(UserMapper users, Sessions sessions, StringRedisTemplate redis,
                   BCryptPasswordEncoder encoder, @Value("${joycity.mock-sms}") boolean mockSms) {
        this.users = users;
        this.sessions = sessions;
        this.redis = redis;
        this.encoder = encoder;
        this.mockSms = mockSms;
    }

    void limit(String key, int max, int seconds) {
        Long count = redis.execute(LIMIT, List.of("joycity:limit:" + key), String.valueOf(seconds));
        if (count == null || count > max) throw new BusinessException(ErrorCode.LIMITED);
    }

    String send(String phone) {
        if (!mockSms) throw new BusinessException(ErrorCode.UNAVAILABLE, "短信通道未配置");
        limit("send:" + phone, 1, 60);
        String code = Integer.toString(100000 + RANDOM.nextInt(900000));
        redis.opsForValue().set("joycity:otp:" + phone, code, Duration.ofMinutes(5));
        return code;
    }

    private void verify(String phone, String code) {
        limit("otp:" + phone, 5, 300);
        if (!Long.valueOf(1).equals(redis.execute(CONSUME, List.of("joycity:otp:" + phone), code)))
            throw new BusinessException(ErrorCode.INVALID, "验证码错误或已过期");
    }

    void checkLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new BusinessException(ErrorCode.INVALID, "密码最多 72 个 UTF-8 字节");
    }

    Sessions.Session register(String phone, String code, String password, String nickname) {
        checkLength(password);
        verify(phone, code);
        users.register(phone, nickname.strip(), encoder.encode(password));
        return issue(phone);
    }

    long passwordUser(String phone, String password) {
        checkLength(password);
        limit("password:" + phone, 10, 300);
        String hash = users.passwordHash(phone);
        if (hash == null || !encoder.matches(password, hash))
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "手机号或密码错误");
        long id = users.findId(phone);
        active(id);
        return id;
    }

    Sessions.Session login(String phone, String password) {
        return sessions.issue(passwordUser(phone,password));
    }

    Sessions.Session smsLogin(String phone, String code) {
        verify(phone, code);
        return issue(phone);
    }

    private Sessions.Session issue(String phone) {
        Long id = users.findId(phone);
        if (id == null) throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先注册");
        active(id);
        return sessions.issue(id);
    }

    UserMapper.Profile active(long id) {
        var profile = users.profile(id);
        if (profile == null) throw new BusinessException(ErrorCode.UNAUTHORIZED);
        if (!"ACTIVE".equals(profile.status())) throw new BusinessException(ErrorCode.FORBIDDEN);
        return profile;
    }

    @Transactional
    public UserMapper.Visit visit(long id, String kind, long targetId) {
        active(id);
        if (users.visit(id, kind, targetId) != 1) throw new BusinessException(ErrorCode.NOT_FOUND);
        return users.lastVisit(id);
    }
}