package com.solo.framework.ratelimiter.configuration;

import com.solo.framework.ratelimiter.aspect.RateLimiterAspect;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

/**
 * 按模块依赖和应用提供的客户端启用RateLimiter基础能力。
 */
@Configuration
@AutoConfigureAfter(
        name = {
            "org.redisson.spring.starter.RedissonAutoConfiguration",
            "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration"
        })
@ConditionalOnBean(RedissonClient.class)
@EnableAspectJAutoProxy
@ConditionalOnProperty(
        prefix = "solo.framework.rate-limiter",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RateLimiterAutoConfiguration {

    /**
     * 复用应用提供的基础组件创建适配器。
     *
     * @param client Redis 客户端
     * @return RateLimiter基础适配器
     */
    @Bean
    @ConditionalOnMissingBean(RateLimiterAspect.class)
    public RateLimiterAspect rateLimiterAspect(RedissonClient client) {
        // 客户端和事务管理器由应用配置，模块仅装配对应适配器。
        return new RateLimiterAspect(client);
    }

}
