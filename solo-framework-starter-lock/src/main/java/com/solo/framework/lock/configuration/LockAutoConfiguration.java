package com.solo.framework.lock.configuration;

import com.solo.framework.lock.LockTransactionTemplate;
import com.solo.framework.lock.properties.SoloFrameworkLockProperties;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 按模块依赖和应用提供的客户端启用Lock基础能力。
 */
@Configuration
@EnableConfigurationProperties(SoloFrameworkLockProperties.class)
@ConditionalOnProperty(
        prefix = "solo.framework.lock",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
@AutoConfigureAfter(
        name = {
            "org.redisson.spring.starter.RedissonAutoConfiguration",
            "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration"
        })
@ConditionalOnBean({RedissonClient.class, PlatformTransactionManager.class})
public class LockAutoConfiguration {

    /**
     * 复用应用提供的基础组件创建适配器。
     *
     * @param client Redis 客户端
     * @param transactionManager 事务管理器
     * @param properties 默认锁等待配置
     * @return Lock基础适配器
     */
    @Bean
    @ConditionalOnMissingBean(LockTransactionTemplate.class)
    public LockTransactionTemplate lockTransactionTemplate(
            RedissonClient client,
            PlatformTransactionManager transactionManager,
            SoloFrameworkLockProperties properties) {
        // 客户端和事务管理器由应用配置，模块仅装配对应适配器。
        return new LockTransactionTemplate(
                client, transactionManager, properties.getWaitTime(), properties.getTimeUnit());
    }

}
