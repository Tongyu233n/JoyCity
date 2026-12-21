package com.tongyu.joycity.user;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.Sessions;
import com.tongyu.joycity.framework.CityDb;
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
    private final SmsGateway sms;
    private final CityDb db;

    AccountService(UserMapper users, Sessions sessions, StringRedisTemplate redis, CityDb db, SmsGateway sms,
                   BCryptPasswordEncoder encoder, @Value("${joycity.mock-sms}") boolean mockSms) {
        this.users = users;
        this.sessions = sessions;
        this.redis = redis;
        this.encoder = encoder;
        this.mockSms = mockSms;
        this.sms = sms;
        this.db = db;
    }

    void limit(String key, int max, int seconds) {
        Long count = redis.execute(LIMIT, List.of("joycity:limit:" + key), String.valueOf(seconds));
        if (count == null || count > max) throw new BusinessException(ErrorCode.LIMITED);
    }

    boolean smsLoginAvailable() { return !mockSms && sms.enabled(); }
    boolean registrationAvailable() { return mockSms || sms.enabled(); }

    private String otpKey(String phone) {
        return "joycity:otp:" + (mockSms ? "register:" : "sms:") + phone;
    }

    String send(String phone, String address) {
        if (!registrationAvailable()) throw new BusinessException(ErrorCode.UNAVAILABLE, "短信服务暂不可用");
        limit("send-ip:" + address, 30, 300);
        limit("send:" + phone, 1, 60);
        if (mockSms && users.findId(phone)!=null)
            throw new BusinessException(ErrorCode.CONFLICT, "该手机号已注册，请使用密码登录");
        String code = Integer.toString(100000 + RANDOM.nextInt(900000));
        if (!mockSms) sms.send(phone,code);
        redis.opsForValue().set(otpKey(phone), code, Duration.ofMinutes(5));
        return mockSms ? code : null;
    }

    private void verify(String phone, String code) {
        limit("otp:" + phone, 5, 300);
        if (!Long.valueOf(1).equals(redis.execute(CONSUME, List.of(otpKey(phone)), code)))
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
        redis.delete("joycity:limit:password:"+phone);
        return id;
    }

    Sessions.Session login(String phone, String password) {
        long uid=passwordUser(phone,password);
        db.checkAccess(uid,Sessions.Scope.USER);
        return sessions.issue(uid);
    }

    Sessions.Session smsLogin(String phone, String code) {
        if (!smsLoginAvailable()) throw new BusinessException(ErrorCode.FORBIDDEN, "请使用密码登录");
        verify(phone, code);
        return issue(phone);
    }

    private Sessions.Session issue(String phone) {
        Long id = users.findId(phone);
        if (id == null) throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先注册");
        db.checkAccess(id,Sessions.Scope.USER);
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