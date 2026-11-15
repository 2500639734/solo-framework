package com.solo.framework.redis.configuration;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.redis.util.RedisUtils;
import org.junit.Test;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * 验证Redis模块的前置条件与应用自定义适配器覆盖。
 */
public class RedisAutoConfigurationTest {

    /**
     * 缺少客户端时保持模块静默，有客户端及必需组件时提供适配器。
     */
    @Test
    public void activatesWithRequiredDependencies() {
        // 先验证缺少前置依赖的上下文。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.register(RedisAutoConfiguration.class);
            context.refresh();
            assertTrue(context.getBeansOfType(RedisUtils.class).isEmpty());
        }

        // 再提供应用管理的客户端，并检查模块装配结果。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.registerBean(RedissonClient.class, () -> mock(RedissonClient.class));

            context.register(RedisAutoConfiguration.class);
            context.refresh();
            assertNotNull(context.getBean(RedisUtils.class));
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

            RedisUtils adapter = mock(RedisUtils.class);
            context.registerBean(RedisUtils.class, () -> adapter);
            context.register(RedisAutoConfiguration.class);
            context.refresh();

            // 验证默认装配未替换应用配置。
            assertSame(adapter, context.getBean(RedisUtils.class));
            assertEquals(1, context.getBeansOfType(RedisUtils.class).size());
        }
    }
    /**
     * 关闭框架 Redis 适配时保留应用管理的客户端。
     */
    @Test
    public void respectsModuleSwitch() {
        // 提供客户端并通过环境关闭适配器。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            RedissonClient client = mock(RedissonClient.class);
            context.registerBean(RedissonClient.class, () -> client);
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(
                            new org.springframework.core.env.MapPropertySource(
                                    "test",
                                    java.util.Collections.singletonMap(
                                            "solo.framework.redis.enabled", "false")));
            context.register(RedisAutoConfiguration.class);
            context.refresh();

            // 开关只控制框架适配器装配，客户端生命周期仍由应用管理。
            assertTrue(context.getBeansOfType(RedisUtils.class).isEmpty());
            assertSame(client, context.getBean(RedissonClient.class));
        }
    }

}
