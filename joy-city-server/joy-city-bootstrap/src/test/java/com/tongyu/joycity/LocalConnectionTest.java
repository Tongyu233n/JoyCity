package com.tongyu.joycity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named="JOYCITY_CHECK_LOCAL", matches="true")
@SpringBootTest(properties={"spring.config.import=file:../.env[.properties]", "joycity.venue-jobs=false", "joycity.venue-demo=false"})
class LocalConnectionTest {
    @Test
    void checksRealServices(@Autowired JdbcTemplate jdbc,
                            @Autowired StringRedisTemplate redis,
                            @Autowired RedissonClient redisson) {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM jc_user", Long.class)).isNotNegative();
        String key = "joycity:diagnostic:probe";
        assertThat(redisson.getBucket(key).isExists()).isEqualTo(redis.hasKey(key));
    }
}
