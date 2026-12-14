package com.tongyu.joycity.framework;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Configuration(proxyBeanMethods = false)
class Infrastructure {
    @Bean
    BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    MybatisPlusInterceptor pagination() {
        var interceptor = new MybatisPlusInterceptor();
        var page = new PaginationInnerInterceptor(DbType.MYSQL);
        page.setMaxLimit(100L);
        interceptor.addInnerInterceptor(page);
        return interceptor;
    }

    @Bean(destroyMethod = "shutdown")
    @Lazy
    RedissonClient redisson(@Value("${spring.data.redis.host}") String host,
                            @Value("${spring.data.redis.port}") int port,
                            @Value("${spring.data.redis.database}") int database,
                            @Value("${spring.data.redis.password:}") String password) {
        Config config = new Config();
        config.useSingleServer().setAddress("redis://" + host + ":" + port)
                .setDatabase(database).setPassword(password.isBlank() ? null : password)
                .setConnectionMinimumIdleSize(1).setConnectionPoolSize(8);
        return Redisson.create(config);
    }
}