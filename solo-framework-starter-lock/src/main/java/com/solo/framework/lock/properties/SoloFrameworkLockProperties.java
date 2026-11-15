package com.solo.framework.lock.properties;

import java.util.concurrent.TimeUnit;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 锁事务模块的默认等待参数。
 */
@Data
@ConfigurationProperties(prefix = "solo.framework.lock")
public class SoloFrameworkLockProperties {

    /**
     * 是否装配锁事务模板。
     */
    private boolean enabled = true;
    /**
     * 默认单锁入口的等待时间，零表示立即尝试。
     */
    private long waitTime = 1;
    /**
     * 默认等待时间单位。
     */
    private TimeUnit timeUnit = TimeUnit.SECONDS;

}
