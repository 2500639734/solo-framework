package com.solo.framework.redis.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Redis 基础适配自动装配配置。
 */
@Data
@ConfigurationProperties(prefix = "solo.framework.redis")
public class SoloFrameworkRedisProperties {

    /**
     * 是否装配 RedisUtils，客户端由应用管理。
     */
    private boolean enabled = true;

}
