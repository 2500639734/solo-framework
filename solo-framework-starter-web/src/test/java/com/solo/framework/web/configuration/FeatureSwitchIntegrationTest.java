package com.solo.framework.web.configuration;

import static org.junit.Assert.*;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.github.xiaoymin.knife4j.spring.configuration.Knife4jAutoConfiguration;
import com.solo.framework.core.context.SoloFrameworkContextHolder;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.SoloFrameworkProperties;
import com.solo.framework.mts.configuration.SoloFrameworkMybatisPlusAutoConfiguration;
import com.solo.framework.web.configuration.web.internation.SoloFrameworkWebInternationAutoConfiguration;
import com.solo.framework.web.configuration.web.swagger.SoloFrameworkWebSwaggerAutoConfiguration;
import com.solo.framework.web.controller.SoloFrameworkDefaultController;
import com.solo.framework.web.filter.HttpRequestLoggingFilter;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.i18n.SessionLocaleResolver;
import springfox.documentation.spring.web.plugins.Docket;

/**
 * 通过实际 Spring Boot 启动、YAML 配置和 HTTP 请求验证功能开关。
 */
public class FeatureSwitchIntegrationTest {

    private ApplicationContext previousContext;
    private SoloFrameworkProperties previousProperties;
    private Level previousLogLevel;
    private Field contextField;

    /**
     * 保存框架共享上下文和日志配置，隔离每次应用启动。
     *
     * @throws Exception 访问上下文字段失败时抛出
     */
    @Before
    public void saveRuntime() throws Exception {
        previousContext = SoloFrameworkContextHolder.getApplicationContext();
        previousProperties = SoloFrameworkRuntimeInfo.INSTANCE.getSoloFrameworkProperties();
        previousLogLevel = ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).getLevel();
        contextField = SoloFrameworkContextHolder.class.getDeclaredField("applicationContext");
        contextField.setAccessible(true);
    }

    /**
     * 恢复框架共享状态，避免影响其他测试。
     *
     * @throws Exception 恢复上下文字段失败时抛出
     */
    @After
    public void restoreRuntime() throws Exception {
        contextField.set(null, previousContext);
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(previousProperties);
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).setLevel(previousLogLevel);
    }

    /**
     * 国际化未配置时，框架消息源、区域解析配置和语言切换接口均保持关闭。
     *
     * @throws Exception 应用启动或请求失败时抛出
     */
    @Test
    public void keepsInternationalizationDisabledByDefault() throws Exception {
        try (ServletWebServerApplicationContext context = start("")) {
            // 检查默认属性和实际注册的框架组件。
            assertFalse(context.getBean(SoloFrameworkProperties.class)
                    .getWeb().getInternation().isEnabled());
            assertTrue(context.getBeansOfType(SoloFrameworkWebInternationAutoConfiguration.class)
                    .isEmpty());
            assertTrue(context.getBeansOfType(ResourceBundleMessageSource.class).isEmpty());
            assertTrue(context.getBeansOfType(SoloFrameworkDefaultController.class).isEmpty());
            assertEquals(404, status(context, "/solo-framework/set-locale?lang=en-US"));
        }
    }

    /**
     * YAML 显式关闭国际化及文档时，组件和文档入口都关闭，普通接口正常返回。
     *
     * @throws Exception 应用启动或请求失败时抛出
     */
    @Test
    public void disablesComponentsAndDocumentationFromYaml() throws Exception {
        String yaml = "solo:\n  framework:\n    web:\n"
                + "      internation:\n        enabled: false\n"
                + "      swagger:\n        enabled: false\n";
        try (ServletWebServerApplicationContext context = start(yaml)) {
            // 确认开关同时影响框架和第三方文档组件。
            assertTrue(context.getBeansOfType(SoloFrameworkWebInternationAutoConfiguration.class)
                    .isEmpty());
            assertTrue(context.getBeansOfType(SoloFrameworkDefaultController.class).isEmpty());
            assertTrue(context.getBeansOfType(SoloFrameworkWebSwaggerAutoConfiguration.class)
                    .isEmpty());
            assertTrue(context.getBeansOfType(Docket.class).isEmpty());
            assertTrue(context.getBeansOfType(Knife4jAutoConfiguration.class).isEmpty());
            assertEquals("false", context.getEnvironment()
                    .getProperty("springfox.documentation.enabled"));
            assertEquals("false", context.getEnvironment().getProperty("knife4j.enable"));

            // 静态页面和文档数据入口均返回 404。
            for (String path : new String[] {
                    "/doc.html", "/doc.html/", "/swagger-ui.html", "/swagger-ui/index.html",
                    "/swagger-resources", "/swagger-resources/configuration/ui",
                    "/v2/api-docs", "/v3/api-docs", "/v3/api-docs/default",
                    "/solo-framework/set-locale?lang=en-US"
            }) {
                assertEquals(path, 404, status(context, path));
            }

            // 普通业务接口继续执行，并保留统一响应。
            HttpURLConnection connection = connection(context, "/probe");
            try {
                assertEquals(200, connection.getResponseCode());
                try (InputStream body = connection.getInputStream()) {
                    String text = StreamUtils.copyToString(body, StandardCharsets.UTF_8);
                    assertTrue(JSON.parseObject(text).getJSONObject("data").getBooleanValue("ok"));
                }
            } finally {
                connection.disconnect();
            }
        }
    }

    /**
     * 默认配置下，实际 HTTP 请求输出开始和结束日志，空正文显示为空对象。
     *
     * @throws Exception 应用启动或请求失败时抛出
     */
    @Test
    public void recordsRequestStartAndEndByDefault() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(HttpRequestLoggingFilter.class);
        Level previousLevel = logger.getLevel();
        CountDownLatch recorded = new CountDownLatch(2);
        AppenderBase<ILoggingEvent> appender = new AppenderBase<ILoggingEvent>() {

            /**
             * 等待目标请求的开始和结束日志。
             *
             * @param event 日志事件
             */
            @Override
            protected void append(ILoggingEvent event) {
                String message = event.getFormattedMessage();
                if (message.startsWith("Http请求开始, uri=/probe")
                        || (message.startsWith("Http请求结束, uri=/probe")
                                && message.endsWith("body = {}"))) {
                    recorded.countDown();
                }
            }

        };

        try (ServletWebServerApplicationContext context = start("")) {
            // 捕获真实服务器处理业务请求时的两条日志。
            logger.setLevel(Level.INFO);
            appender.start();
            logger.addAppender(appender);
            assertEquals(200, status(context, "/probe"));
            assertTrue(recorded.await(5, TimeUnit.SECONDS));
        } finally {
            // 恢复日志配置并关闭收集器。
            logger.detachAppender(appender);
            logger.setLevel(previousLevel);
            appender.stop();
        }
    }

    /**
     * 404 结束日志覆盖 JSON、查询串和表单，并按字段排除规则过滤内容。
     *
     * @throws Exception 应用启动或请求失败时抛出
     */
    @Test
    public void logsParametersAndBodyWhenRouteIsMissing() throws Exception {
        String path = "/missing-log-route";
        String yaml = "solo:\n  framework:\n    web:\n"
                + "      request-logging:\n        exclude-params: [customPrivate]\n";
        Logger logger = (Logger) LoggerFactory.getLogger(HttpRequestLoggingFilter.class);
        Level previousLevel = logger.getLevel();
        LinkedBlockingQueue<String> records = new LinkedBlockingQueue<>();
        AppenderBase<ILoggingEvent> appender = new AppenderBase<ILoggingEvent>() {

            /**
             * 收集未匹配路由的结束日志。
             *
             * @param event 日志事件
             */
            @Override
            protected void append(ILoggingEvent event) {
                String message = event.getFormattedMessage();
                if (message.startsWith("Http请求结束, uri=" + path + ",")) {
                    records.add(message);
                }
            }

        };

        try (ServletWebServerApplicationContext context = start(yaml)) {
            logger.setLevel(Level.INFO);
            appender.start();
            logger.addAppender(appender);

            // JSON 请求同时携带查询参数，嵌套凭证及配置排除字段不进入日志。
            assertEquals(404, postStatus(context, path + "?page=2", "application/json",
                    "{\"filter\":{\"name\":\"visible\",\"password\":\"hidden\"},"
                            + "\"customPrivate\":\"hidden\"}"));
            String json = records.poll(5, TimeUnit.SECONDS);
            assertNotNull(json);
            assertTrue(json.contains("params={\"page\":\"2\"}"));
            assertTrue(json.endsWith("body = {\"filter\":{\"name\":\"visible\"}}"));

            // 查询串和 URL 编码表单的字段同时写入 params。
            assertEquals(404, postStatus(context, path + "?page=3",
                    "application/x-www-form-urlencoded", "name=form+value&token=hidden"));
            String form = records.poll(5, TimeUnit.SECONDS);
            assertNotNull(form);
            assertTrue(form.contains("\"page\":\"3\""));
            assertTrue(form.contains("\"name\":\"form value\""));
            assertTrue(form.endsWith("body = {}"));
            assertFalse(form.contains("hidden"));

            // Multipart 表单仅记录容器解析出的文本字段，文件数据留在请求中。
            String multipart = "--log-test\r\nContent-Disposition: form-data; name=\"name\""
                    + "\r\n\r\npart value\r\n--log-test\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"test.txt\""
                    + "\r\nContent-Type: text/plain\r\n\r\nfile-only\r\n--log-test--\r\n";
            assertEquals(404, postStatus(context, path, "multipart/form-data; boundary=log-test",
                    multipart));
            String multipartLog = records.poll(5, TimeUnit.SECONDS);
            assertNotNull(multipartLog);
            assertTrue(multipartLog.contains("params={\"name\":\"part value\"}"));
            assertFalse(multipartLog.contains("file-only"));

            assertEquals(404, status(context, path + "?page=4"));
            String query = records.poll(5, TimeUnit.SECONDS);
            assertNotNull(query);
            assertTrue(query.endsWith("params={\"page\":\"4\"}, body = {}"));

            // 空 JSON 请求保留空对象，非法 JSON 只记录固定提示。
            assertEquals(404, postStatus(context, path, "application/json", ""));
            String empty = records.poll(5, TimeUnit.SECONDS);
            assertNotNull(empty);
            assertTrue(empty.endsWith("body = {}"));

            assertEquals(404, postStatus(context, path, "application/json", "{\"password\":"));
            String malformed = records.poll(5, TimeUnit.SECONDS);
            assertNotNull(malformed);
            assertTrue(malformed.endsWith("body = [请求体无法记录]"));
            assertFalse(malformed.contains("password"));
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previousLevel);
            appender.stop();
        }
    }

    /**
     * 开启国际化后，消息源、会话语言解析器和切换接口可用。
     *
     * @throws Exception 应用启动或请求失败时抛出
     */
    @Test
    public void enablesInternationalizationWhenRequested() throws Exception {
        String yaml = "solo:\n  framework:\n    web:\n"
                + "      internation:\n        enabled: true\n"
                + "      swagger:\n        enabled: false\n";
        try (ServletWebServerApplicationContext context = start(yaml)) {
            assertEquals(1, context.getBeansOfType(ResourceBundleMessageSource.class).size());
            assertEquals(1, context.getBeansOfType(SessionLocaleResolver.class).size());
            assertEquals(1, context.getBeansOfType(SoloFrameworkDefaultController.class).size());
            assertEquals(200, status(context, "/solo-framework/set-locale?lang=en-US"));
        }
    }

    /**
     * 文档默认开启，YAML 显式开启时也能访问 Swagger 和 Knife4j。
     *
     * @throws Exception 应用启动或请求失败时抛出
     */
    @Test
    public void enablesDocumentationByDefaultAndWhenRequested() throws Exception {
        for (String yaml : new String[] {
                "", "solo:\n  framework:\n    web:\n      swagger:\n        enabled: true\n"
        }) {
            try (ServletWebServerApplicationContext context = start(yaml)) {
                assertEquals(1, context.getBeansOfType(Docket.class).size());
                assertEquals(1, context.getBeansOfType(Knife4jAutoConfiguration.class).size());
                assertFalse(context.containsBean("disabledSwaggerFilterRegistration"));
                assertEquals(200, status(context, "/doc.html"));
                assertEquals(200, status(context, "/swagger-ui/index.html"));
                assertEquals(200, status(context, "/v2/api-docs"));
            }
        }
    }

    /**
     * 使用独立 YAML 启动应用，调用方关闭返回的上下文时释放服务器。
     *
     * @param yaml 功能开关配置
     * @return 使用随机端口的应用上下文
     * @throws Exception 配置写入或应用启动失败时抛出
     */
    private ServletWebServerApplicationContext start(String yaml) throws Exception {
        contextField.set(null, null);
        Path file = Files.createTempFile("solo-feature-switch-", ".yml");
        try {
            Files.write(file, yaml.getBytes(StandardCharsets.UTF_8));
            SpringApplication application = new SpringApplication(TestApplication.class);
            application.setBannerMode(Banner.Mode.OFF);
            application.setLogStartupInfo(false);
            application.setRegisterShutdownHook(false);
            return (ServletWebServerApplicationContext) application.run(
                    "--server.port=0",
                    "--spring.application.name=feature-switch-test",
                    "--spring.config.location=" + file.toUri(),
                    "--logging.level.root=ERROR");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /**
     * 创建具有超时限制的测试 HTTP 连接。
     *
     * @param context 当前应用上下文
     * @param path 请求路径
     * @return HTTP 连接，由调用方关闭
     * @throws Exception URL 或连接创建失败时抛出
     */
    private HttpURLConnection connection(ServletWebServerApplicationContext context, String path)
            throws Exception {
        int port = context.getWebServer().getPort();
        HttpURLConnection connection = (HttpURLConnection)
                new URL("http://127.0.0.1:" + port + path).openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }

    /**
     * 读取 HTTP 状态并释放连接。
     *
     * @param context 当前应用上下文
     * @param path 请求路径
     * @return HTTP 状态码
     * @throws Exception 请求失败时抛出
     */
    private int status(ServletWebServerApplicationContext context, String path) throws Exception {
        HttpURLConnection connection = connection(context, path);
        try {
            return connection.getResponseCode();
        } finally {
            connection.disconnect();
        }
    }

    /**
     * 发送指定媒体类型的 POST 请求并返回状态。
     *
     * @param context 当前应用上下文
     * @param path 请求路径
     * @param contentType 正文媒体类型
     * @param body 请求正文
     * @return HTTP 状态码
     * @throws Exception 请求失败时抛出
     */
    private int postStatus(
            ServletWebServerApplicationContext context, String path, String contentType, String body)
            throws Exception {
        HttpURLConnection connection = connection(context, path);
        try {
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", contentType);
            connection.setDoOutput(true);
            byte[] content = body.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(content.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(content);
            }
            return connection.getResponseCode();
        } finally {
            connection.disconnect();
        }
    }

    /**
     * 仅启用 Web 自动配置，数据库模块在对应集成测试中验证。
     */
    @Configuration
    @EnableAutoConfiguration(exclude = {
            DataSourceAutoConfiguration.class,
            MybatisPlusAutoConfiguration.class,
            SoloFrameworkMybatisPlusAutoConfiguration.class
    })
    public static class TestApplication {

        /**
         * 注册用于验证普通业务请求的控制器。
         *
         * @return 测试控制器
         */
        @Bean
        public ProbeController probeController() {
            return new ProbeController();
        }

    }

    /**
     * 普通业务请求的测试入口。
     */
    @RestController
    public static class ProbeController {

        /**
         * 返回成功数据。
         *
         * @return 状态数据
         */
        @GetMapping("/probe")
        public Map<String, Boolean> probe() {
            return Collections.singletonMap("ok", true);
        }

    }

}
