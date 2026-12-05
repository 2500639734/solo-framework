package com.solo.framework.web.handle;

import static org.junit.Assert.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.annotation.JSONField;
import com.alibaba.fastjson2.support.config.FastJsonConfig;
import com.alibaba.fastjson2.support.spring.http.converter.FastJsonHttpMessageConverter;
import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.solo.framework.core.properties.web.SoloFrameworkWebProperties;
import com.solo.framework.core.properties.web.fastjson.SoloFrameworkWebFastJsonProperties;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.web.annotation.*;
import com.solo.framework.web.configuration.web.json.SoloFrameworkWebFastJsonAutoConfiguration;
import com.solo.framework.web.configuration.web.request.SoloFrameworkWebRequestLoggingAutoConfiguration;
import com.solo.framework.web.filter.HttpRequestLoggingFilter;
import com.solo.framework.web.serializer.*;
import com.solo.framework.web.util.RequestLogFormatter;
import java.io.ByteArrayInputStream;
import java.util.*;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.*;

/**
 * 从实际 MVC 转换器及自动配置验证字段脱敏和日志副本。
 */
public class HttpLoggingAndMaskTest {

    /**
     * Jackson 与 FastJSON 对嵌套字符串字段应用同一规则。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void masksBothSerializersAndShortValues() throws Exception {
        // 准备测试数据和依赖。
        Body body = new Body();
        String jackson = new ObjectMapper().writeValueAsString(Collections.singletonList(body));
        String fast =
                JSON.toJSONString(Collections.singletonList(body), new SensitiveFormatFilter());

        // 验证返回值、状态及依赖调用。
        assertTrue(jackson.contains("a****f"));
        assertTrue(fast.contains("a****f"));
        assertEquals("**", new SensitiveFormatSerializer(4, 4, '*').format("ab"));
        assertEquals("😀****f", new SensitiveFormatSerializer(1, 1, '*').format("😀abcdf"));

        // 执行当前场景，并在结束后清理测试资源。
        try {
            new SensitiveFormatSerializer(-1, 0, '*');
            fail("应拒绝负数保留长度");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    /**
     * 自定义 FastJSON 配置保留原过滤器并合并框架字段脱敏。
     */
    @Test
    public void mergesMaskFilterWithCustomConfig() {
        // 准备测试数据和依赖。
        SoloFrameworkWebFastJsonAutoConfiguration factory =
                new SoloFrameworkWebFastJsonAutoConfiguration();

        // 执行当前场景。
        factory.setSoloFrameworkWebFastJsonProperties(new SoloFrameworkWebFastJsonProperties());

        // 准备测试数据和依赖。
        FastJsonConfig config = new FastJsonConfig();

        // 执行当前场景。
        config.setWriterFilters(
                (com.alibaba.fastjson2.filter.ValueFilter) (object, name, value) -> value);

        // 准备测试数据和依赖。
        FastJsonHttpMessageConverter converter = factory.fastJsonHttpMessageConverter(config);

        // 验证返回值、状态及依赖调用。
        assertSame(config, converter.getFastJsonConfig());
        assertEquals(2, config.getWriterFilters().length);
        assertTrue(JSON.toJSONString(new Body(), config.getWriterFilters()).contains("a****f"));

        // 执行当前场景。
        config.setWriterFilters(
                new SensitiveFormatFilter(),
                (com.alibaba.fastjson2.filter.ContextValueFilter)
                        (bean, object, name, value) ->
                                name.equals("visible") ? "custom-value" : value);
        factory.fastJsonHttpMessageConverter(config);

        // 准备测试数据和依赖。
        String merged = JSON.toJSONString(new Body(), config.getWriterFilters());

        // 验证返回值、状态及依赖调用。
        assertTrue(merged.contains("custom-value"));
        assertTrue(merged.contains("a****f"));
    }

    /**
     * 自动配置注册 Advice，启用后日志过滤有效，返回对象及原始请求仍完整。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void logsFilteredCopiesThroughMvc() throws Exception {
        // 准备测试数据和依赖。
        AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext();

        // 执行当前场景。
        context.setServletContext(new MockServletContext());
        context.register(WebConfig.class, SoloFrameworkWebRequestLoggingAutoConfiguration.class);
        context.refresh();

        // 准备测试数据和依赖。
        Logger logger = (Logger) LoggerFactory.getLogger(HttpRequestLoggingFilter.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();

        // 执行当前场景。
        appender.start();
        logger.addAppender(appender);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            SoloFrameworkWebRequestLoggingProperties properties =
                    context.getBean(SoloFrameworkWebProperties.class).getRequestLogging();
            FilterRegistrationBean<?> registration =
                    context.getBean("httpRequestLoggingFilterRegistration", FilterRegistrationBean.class);
            HttpRequestLoggingFilter filter = (HttpRequestLoggingFilter) registration.getFilter();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();
            String input =
                    "{\"visible\":\"ok\",\"hidden\":\"private-example\",\"token\":\"example-token\",\"masked\":\"abcdef\"}";
            String result =
                    mvc.perform(
                                    post("/echo")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(input))
                            .andReturn()
                            .getResponse()
                            .getContentAsString();
            assertTrue(result.contains("private-example"));
            assertTrue(result.contains("a****f"));
            assertEquals(2, appender.list.size());
            assertTrue(appender.list.get(0).getFormattedMessage().startsWith("Http请求开始"));
            String completed = appender.list.get(1).getFormattedMessage();
            assertTrue(completed.startsWith("Http请求结束"));
            assertTrue(completed.contains("body = {"));
            assertTrue(completed.contains("a****f"));
            assertFalse(completed.contains("private-example"));
            assertFalse(completed.contains("example-token"));

            // 总开关关闭时，业务调用仍可执行且开始、结束日志均不输出。
            appender.list.clear();
            properties.setEnabled(false);
            assertEquals(200, mvc.perform(post("/echo").contentType(MediaType.APPLICATION_JSON)
                    .content(input)).andReturn().getResponse().getStatus());
            assertTrue(appender.list.isEmpty());
            properties.setEnabled(true);

            // 空正文显示为空对象，接口排除覆盖正常响应和异常响应。
            mvc.perform(post("/echo").contentType(MediaType.APPLICATION_JSON).content(new byte[0]));
            assertTrue(appender.list.get(1).getFormattedMessage().endsWith("body = {}"));
            appender.list.clear();
            mvc.perform(post("/excluded").contentType(MediaType.APPLICATION_JSON).content(input));
            assertTrue(appender.list.isEmpty());
            mvc.perform(
                    post("/excluded/error").contentType(MediaType.APPLICATION_JSON).content(input));
            assertTrue(appender.list.isEmpty());
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            context.close();
        }
    }

    /**
     * 列表嵌套、配置排除、流及序列化异常均生成安全日志副本。
     */
    @Test
    public void formatsNestedAndUnsupportedBodies() {
        // 准备测试数据和依赖。
        RequestLogFormatter formatter = new RequestLogFormatter();
        Body body = new Body();
        String value =
                formatter.format(
                        Collections.singletonList(body),
                        Collections.singletonList("visible"),
                        2000);

        // 验证返回值、状态及依赖调用。
        assertFalse(value.contains("private-example"));
        assertFalse(value.contains("example-token"));
        assertFalse(value.contains("visible"));
        assertTrue(value.contains("a****f"));
        assertTrue(
                formatter
                        .format(
                                new ByteArrayInputStream(new byte[] {1}),
                                Collections.emptyList(),
                                200)
                        .contains("已隐藏"));
        assertEquals("[文本内容已隐藏]", formatter.format("root-example", Collections.emptyList(), 200));
        assertEquals("[内容无法记录]", formatter.format(new Broken(), Collections.emptyList(), 200));
        assertTrue(
                formatter
                        .format(
                                Collections.singletonMap("data", "1234567890"),
                                Collections.emptyList(),
                                5)
                        .contains("已截断"));
    }

    /**
     * 根 JSON 文本、字段别名及 FastJSON 隐藏字段遵守相同过滤规则。
     */
    @Test
    public void handlesTextNodesAndAliases() {
        // 准备测试数据和依赖。
        RequestLogFormatter formatter = new RequestLogFormatter();

        // 验证返回值、状态及依赖调用。
        assertEquals(
                "[文本内容已隐藏]",
                formatter.format(
                        TextNode.valueOf("private-example"), Collections.emptyList(), 200));
        assertEquals(
                "[文本内容已隐藏]",
                formatter.format("private-example".toCharArray(), Collections.emptyList(), 200));
        assertFalse(
                formatter
                        .format(new Aliases(), Collections.emptyList(), 200)
                        .contains("private-example"));
        assertFalse(
                formatter
                        .format(new ConfiguredAlias(), Collections.singletonList("actual"), 200)
                        .contains("private-example"));
        assertTrue(
                formatter
                        .format(new ConfiguredAlias(), Collections.emptyList(), 200)
                        .contains("private-example"));
        assertFalse(
                formatter
                        .format(new HiddenAnyGetter(), Collections.emptyList(), 200)
                        .contains("private-example"));
    }

    /**
     * 装配实际 MVC 测试入口及消息转换器的配置。
     */
    @Configuration
    @EnableWebMvc
    public static class WebConfig implements WebMvcConfigurer {

        /**
         * 创建 MVC 日志测试控制器。
         *
         * @return MVC 日志测试控制器
         */
        @Bean
        public Echo controller() {
            // 执行当前场景。
            return new Echo();
        }

        /**
         * 将当前配置的消息转换器加入 MVC 转换器链。
         *
         * @param converters MVC 消息转换器列表
         */
        @Override
        public void configureMessageConverters(List<HttpMessageConverter<?>> converters) {
            // 准备测试数据和依赖。
            FastJsonHttpMessageConverter converter = new FastJsonHttpMessageConverter();

            // 执行当前场景。
            converter.setSupportedMediaTypes(Collections.singletonList(MediaType.APPLICATION_JSON));

            // 准备测试数据和依赖。
            FastJsonConfig config = new FastJsonConfig();

            // 执行当前场景。
            config.setWriterFilters(new SensitiveFormatFilter());
            converter.setFastJsonConfig(config);
            converters.add(converter);
        }

    }

    /**
     * 验证请求与异常响应日志的控制器。
     */
    @RestController
    public static class Echo {

        /**
         * 原样返回已转换的请求，供测试核对业务内容。
         *
         * @param body 请求或响应对象
         * @return 传入的原业务请求对象
         */
        @PostMapping("/echo")
        public Body echo(@RequestBody Body body) {
            // 执行当前场景。
            return body;
        }

        /**
         * 返回带日志排除注解接口的请求内容。
         *
         * @param body 请求或响应对象
         * @return 传入的原业务请求对象
         */
        @NoRequestLogging
        @PostMapping("/excluded")
        public Body excluded(@RequestBody Body body) {
            // 执行当前场景。
            return body;
        }

        /**
         * 触发异常处理分支以验证日志排除。
         *
         * @param body 请求或响应对象
         * @return 当前场景通过异常处理产生的响应
         */
        @NoRequestLogging
        @PostMapping("/excluded/error")
        public Body excludedError(@RequestBody Body body) {
            // 执行当前场景。
            throw new IllegalStateException();
        }

        /**
         * 构造异常响应，供测试验证原接口排除规则。
         *
         * @return 包含业务状态及异常元信息的失败响应
         */
        @ExceptionHandler(IllegalStateException.class)
        public Map<String, String> error() {
            // 执行当前场景。
            return Collections.singletonMap("message", "private-example");
        }

    }

    /**
     * 包含普通、敏感和排除字段的请求测试模型。
     */
    public static class Body {

        public String visible = "ok";
        @NoRequestLoggingField public String hidden = "private-example";
        public String token = "example-token";

        @SensitiveFormat(prefixKeep = 1, suffixKeep = 1)
        public String masked = "abcdef";

    }

    /**
     * 通过 getter 异常验证日志序列化失败处理。
     */
    public static class Broken {

        /**
         * 获取属性值。
         *
         * @return 当前模型的属性值
         */
        public String getValue() {
            // 执行当前场景。
            throw new IllegalStateException("example");
        }

    }

    /**
     * 包含不同序列化别名的日志过滤测试模型。
     */
    public static class Aliases {

        @JSONField(name = "token")
        public String value = "private-example";

        @JsonProperty("alias")
        public String token = "private-example";

        @JSONField(serialize = false)
        public String hidden = "private-example";

    }

    /**
     * 用于验证按原字段名排除的别名模型。
     */
    public static class ConfiguredAlias {

        @JsonProperty("alias")
        public String actual = "private-example";

    }

    /**
     * 用于验证动态属性排除的测试模型。
     */
    public static class HiddenAnyGetter {

        /**
         * 获取供排除测试使用的动态属性。
         *
         * @return 用于排除验证的动态字段集合
         */
        @JsonAnyGetter
        @NoRequestLoggingField
        public Map<String, String> getHidden() {
            // 执行当前场景。
            return Collections.singletonMap("ordinary", "private-example");
        }

    }

}
