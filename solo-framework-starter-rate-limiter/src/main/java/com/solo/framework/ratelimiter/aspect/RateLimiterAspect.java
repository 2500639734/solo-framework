package com.solo.framework.ratelimiter.aspect;

import com.solo.framework.core.util.MethodAnnotationUtils;
import com.solo.framework.core.util.SpringExpressionUtils;
import com.solo.framework.ratelimiter.annotation.RateLimiter;
import com.solo.framework.redis.util.RedisUtils;
import com.solo.framework.web.exception.IErrorException;
import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RedissonClient;
import org.springframework.aop.support.AopUtils;

/**
 * 复用应用客户端的基础限流切面，由独立模块按条件装配。
 */
@Aspect
public class RateLimiterAspect {

    private final RedisUtils redis;

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param client 应用管理的 Redis 客户端
     */
    public RateLimiterAspect(RedissonClient client) {
        this.redis = new RedisUtils(client);
    }

    /**
     * 以调用参数生成限流键并申请令牌，获取后执行原方法。
     *
     * @param point 调用连接点
     * @return 原方法返回值
     * @throws Throwable 限流异常或原方法异常
     */
    @Around("@annotation(com.solo.framework.ratelimiter.annotation.RateLimiter)")
    public Object around(ProceedingJoinPoint point) throws Throwable {
        // 从实际目标方法解析限流注解和受信参数表达式。
        Method method = ((MethodSignature) point.getSignature()).getMethod();
        Class<?> target = point.getTarget().getClass();
        RateLimiter limiter =
                MethodAnnotationUtils.getAnnotation(method, target, RateLimiter.class);
        Method specific = AopUtils.getMostSpecificMethod(method, target);

        // 限流键必须明确，避免不同业务意外共用空键。
        String key =
                SpringExpressionUtils.parse(specific, point.getArgs(), limiter.key(), String.class);

        if (key == null || key.trim().isEmpty()) {
            throw new IllegalArgumentException("限流键不能为空");
        }

        // 申请令牌成功后才执行原方法。
        if (redis.rateLimiter(key, limiter.type(), limiter.count(), limiter.interval()) < 0) {
            throw new IErrorException(limiter.code(), limiter.message());
        }

        return point.proceed();
    }

}
