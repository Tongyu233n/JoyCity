package com.tongyu.joycity.framework;

import com.tongyu.joycity.common.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import java.time.Duration;
import java.util.Base64;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SessionTest {
    @Test
    @SuppressWarnings("unchecked")
    void requiresBothSignatureAndRedisSession() {
        var redis = mock(StringRedisTemplate.class);
        ValueOperations<String,String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        var sessions = new Sessions(redis, Base64.getEncoder().encodeToString(new byte[32]), Duration.ofHours(2));
        var token = "Bearer " + sessions.issue(7).token();
        when(values.get(anyString())).thenReturn("7");
        var principal = sessions.verify(token);
        assertThat(principal.userId()).isEqualTo(7);
        assertThatThrownBy(() -> sessions.verify("Bearer malformed")).isInstanceOf(BusinessException.class);
        sessions.logout(principal);
        verify(redis).delete("joycity:session:" + principal.jti());
        when(values.get(anyString())).thenReturn(null);
        assertThatThrownBy(() -> sessions.verify(token)).isInstanceOf(BusinessException.class);
    }
}