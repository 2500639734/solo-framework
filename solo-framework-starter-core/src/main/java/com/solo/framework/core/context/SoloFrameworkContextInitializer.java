package com.solo.framework.core.context;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.lang.NonNull;

/**
 * 在应用启动阶段保存 Spring 上下文的初始化器。
 */
public class SoloFrameworkContextInitializer
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    /**
     * 在 Spring 容器初始化阶段登记框架上下文。
     *
     * @param applicationContext 当前 Spring 应用上下文
     */
    @Override
    public void initialize(@NonNull ConfigurableApplicationContext applicationContext) {
        SoloFrameworkContextHolder.setApplicationContext(applicationContext);
    }

}
