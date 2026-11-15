package com.solo.framework.ratelimiter.configuration;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.ratelimiter.aspect.RateLimiterAspect;
import org.junit.Test;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * 验证RateLimiter模块的前置条件与应用自定义适配器覆盖。
 */
public class RateLimiterAutoConfigurationTest {

    /**
     * 缺少客户端时保持模块静默，有客户端及必需组件时提供适配器。
     */
    @Test
    public void activatesWithRequiredDependencies() {
        // 先验证缺少前置依赖的上下文。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.register(RateLimiterAutoConfiguration.class);
            context.refresh();
            assertTrue(context.getBeansOfType(RateLimiterAspect.class).isEmpty());
        }

        // 再提供应用管理的客户端，并检查模块装配结果。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.registerBean(RedissonClient.class, () -> mock(RedissonClient.class));

            context.register(RateLimiterAutoConfiguration.class);
            context.refresh();
            assertNotNull(context.getBean(RateLimiterAspect.class));
        }
    }

    /**
     * 应用已提供自定义适配器时，模块保持该实例。
     */
    @Test
    public void respectsApplicationAdapter() {
        // 准备应用自定义组件和必需依赖。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.registerBean(RedissonClient.class, () -> mock(RedissonClient.class));

            RateLimiterAspect adapter = mock(RateLimiterAspect.class);
            context.registerBean(RateLimiterAspect.class, () -> adapter);
            context.register(RateLimiterAutoConfiguration.class);
            context.refresh();

            // 验证默认装配未替换应用配置。
            assertSame(adapter, context.getBean(RateLimiterAspect.class));
            assertEquals(1, context.getBeansOfType(RateLimiterAspect.class).size());
        }
    }

    /**
     * 显式关闭限流模块时，即使客户端存在也不注册切面。
     */
    @Test
    public void respectsDisableProperty() {
        // 将开关加入当前上下文环境。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(
                            new org.springframework.core.env.MapPropertySource(
                                    "test",
                                    java.util.Collections.singletonMap(
                                            "solo.framework.rate-limiter.enabled", "false")));
            context.registerBean(RedissonClient.class, () -> mock(RedissonClient.class));
            context.register(RateLimiterAutoConfiguration.class);
            context.refresh();

            // 验证切面保持关闭。
            assertTrue(context.getBeansOfType(RateLimiterAspect.class).isEmpty());
        }
    }

}
