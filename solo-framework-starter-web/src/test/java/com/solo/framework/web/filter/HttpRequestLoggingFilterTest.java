package com.solo.framework.web.filter;

import static org.junit.Assert.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.solo.framework.core.properties.web.SoloFrameworkWebProperties;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.web.annotation.*;
import com.solo.framework.web.configuration.web.request.SoloFrameworkWebRequestLoggingAutoConfiguration;
import com.solo.framework.web.handle.HttpBodyLoggingAdvice;
import com.solo.framework.web.util.SoloFrameworkWebRequestUtil;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.servlet.*;
import javax.servlet.http.*;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.mock.web.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

/**
 * 验证请求日志 Filter 对业务输入、错误、排除规则、缓存及异步请求的处理。
 */
public class HttpRequestLoggingFilterTest {

    /**
     * 正常 JSON、表单及文件请求仍可完整读取，日志采用过滤后的副本。
     *
     * @throws Exception MVC 调用失败时抛出
     */
    @Test
    public void preservesJsonFormAndMultipartRequests() throws Exception {
        SoloFrameworkWebRequestLoggingProperties properties = properties();
        ListAppender<ILoggingEvent> logs = attach();

        try {
            MockMvc mvc =
                    MockMvcBuilders.standaloneSetup(new Endpoint())
                            .addFilters(new HttpRequestLoggingFilter(properties))
                            .build();
            String body =
                    "{\"number\":1,\"secretAlias\":\"private-example\",\"ordinary\":\"kept\"}";
            String result =
                    mvc.perform(post("/json").contentType(MediaType.APPLICATION_JSON).content(body))
                            .andReturn()
                            .getResponse()
                            .getContentAsString();
            assertEquals("kept", result);
            assertEquals(1, logs.list.size());
            assertTrue(text(logs).contains("kept"));
            assertFalse(text(logs).contains("private-example"));

            // 表单使用容器参数，文件请求不缓存上传文件。
            assertEquals(
                    "form-value",
                    mvc.perform(
                                    post("/form")
                                            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                            .param("value", "form-value"))
                            .andReturn()
                            .getResponse()
                            .getContentAsString());
            MockMultipartFile file =
                    new MockMultipartFile(
                            "file",
                            "file.txt",
                            "text/plain",
                            "file-private".getBytes(StandardCharsets.UTF_8));
            assertEquals(
                    "12",
                    mvc.perform(multipart("/file").file(file))
                            .andReturn()
                            .getResponse()
                            .getContentAsString());
            assertFalse(text(logs).contains("file-private"));
        } finally {
            detach(logs);
        }
    }

    /**
     * 参数绑定、拦截器和过滤器异常均有完成日志，并保留业务错误。
     *
     * @throws Exception 请求调用失败时抛出
     */
    @Test
    public void coversFailuresBeforeController() throws Exception {
        ListAppender<ILoggingEvent> logs = attach();

        try {
            MockMvc mvc =
                    MockMvcBuilders.standaloneSetup(new Endpoint())
                            .addFilters(new HttpRequestLoggingFilter(properties()))
                            .addInterceptors(
                                    new HandlerInterceptor() {

                                        /**
                                         * 在业务入口前执行当前模块的接口适用性检查。
                                         *
                                         * @param request 当前请求
                                         * @param response 当前响应
                                         * @param handler MVC 请求处理器
                                         * @return 满足上述条件时返回 true，否则返回 false
                                         */
                                        @Override
                                        public boolean preHandle(
                                                HttpServletRequest request,
                                                HttpServletResponse response,
                                                Object handler) {
                                            if (request.getRequestURI().equals("/blocked")) {
                                                response.setStatus(401);
                                                return false;
                                            }

                                            return true;
                                        }

                                    })
                            .build();
            String invalidType =
                    "{\"number\":\"invalid\",\"secretAlias\":\"private-example\",\"ordinary\":\"kept\"}";
            assertEquals(
                    400,
                    mvc.perform(
                                    post("/json")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(invalidType))
                            .andReturn()
                            .getResponse()
                            .getStatus());
            assertTrue(text(logs).contains("status=400"));
            assertFalse(text(logs).contains("private-example"));
            mvc.perform(get("/blocked"));
            assertTrue(text(logs).contains("status=401"));

            // 下游 Filter 抛出的原异常必须继续向上传递。
            ServletException failure = new ServletException("private-exception");
            try {
                new HttpRequestLoggingFilter(properties())
                        .doFilter(
                                new MockHttpServletRequest("GET", "/failure"),
                                new MockHttpServletResponse(),
                                (request, response) -> {
                                    throw failure;
                                });
                fail("应保留原异常");
            } catch (ServletException expected) {
                assertSame(failure, expected);
            }
            assertTrue(text(logs).contains("failureType=javax.servlet.ServletException"));
            assertFalse(text(logs).contains("private-exception"));
        } finally {
            detach(logs);
        }
    }

    /**
     * 超过缓存上限仍把完整正文交给业务，日志故障也不阻止请求。
     *
     * @throws Exception 请求调用失败时抛出
     */
    @Test
    public void boundsCacheAndToleratesLoggingFailure() throws Exception {
        SoloFrameworkWebRequestLoggingProperties properties = properties();
        properties.setMaxCachedBodyBytes(8);
        ListAppender<ILoggingEvent> logs = attach();

        try {
            String body = "{\"ordinary\":\"a-complete-body\"}";
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/raw");
            request.setContentType("application/json");
            request.setContent(body.getBytes(StandardCharsets.UTF_8));
            new HttpRequestLoggingFilter(properties)
                    .doFilter(
                            request,
                            new MockHttpServletResponse(),
                            (incoming, response) -> {
                                assertEquals(
                                        body,
                                        org.springframework.util.StreamUtils.copyToString(
                                                incoming.getInputStream(), StandardCharsets.UTF_8));
                            });
            assertTrue(text(logs).contains("缓存已超限"));

            // 模拟日志字段读取失败，原链路仍被执行。
            MockHttpServletRequest broken =
                    new MockHttpServletRequest("GET", "/logging-failure") {

                        /**
                         * 为当前测试提供请求头读取或故障场景。
                         *
                         * @return 当前测试请求提供的头部名称集合
                         */
                        @Override
                        public Enumeration<String> getHeaderNames() {
                            throw new IllegalStateException("private-error");
                        }

                    };
            boolean[] executed = {false};
            new HttpRequestLoggingFilter(properties)
                    .doFilter(
                            broken,
                            new MockHttpServletResponse(),
                            (incoming, response) -> executed[0] = true);
            assertTrue(executed[0]);
            assertFalse(text(logs).contains("private-error"));
        } finally {
            detach(logs);
        }
    }

    /**
     * 方法、URI 及受保护正文排除生效，Advice 已记录的正文不会重复输出。
     *
     * @throws Exception 请求调用失败时抛出
     */
    @Test
    public void respectsExclusionsAndAdviceDeduplication() throws Exception {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        SoloFrameworkWebRequestLoggingProperties properties = properties();
        properties.setExcludeUris(Collections.singletonList("/skip/**"));
        ListAppender<ILoggingEvent> logs = attach();

        try {
            MockMvc mvc =
                    MockMvcBuilders.standaloneSetup(new Endpoint())
                            .setControllerAdvice(new HttpBodyLoggingAdvice(properties))
                            .addFilters(new HttpRequestLoggingFilter(properties))
                            .build();
            mvc.perform(get("/excluded"));
            mvc.perform(get("/skip/path"));
            assertTrue(logs.list.isEmpty());
            String body = "{\"number\":1,\"ordinary\":\"unique-marker\"}";
            mvc.perform(post("/json").contentType(MediaType.APPLICATION_JSON).content(body));
            assertTrue(text(logs).contains("已记录转换后正文"));
            assertFalse(text(logs).contains("unique-marker"));
            MockHttpServletRequest encrypted = new MockHttpServletRequest("GET", "/protected");
            encrypted.setAttribute(SoloFrameworkWebRequestUtil.PROTECTED_BODY_ATTRIBUTE, true);
            int size = logs.list.size();
            new HttpRequestLoggingFilter(properties)
                    .doFilter(encrypted, new MockHttpServletResponse(), (request, response) -> {});
            assertEquals(size, logs.list.size());
        } finally {
            detach(logs);
        }
    }

    /**
     * 异步完成仅记录一次，回调恢复请求 MDC 并保留容器原上下文。
     *
     * @throws Exception 过滤调用失败时抛出
     */
    @Test
    public void recordsAsyncCompletionExactlyOnce() throws Exception {
        ListAppender<ILoggingEvent> logs = attach();
        Map<String, String> previous = MDC.getCopyOfContextMap();

        try {
            MDC.put("traceId", "request-trace");
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/async");
            request.setAsyncSupported(true);
            MockHttpServletResponse response = new MockHttpServletResponse();
            new HttpRequestLoggingFilter(properties())
                    .doFilter(
                            request,
                            response,
                            (incoming, outgoing) -> incoming.startAsync(incoming, outgoing));
            assertTrue(logs.list.isEmpty());
            MDC.put("traceId", "container-trace");
            MockAsyncContext async = (MockAsyncContext) request.getAsyncContext();
            for (AsyncListener listener : async.getListeners()) {
                listener.onTimeout(new AsyncEvent(async));
            }
            response.setStatus(503);
            async.complete();
            async.complete();
            assertEquals(1, logs.list.size());
            assertEquals("request-trace", logs.list.get(0).getMDCPropertyMap().get("traceId"));
            assertEquals("container-trace", MDC.get("traceId"));
            assertTrue(text(logs).contains("status=503"));
            assertTrue(text(logs).contains("异步超时"));

            // 初始接口排除结果在异步错误派发更换处理方法后仍有效。
            MockHttpServletRequest excluded = new MockHttpServletRequest("GET", "/excluded-async");
            excluded.setAsyncSupported(true);
            excluded.setAttribute(
                    HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                    new HandlerMethod(new Endpoint(), Endpoint.class.getMethod("excluded")));
            new HttpRequestLoggingFilter(properties())
                    .doFilter(
                            excluded,
                            new MockHttpServletResponse(),
                            (incoming, outgoing) -> incoming.startAsync(incoming, outgoing));
            excluded.setAttribute(
                    HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                    new HandlerMethod(new Endpoint(), Endpoint.class.getMethod("blocked")));
            ((MockAsyncContext) excluded.getAsyncContext()).complete();
            assertEquals(1, logs.list.size());
        } finally {
            if (previous == null) {
                MDC.clear();
            } else {
                MDC.setContextMap(previous);
            }
            detach(logs);
        }
    }

    /**
     * 绑定失败的缓存正文仍遵守输入别名、写入专用及忽略字段规则。
     *
     * @throws Exception 方法元信息读取失败时抛出
     */
    @Test
    public void protectsInputAliasesAndHiddenFields() throws Exception {
        com.solo.framework.web.util.RequestLogFormatter formatter =
                new com.solo.framework.web.util.RequestLogFormatter();
        HandlerMethod handler =
                new HandlerMethod(new Endpoint(), Endpoint.class.getMethod("json", Input.class));
        String body =
                "{\"external\":\"private-marker\",\"external2\":\"private-marker\",\"ignored\":\"private-marker\",\"inputOnly\":\"private-marker\",\"classHidden\":\"private-marker\",\"contextual\":{\"privateValue\":\"private-marker\"},\"setterAlias\":\"private-marker\",\"ordinary\":\"kept\"}";
        String output =
                formatter.formatCachedJson(
                        body.getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8,
                        handler,
                        Collections.emptyList(),
                        20000);
        assertFalse(output.contains("private-marker"));
        assertTrue(output.contains("kept"));

        // 参数日志同样支持声明在表单模型上的排除规则。
        List<String> exclusions = formatter.exclusionsForHandler(handler, Collections.emptyList());
        assertTrue(exclusions.contains("external"));
        assertTrue(exclusions.contains("external2"));
        assertTrue(exclusions.contains("setterAlias"));
    }

    /**
     * 真实自动配置按模式注册 Filter，拦截器模式保持原入口。
     */
    @Test
    public void selectsFilterThroughConfiguration() {
        try (AnnotationConfigWebApplicationContext context =
                new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(
                            new org.springframework.core.env.MapPropertySource(
                                    "test",
                                    Collections.singletonMap(
                                            "solo.framework.web.request-logging.mode", "filter")));
            context.register(
                    WebConfig.class, SoloFrameworkWebRequestLoggingAutoConfiguration.class);
            context.refresh();
            FilterRegistrationBean<?> registration =
                    context.getBean(
                            "httpRequestLoggingFilterRegistration", FilterRegistrationBean.class);
            assertTrue(registration.getFilter() instanceof HttpRequestLoggingFilter);
            assertTrue(registration.isAsyncSupported());
            org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
                    mapping =
                            context.getBean(
                                    org.springframework.web.servlet.mvc.method.annotation
                                            .RequestMappingHandlerMapping.class);
            Object[] interceptors =
                    org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                            mapping, "getAdaptedInterceptors");
            assertFalse(
                    Arrays.stream(interceptors)
                            .map(
                                    item ->
                                            item
                                                            instanceof
                                                            org.springframework.web.servlet.handler
                                                                    .MappedInterceptor
                                                    ? ((org.springframework.web.servlet.handler
                                                                            .MappedInterceptor)
                                                                    item)
                                                            .getInterceptor()
                                                    : item)
                            .anyMatch(
                                    item ->
                                            item
                                                    instanceof
                                                    com.solo.framework.web.interceptor
                                                            .HttpRequestLoggingInterceptor));
        }
    }

    /**
     * 自定义 Filter Bean 复用为唯一容器注册实例。
     */
    @Test
    public void reusesApplicationFilter() {
        try (AnnotationConfigWebApplicationContext context =
                new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(
                            new org.springframework.core.env.MapPropertySource(
                                    "test",
                                    Collections.singletonMap(
                                            "solo.framework.web.request-logging.mode", "filter")));
            context.register(
                    WebConfig.class,
                    CustomFilterConfig.class,
                    SoloFrameworkWebRequestLoggingAutoConfiguration.class);
            context.refresh();
            FilterRegistrationBean<?> registration =
                    context.getBean(
                            "httpRequestLoggingFilterRegistration", FilterRegistrationBean.class);
            assertSame(context.getBean(HttpRequestLoggingFilter.class), registration.getFilter());
        }
    }

    /**
     * 默认入口及关闭开关保持各自的装配规则。
     */
    @Test
    public void keepsDefaultModeAndDisableSwitch() {
        // 默认模式沿用拦截器，不创建 Filter 注册 Bean。
        try (AnnotationConfigWebApplicationContext context =
                new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(
                    WebConfig.class, SoloFrameworkWebRequestLoggingAutoConfiguration.class);
            context.refresh();
            assertFalse(context.containsBean("httpRequestLoggingFilterRegistration"));
            assertEquals(
                    SoloFrameworkWebRequestLoggingProperties.Mode.INTERCEPTOR,
                    context.getBean(SoloFrameworkWebProperties.class)
                            .getRequestLogging()
                            .getMode());
        }

        // 总开关关闭时，两类入口及正文 Advice 均不装配。
        try (AnnotationConfigWebApplicationContext context =
                new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            Map<String, Object> values = new HashMap<>();
            values.put("solo.framework.web.request-logging.enabled", "false");
            values.put("solo.framework.web.request-logging.mode", "filter");
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(new org.springframework.core.env.MapPropertySource("test", values));
            context.register(
                    WebConfig.class, SoloFrameworkWebRequestLoggingAutoConfiguration.class);
            context.refresh();
            assertFalse(context.containsBean("httpRequestLoggingFilterRegistration"));
            assertTrue(context.getBeansOfType(HttpBodyLoggingAdvice.class).isEmpty());
        }
    }

    /**
     * 创建开启正文记录的用例配置。
     *
     * @return 测试配置
     */
    private SoloFrameworkWebRequestLoggingProperties properties() {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        SoloFrameworkWebRequestLoggingProperties properties =
                new SoloFrameworkWebRequestLoggingProperties();
        properties.setLogRequestBody(true);
        properties.setLogUserInfo(false);
        return properties;
    }

    /**
     * 捕获 Filter 日志。
     *
     * @return 日志收集器
     */
    private ListAppender<ILoggingEvent> attach() {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        ((Logger) LoggerFactory.getLogger(HttpRequestLoggingFilter.class)).addAppender(logs);
        return logs;
    }

    /**
     * 取得已格式化的日志文本。
     *
     * @param logs 收集器
     * @return 合并文本
     */
    private String text(ListAppender<ILoggingEvent> logs) {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        StringBuilder text = new StringBuilder();
        logs.list.forEach(event -> text.append(event.getFormattedMessage()));
        return text.toString();
    }

    /**
     * 释放日志收集器。
     *
     * @param logs 当前收集器
     */
    private void detach(ListAppender<ILoggingEvent> logs) {
        ((Logger) LoggerFactory.getLogger(HttpRequestLoggingFilter.class)).detachAppender(logs);
        logs.stop();
    }

    /**
     * 自动配置测试的 MVC 容器。
     */
    @Configuration
    @EnableWebMvc
    public static class WebConfig {

    }

    /**
     * 提供应用自行管理的 Filter。
     */
    @Configuration
    public static class CustomFilterConfig {

        /**
         * 创建应用 Filter 实例。
         *
         * @return 自定义实例
         */
        @Bean
        public HttpRequestLoggingFilter customFilter() {
            return new HttpRequestLoggingFilter(new SoloFrameworkWebRequestLoggingProperties());
        }

    }

    /**
     * 提供正常、表单、文件和排除接口。
     */
    @RestController
    public static class Endpoint {

        /**
         * 返回绑定后的普通字段。
         *
         * @param body 请求模型
         * @return 普通字段
         */
        @PostMapping("/json")
        public String json(@RequestBody Input body) {
            return body.ordinary;
        }
        /**
         * 返回表单字段。
         *
         * @param value 表单值
         * @return 原表单值
         */
        @PostMapping("/form")
        public String form(@RequestParam String value) {
            return value;
        }
        /**
         * 返回上传文件大小。
         *
         * @param file 上传文件
         * @return 文件大小文本
         */
        @PostMapping("/file")
        public String file(@RequestParam org.springframework.web.multipart.MultipartFile file) {
            return Long.toString(file.getSize());
        }
        /**
         * 提供会被拦截器拒绝的已映射接口。
         *
         * @return 固定文本
         */
        @GetMapping("/blocked")
        public String blocked() {
            return "not-reached";
        }
        /**
         * 验证注解排除。
         *
         * @return 固定文本
         */
        @GetMapping("/excluded")
        @NoRequestLogging
        public String excluded() {
            return "ok";
        }

    }

    /**
     * 验证缓存回退中的字段别名与排除注解。
     */
    @JsonIgnoreProperties("classHidden")
    public static class Input {

        public Integer number;
        public String classHidden;

        @JsonIgnoreProperties("privateValue")
        public ContextualBody contextual;

        @NoRequestLoggingField
        @JsonProperty("secretAlias")
        public String internal;

        public String ordinary;

        @NoRequestLoggingField
        @JSONField(alternateNames = {"external"})
        public String first;

        @NoRequestLoggingField
        @JsonAlias("external2")
        public String second;

        @JsonIgnore public String ignored;

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        public String inputOnly;

        @NoRequestLoggingField private String setter;

        /**
         * 接收使用输入别名的私有属性。
         *
         * @param value 输入值
         */
        @JsonAlias("setterAlias")
        public void setSetter(String value) {
            setter = value;
        }

        /**
         * 返回私有属性供元信息识别。
         *
         * @return 属性值
         */
        public String getSetter() {
            return setter;
        }

    }
    /**
     * 验证属性级忽略规则对子对象的影响。
     */
    public static class ContextualBody {

        /**
         * 日志副本需要隐藏的字段。
         */
        public String privateValue;

    }

}
