package com.solo.framework.ratelimiter.annotation;

import java.lang.annotation.*;
import org.redisson.api.RateType;

/**
 * 独立限流模块提供的 Redis 限流注解。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RateLimiter {

    /**
     * 限流键，支持基于方法参数的受信 SpEL。
     *
     * @return 限流键或受信键表达式
     */
    String key();
    /**
     * 每个窗口允许的请求数量。
     *
     * @return 当前操作返回的数值结果
     */
    int count() default 100;
    /**
     * 窗口秒数。
     *
     * @return 当前操作返回的数值结果
     */
    int interval() default 60;
    /**
     * 全局或单实例限流。
     *
     * @return Redisson 限流作用范围
     */
    RateType type() default RateType.OVERALL;
    /**
     * 限流触发的错误码。
     *
     * @return 当前操作返回的数值结果
     */
    int code() default -2;
    /**
     * 限流触发的错误信息。
     *
     * @return 限流触发时使用的公开提示
     */
    String message() default "请求过于频繁，请稍后重试";

}
