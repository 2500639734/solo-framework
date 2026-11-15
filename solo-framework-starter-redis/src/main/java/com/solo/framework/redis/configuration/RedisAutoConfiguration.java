package com.solo.framework.redis.configuration;

import com.solo.framework.redis.properties.SoloFrameworkRedisProperties;
import com.solo.framework.redis.util.RedisUtils;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 按模块依赖和应用提供的客户端启用Redis基础能力。
 */
@Configuration
@EnableConfigurationProperties(SoloFrameworkRedisProperties.class)
@ConditionalOnProperty(
        prefix = "solo.framework.redis",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
@AutoConfigureAfter(
        name = {
            "org.redisson.spring.starter.RedissonAutoConfiguration",
            "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration"
        })
@ConditionalOnBean(RedissonClient.class)
public class RedisAutoConfiguration {

    /**
     * 复用应用提供的基础组件创建适配器。
     *
     * @param client Redis 客户端
     * @return Redis基础适配器
     */
    @Bean
    @ConditionalOnMissingBean(RedisUtils.class)
    public RedisUtils redisUtils(RedissonClient client) {
        // 客户端和事务管理器由应用配置，模块仅装配对应适配器。
        return new RedisUtils(client);
    }

}
