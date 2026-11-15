package com.solo.framework.lock.configuration;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.lock.LockTransactionTemplate;
import org.junit.Test;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 验证Lock模块的前置条件与应用自定义适配器覆盖。
 */
public class LockAutoConfigurationTest {

    /**
     * 缺少客户端时保持模块静默，有客户端及必需组件时提供适配器。
     */
    @Test
    public void activatesWithRequiredDependencies() {
        // 先验证缺少前置依赖的上下文。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.register(LockAutoConfiguration.class);
            context.refresh();
            assertTrue(context.getBeansOfType(LockTransactionTemplate.class).isEmpty());
        }

        // 再提供应用管理的客户端，并检查模块装配结果。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.registerBean(RedissonClient.class, () -> mock(RedissonClient.class));
            context.registerBean(
                    PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class));
            context.register(LockAutoConfiguration.class);
            context.refresh();
            assertNotNull(context.getBean(LockTransactionTemplate.class));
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
            context.registerBean(
                    PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class));
            LockTransactionTemplate adapter = mock(LockTransactionTemplate.class);
            context.registerBean(LockTransactionTemplate.class, () -> adapter);
            context.register(LockAutoConfiguration.class);
            context.refresh();

            // 验证默认装配未替换应用配置。
            assertSame(adapter, context.getBean(LockTransactionTemplate.class));
            assertEquals(1, context.getBeansOfType(LockTransactionTemplate.class).size());
        }
    }

    /**
     * 仅有 Redis 客户端时，锁事务模块等待应用提供事务管理器。
     */
    @Test
    public void requiresTransactionManager() {
        // 仅准备客户端，故意省略事务依赖。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.registerBean(RedissonClient.class, () -> mock(RedissonClient.class));
            context.register(LockAutoConfiguration.class);
            context.refresh();

            // 验证不会创建不完整的事务模板。
            assertTrue(context.getBeansOfType(LockTransactionTemplate.class).isEmpty());
        }
    }
    /**
     * 模块开关及默认等待参数可以绑定配置，显式调用参数优先。
     *
     * @throws Exception 锁调用失败时抛出
     */
    @Test
    public void bindsWaitOptionsAndModuleSwitch() throws Exception {
        // 先验证提供全部依赖时仍可关闭模块。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.registerBean(RedissonClient.class, () -> mock(RedissonClient.class));
            context.registerBean(
                    PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class));
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(
                            new org.springframework.core.env.MapPropertySource(
                                    "test",
                                    java.util.Collections.singletonMap(
                                            "solo.framework.lock.enabled", "false")));
            context.register(LockAutoConfiguration.class);
            context.refresh();
            assertTrue(context.getBeansOfType(LockTransactionTemplate.class).isEmpty());
        }

        // 通过环境绑定毫秒等待参数，使用真实模板核对客户端调用。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            RedissonClient client = mock(RedissonClient.class);
            org.redisson.api.RLock lock = mock(org.redisson.api.RLock.class);
            when(client.getLock("key")).thenReturn(lock);
            when(lock.tryLock(25, -1, java.util.concurrent.TimeUnit.MILLISECONDS)).thenReturn(true);
            when(lock.tryLock(0, -1, java.util.concurrent.TimeUnit.SECONDS)).thenReturn(true);
            PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
            when(manager.getTransaction(any()))
                    .thenReturn(mock(org.springframework.transaction.TransactionStatus.class));
            context.registerBean(RedissonClient.class, () -> client);
            context.registerBean(PlatformTransactionManager.class, () -> manager);
            java.util.Map<String, Object> values = new java.util.HashMap<>();
            values.put("solo.framework.lock.wait-time", "25");
            values.put("solo.framework.lock.time-unit", "MILLISECONDS");
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(new org.springframework.core.env.MapPropertySource("test", values));
            context.register(LockAutoConfiguration.class);
            context.refresh();
            LockTransactionTemplate template = context.getBean(LockTransactionTemplate.class);
            assertEquals("ok", template.execute("key", status -> "ok"));
            verify(lock).tryLock(25, -1, java.util.concurrent.TimeUnit.MILLISECONDS);

            // 单次调用明确指定等待时间时，使用该次参数。
            template.execute(
                    java.util.Collections.singletonList("key"),
                    0,
                    java.util.concurrent.TimeUnit.SECONDS,
                    IllegalStateException::new,
                    status -> null);
            verify(lock).tryLock(0, -1, java.util.concurrent.TimeUnit.SECONDS);
        }

        try {
            new LockTransactionTemplate(
                    mock(RedissonClient.class),
                    mock(PlatformTransactionManager.class),
                    -1,
                    java.util.concurrent.TimeUnit.SECONDS);
            fail("应拒绝负等待时间");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

}
