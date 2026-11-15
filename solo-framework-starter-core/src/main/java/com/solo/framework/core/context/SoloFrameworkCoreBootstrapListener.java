package com.solo.framework.core.context;

import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.SoloFrameworkProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;

/**
 * 在应用就绪后加载框架运行信息的监听器。
 */
@Slf4j
public class SoloFrameworkCoreBootstrapListener
        implements ApplicationListener<ApplicationEvent>, Ordered {

    /**
     * 仅在应用就绪事件中写入应用名称、框架配置及版本。
     *
     * @param event 当前生命周期事件
     */
    @Override
    public void onApplicationEvent(ApplicationEvent event) {
        // 应用就绪后再读取最终环境和配置，避免提前访问尚未初始化的 Bean。
        if (event instanceof ApplicationReadyEvent) {
            ApplicationContext applicationContext =
                    SoloFrameworkContextHolder.getApplicationContext();
            Environment environment = applicationContext.getEnvironment();
            SoloFrameworkRuntimeInfo.INSTANCE
                    .setApplicationName(
                            environment.getProperty(SoloFrameworkRuntimeInfo.APPLICATION_NAME))
                    .setSoloFrameworkProperties(
                            SoloFrameworkContextHolder.getBean(SoloFrameworkProperties.class))
                    .setVersion(environment.getProperty(SoloFrameworkRuntimeInfo.VERSION));
        }
    }

    /**
     * 声明当前组件参与 Spring 排序时的执行优先级。
     *
     * @return Spring 排序使用的优先级数值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

}
