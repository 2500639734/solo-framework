package com.solo.framework.web.context;

import cn.hutool.core.util.ObjectUtil;
import com.solo.framework.core.context.SoloFrameworkContextHolder;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.SoloFrameworkProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.web.context.WebApplicationContext;

/**
 * 在 Web 应用就绪后输出启动与文档信息的监听器。
 */
@Slf4j
public class SoloFrameworkBootstrapListener implements ApplicationListener<ApplicationEvent> {

    /**
     * 在目标应用事件发生后执行当前监听器的启动处理。
     *
     * @param event 当前生命周期事件
     */
    @Override
    public void onApplicationEvent(ApplicationEvent event) {
        // 只在 Web 应用就绪事件中输出服务信息。
        if (event instanceof ApplicationReadyEvent) {
            ApplicationReadyEvent readyEvent = (ApplicationReadyEvent) event;
            ConfigurableApplicationContext applicationContext = readyEvent.getApplicationContext();
            if (! (applicationContext instanceof WebApplicationContext)) {
                return;
            }

            ConfigurableEnvironment environment =
                    readyEvent.getApplicationContext().getEnvironment();
            SoloFrameworkProperties soloFrameworkProperties =
                    SoloFrameworkContextHolder.getApplicationContext()
                            .getBean(SoloFrameworkProperties.class);
            printStartInfo(environment, soloFrameworkProperties);
        }
    }

    /**
     * 读取服务器配置并输出应用启动信息。
     *
     * @param environment 当前应用环境
     * @param soloFrameworkProperties 框架根配置
     */
    private static void printStartInfo(
            ConfigurableEnvironment environment, SoloFrameworkProperties soloFrameworkProperties) {
        // 从环境绑定服务器配置，缺省项沿用框架展示约定。
        Binder binder = Binder.get(environment);
        ServerProperties serverProperties =
                binder.bind("server", Bindable.of(ServerProperties.class))
                        .orElse(new ServerProperties());

        String applicationName =
                ObjectUtil.defaultIfBlank(
                        SoloFrameworkRuntimeInfo.INSTANCE.getApplicationName(), "null(建议配置)");
        Integer serverPort = ObjectUtil.defaultIfNull(serverProperties.getPort(), 8080);
        String contextPath =
                ObjectUtil.defaultIfBlank(serverProperties.getServlet().getContextPath(), "/");

        // 按日志级别输出启动信息，再处理接口文档地址。
        if (log.isDebugEnabled() || log.isInfoEnabled()) {
            log.info(
                    "Solo Framework Start Success! applicationName: {}, serverPort: {},  contextPath: {}",
                    applicationName,
                    serverPort,
                    contextPath);
        }

        printSwagger(soloFrameworkProperties, serverPort, contextPath);
    }

    /**
     * 根据文档开关输出本地文档访问地址或关闭提示。
     *
     * @param soloFrameworkProperties 框架根配置
     * @param serverPort 服务器端口
     * @param contextPath 应用上下文路径
     */
    private static void printSwagger(
            SoloFrameworkProperties soloFrameworkProperties,
            Integer serverPort,
            String contextPath) {
        if (soloFrameworkProperties.getWeb().getSwagger().isEnabled()) {
            if (log.isDebugEnabled() || log.isInfoEnabled()) {
                log.info(
                        "Swagger UI 接口文档地址: [http://localhost:{}{}swagger-ui/index.html], Knife4j UI 接口文档地址: [http://localhost:{}{}doc.html]",
                        serverPort,
                        contextPath,
                        serverPort,
                        contextPath);
            }
        } else {
            if (log.isDebugEnabled() || log.isInfoEnabled()) {
                log.info("Swagger UI 未开启, 请检查${solo.framework.web.swagger.enabled}配置(生产环境建议关闭)!");
            }
        }
    }

}
