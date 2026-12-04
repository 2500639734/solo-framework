package com.solo.framework.web.filter;

import static org.junit.Assert.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.alibaba.fastjson2.support.spring.http.converter.FastJsonHttpMessageConverter;
import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.core.user.ISoloFrameworkUser;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.web.configuration.web.SoloFrameworkWebAutoConfiguration;
import com.solo.framework.web.configuration.web.request.SoloFrameworkWebRequestLoggingAutoConfiguration;
import com.solo.framework.web.user.DefaultSoloFrameworkUser;
import javax.servlet.ServletException;
import javax.servlet.ServletRequestEvent;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import java.util.Collections;
import java.util.Objects;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.RequestContextListener;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 验证匿名请求、应用用户扩展及请求作用域清理，全部使用内存 Servlet 上下文。
 */
public class FrameworkUserIntegrationTest {

    /**
     * 默认开启时使用系统用户，应用解析器可覆盖默认值，显式关闭后跳过注册。
     */
    @Test
    public void configuresDefaultSystemUserAndApplicationOverrides() {
        try (AnnotationConfigWebApplicationContext context = context(true)) {
            assertEquals("system", context.getBean(ISoloFrameworkUser.class).getLoginUser().getUserCode());
            assertEquals("系统用户", context.getBean(ISoloFrameworkUser.class).getLoginUser().getUserName());
            assertEquals(Long.valueOf(0), context.getBean(ISoloFrameworkUser.class).getLoginUser().getEntId());
            assertTrue(context.containsBean("userFilterRegistrationBean"));
        }
        try (AnnotationConfigWebApplicationContext context = context(true, CustomUser.class)) {
            assertEquals("11", context.getBean(ISoloFrameworkUser.class).getLoginUser().getUserCode());
            assertFalse(context.containsBean("defaultSoloFrameworkUser"));
        }
        try (AnnotationConfigWebApplicationContext context = context(false)) {
            assertTrue(context.getBeansOfType(ISoloFrameworkUser.class).isEmpty());
            assertFalse(context.containsBean("userFilterRegistrationBean"));
        }
    }

    /**
     * 创建不启动网络服务的 Web 自动配置上下文。
     *
     * @param enabled 是否启用用户上下文
     * @param configurations 应用提供的配置类
     * @return 已刷新的内存 Web 上下文，由调用方关闭
     */
    private AnnotationConfigWebApplicationContext context(boolean enabled, Class<?>... configurations) {
        AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("user-switch",
                Collections.singletonMap("solo.framework.web.user.enabled", enabled)));
        if (configurations.length > 0) {
            context.register(configurations);
        }
        context.register(SoloFrameworkWebAutoConfiguration.class, Converter.class);
        context.refresh();
        return context;
    }

    /**
     * 应用解析器返回空时保留完成日志并跳过用户日志，默认系统用户正常记录。
     *
     * @throws Exception MVC 调用失败时抛出
     */
    @Test
    public void skipsUserLogsForAnonymousRequests() throws Exception {
        LoginUser<?> previousUser = SoloFrameworkUserContextHolder.getUser();
        Logger logger = (Logger) LoggerFactory.getLogger(HttpRequestLoggingFilter.class);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        try {
            SoloFrameworkWebRequestLoggingProperties properties =
                    new SoloFrameworkWebRequestLoggingProperties();
            HandlerInterceptor start = new SoloFrameworkWebRequestLoggingAutoConfiguration()
                    .httpRequestLoggingStartInterceptor().getInterceptor();
            MockMvc mvc = MockMvcBuilders.standaloneSetup(new Endpoint())
                    .addInterceptors(start)
                    .addFilters(new SoloFrameworkUserFilter(() -> null),
                            new HttpRequestLoggingFilter(properties))
                    .build();
            assertEquals("anonymous", mvc.perform(get("/user"))
                    .andReturn().getResponse().getContentAsString());
            assertEquals(2, logs.list.size());
            assertEquals("Http请求开始, uri=/user, method=GET", logs.list.get(0).getFormattedMessage());
            assertTrue(logs.list.get(1).getFormattedMessage().startsWith("Http请求结束"));
            assertNull(SoloFrameworkUserContextHolder.getUser());
            logs.list.clear();
            MockMvc defaultMvc = MockMvcBuilders.standaloneSetup(new Endpoint())
                    .addInterceptors(start)
                    .addFilters(new SoloFrameworkUserFilter(new DefaultSoloFrameworkUser()),
                            new HttpRequestLoggingFilter(properties))
                    .build();
            assertEquals("system", defaultMvc.perform(get("/user"))
                    .andReturn().getResponse().getContentAsString());
            assertTrue(logs.list.stream().anyMatch(event -> event.getFormattedMessage()
                    .contains("userCode=system, userName=系统用户")));
            assertNull(SoloFrameworkUserContextHolder.getUser());
        } finally {
            logger.detachAppender(logs);
            logs.stop();
            SoloFrameworkUserContextHolder.setUser(previousUser);
        }
    }

    /**
     * Servlet 请求监听器先于框架过滤器提供请求，异常结束后用户和请求均清理。
     *
     * @throws Exception 过滤器执行失败时抛出
     */
    @Test
    public void resolvesApplicationUserBeforeTheBusinessChainAndClearsAfterFailure()
            throws Exception {
        RequestAttributes previousRequest = RequestContextHolder.getRequestAttributes();
        LoginUser<?> previousUser = SoloFrameworkUserContextHolder.getUser();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/user");
        request.addHeader("X-Test-User", "11");
        RequestContextListener listener = new RequestContextListener();
        ServletRequestEvent event = new ServletRequestEvent(new MockServletContext(), request);
        LoginUser<Object> user = new LoginUser<>();
        user.setUserCode("11");
        user.setUserName("test-user");
        SoloFrameworkUserFilter filter = new SoloFrameworkUserFilter(() -> {
            ServletRequestAttributes attributes = (ServletRequestAttributes)
                    RequestContextHolder.currentRequestAttributes();
            assertEquals("11", attributes.getRequest().getHeader("X-Test-User"));
            return user;
        });
        try {
            // 容器先通知监听器，再执行框架及业务过滤器。
            listener.requestInitialized(event);
            filter.doFilter(request, new MockHttpServletResponse(), (input, output) ->
                    assertSame(user, SoloFrameworkUserContextHolder.getUser()));
            assertNull(SoloFrameworkUserContextHolder.getUser());
            try {
                filter.doFilter(request, new MockHttpServletResponse(), (input, output) -> {
                    throw new ServletException("business-failure");
                });
                fail("业务异常应继续向外传播");
            } catch (ServletException expected) {
                assertEquals("business-failure", expected.getMessage());
            }
            assertNull(SoloFrameworkUserContextHolder.getUser());
        } finally {
            listener.requestDestroyed(event);
            RequestContextHolder.setRequestAttributes(previousRequest);
            SoloFrameworkUserContextHolder.setUser(previousUser);
        }
    }

    /**
     * 提供 Web 自动配置所需的消息转换器。
     */
    @Configuration
    public static class Converter {

        /**
         * 创建测试用消息转换器。
         *
         * @return FastJSON 消息转换器
         */
        @Bean
        public FastJsonHttpMessageConverter converter() {
            return new FastJsonHttpMessageConverter();
        }

    }

    /**
     * 应用提供自己的用户解析器。
     */
    @Configuration
    public static class CustomUser {

        /**
         * 返回固定业务用户供自动装配替换验证。
         *
         * @return 应用用户解析器
         */
        @Bean
        public ISoloFrameworkUser user() {
            return () -> {
                LoginUser<Object> user = new LoginUser<>();
                user.setUserCode("11");
                return user;
            };
        }

    }

    /**
     * 内存 MVC 测试入口。
     */
    @RestController
    public static class Endpoint {

        /**
         * 读取框架用户，未登录时返回匿名标记。
         *
         * @return 当前用户代码或匿名标记
         */
        @GetMapping("/user")
        public String user() {
            LoginUser<?> user = SoloFrameworkUserContextHolder.getUser();
            return Objects.nonNull(user) ? user.getUserCode() : "anonymous";
        }

    }

}
