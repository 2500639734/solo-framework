package com.solo.framework.core.util;

import static org.junit.Assert.*;

import com.solo.framework.core.context.SoloFrameworkContextHolder;
import com.solo.framework.core.thread.ManagedAsyncTaskExecutor;
import java.lang.annotation.*;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.*;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

/**
 * 验证环境查询、实现方法注解、受信表达式和异步适配生命周期。
 */
public class CoreUtilitiesTest {

    /**
     * 多环境查询与默认环境回退使用同一个框架上下文。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void readsProfilesFromExistingHolder() throws Exception {
        // 准备测试数据和依赖。
        ApplicationContext previous = SoloFrameworkContextHolder.getApplicationContext();
        GenericApplicationContext context = new GenericApplicationContext();
        Field field = SoloFrameworkContextHolder.class.getDeclaredField("applicationContext");

        // 执行当前场景。
        field.setAccessible(true);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            context.refresh();
            field.set(null, context);
            assertEquals("default", EnvironmentUtils.getActiveProfile());
            context.getEnvironment().setActiveProfiles("dev", "test");
            assertEquals("dev", EnvironmentUtils.getActiveProfile());
            assertTrue(EnvironmentUtils.isProfile("TEST"));
            assertEquals(
                    Arrays.asList("dev", "test"),
                    Arrays.asList(EnvironmentUtils.getActiveProfilesSet().toArray()));
        } finally {
            field.set(null, previous);
            context.close();
        }
    }

    /**
     * 通过接口入口找到实现方法的组合注解，表达式保留普通字符串和参数。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void resolvesImplementationAnnotationsAndExpressions() throws Exception {
        // 验证返回值、状态及依赖调用。
        assertNotNull(
                MethodAnnotationUtils.getAnnotation(
                        Api.class.getMethod("call", String.class), Target.class, Marker.class));
        assertEquals(
                "it's",
                SpringExpressionUtils.parse(
                        Api.class.getMethod("call", String.class),
                        new Object[] {"value"},
                        "it's",
                        String.class));
        assertEquals(
                "value",
                SpringExpressionUtils.parse(
                        Api.class.getMethod("call", String.class),
                        new Object[] {"value"},
                        "#p0",
                        String.class));
        assertEquals(
                "value",
                SpringExpressionUtils.parse(
                        Api.class.getMethod("call", String.class),
                        new Object[] {"value"},
                        "#{#p0}",
                        String.class));
        assertEquals(
                "prefix-value",
                SpringExpressionUtils.parse(
                        Api.class.getMethod("call", String.class),
                        new Object[] {"value"},
                        "prefix-#{#p0}",
                        String.class));
        assertEquals(
                "literal#suffix",
                SpringExpressionUtils.parse(
                        Api.class.getMethod("call", String.class),
                        new Object[] {"value"},
                        "literal#suffix",
                        String.class));
    }

    /**
     * Spring 异步适配器销毁时关闭底层线程池。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void closesManagedExecutor() throws Exception {
        // 准备测试数据和依赖。
        ExecutorService raw = Executors.newSingleThreadExecutor();
        ManagedAsyncTaskExecutor executor = new ManagedAsyncTaskExecutor(raw);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            assertEquals("ok", executor.submit(() -> "ok").get(2, TimeUnit.SECONDS));
        } finally {
            executor.destroy();
            assertTrue(raw.isShutdown());
        }
    }

    /**
     * 用于方法注解解析的基础标记。
     */
    @Retention(RetentionPolicy.RUNTIME)
    @java.lang.annotation.Target({ElementType.METHOD, ElementType.ANNOTATION_TYPE})
    public @interface Marker {

    }

    /**
     * 用于验证合并注解解析的组合注解。
     */
    @Marker
    @Retention(RetentionPolicy.RUNTIME)
    @java.lang.annotation.Target(ElementType.METHOD)
    public @interface Composed {

    }

    /**
     * 接口代理注解解析的调用入口。
     */
    public interface Api {

        /**
         * 返回调用参数，供接口代理测试核对结果。
         *
         * @param value 待处理的值
         */
        void call(String value);

    }

    /**
     * 在实现方法上声明注解的代理目标。
     */
    public static class Target implements Api {

        /**
         * 返回调用参数，供接口代理测试核对结果。
         *
         * @param value 待处理的值
         */
        @Composed
        public void call(String value) {}

    }

}
