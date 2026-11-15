package com.solo.framework.ratelimiter.aspect;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.ratelimiter.annotation.RateLimiter;
import com.solo.framework.web.exception.IErrorException;
import org.junit.Test;
import org.redisson.api.*;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

/**
 * 验证真实 Spring 代理中的限流调用与业务错误返回。
 */
public class RateLimiterAspectTest {

    /**
     * 空表达式结果与空白限流键在接触 Redis 前失败。
     */
    @Test
    public void rejectsMissingRateKeys() {
        RedissonClient client = mock(RedissonClient.class);
        AspectJProxyFactory factory = new AspectJProxyFactory(new Service());
        factory.addAspect(new RateLimiterAspect(client));
        Service proxy = factory.getProxy();
        assertThrows(IllegalArgumentException.class, () -> proxy.key(null));
        assertThrows(IllegalArgumentException.class, () -> proxy.key("  "));
        verifyNoInteractions(client);
    }

    /**
     * 显式注册的切面以参数生成限流键，并保留成功和失败结果。
     */
    @Test
    public void rateLimitsThroughRealProxy() {
        // 准备测试数据和依赖。
        RedissonClient client = mock(RedissonClient.class);
        RRateLimiter limiter = mock(RRateLimiter.class);

        // 执行当前场景。
        when(client.getRateLimiter("key:one")).thenReturn(limiter);
        when(limiter.tryAcquire()).thenReturn(true, false);
        when(limiter.availablePermits()).thenReturn(0L);

        // 准备测试数据和依赖。
        AspectJProxyFactory factory = new AspectJProxyFactory(new Service());

        // 执行当前场景。
        factory.addAspect(new RateLimiterAspect(client));

        // 准备测试数据和依赖。
        Service proxy = factory.getProxy();

        // 验证返回值、状态及依赖调用。
        assertEquals("one", proxy.call("one"));
        verify(limiter).trySetRate(RateType.OVERALL, 1, 2, RateIntervalUnit.SECONDS);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            proxy.call("one");
            fail("应触发限流");
        } catch (IErrorException expected) {
            assertEquals(-2, expected.getErrorCode());
        }
    }

    /**
     * 用于真实代理限流验证的服务模型。
     */
    public static class Service {

        /**
         * 使用参数本身作为限流键。
         *
         * @param key 限流键
         * @return 限流键
         */
        @RateLimiter(key = "#p0")
        public String key(String key) {
            return key;
        }

        /**
         * 返回调用参数，供接口代理测试核对结果。
         *
         * @param value 待处理的值
         * @return 传入的调用参数
         */
        @RateLimiter(key = "'key:' + #p0", count = 1, interval = 2)
        public String call(String value) {
            // 执行当前场景。
            return value;
        }

    }

}
