package com.solo.framework.web.handle;

import static org.junit.Assert.*;

import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.web.annotation.NoRequestLogging;
import com.solo.framework.web.interceptor.HttpRequestLoggingInterceptor;
import java.util.*;
import org.junit.Test;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.http.MediaType;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.*;
import org.springframework.mock.web.*;
import org.springframework.web.context.request.*;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 验证两种 MVC 日志入口的开关、排除规则、用户信息及请求作用域。
 */
public class LoggingEntryPointsTest {

    /**
     * 拦截器覆盖非控制器处理器、无开始时间、各媒体类型及用户信息开关。
     *
     * @throws Exception 方法解析失败时抛出
     */
    @Test
    public void appliesInterceptorLifecycleAndUserOptions() throws Exception {
        SoloFrameworkWebRequestLoggingProperties config =
                new SoloFrameworkWebRequestLoggingProperties();
        config.setExcludeUris(Collections.singletonList("/skip"));
        HttpRequestLoggingInterceptor interceptor = new HttpRequestLoggingInterceptor(config);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpServletRequest excluded = new MockHttpServletRequest("GET", "/skip");
        assertTrue(interceptor.preHandle(excluded, response, new Object()));
        interceptor.afterCompletion(excluded, response, new Object(), null);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/logged");
        interceptor.afterCompletion(request, response, new Object(), null);
        LoginUser<?> previous = SoloFrameworkUserContextHolder.getUser();
        try {
            config.setLogUserInfo(false);
            interceptor.preHandle(request, response, new Object());
            config.setLogUserInfo(true);
            SoloFrameworkUserContextHolder.clear();
            request.setContentType("application/json");
            interceptor.preHandle(request, response, new Object());
            LoginUser<Object> user = new LoginUser<>();
            user.setUserCode("log-user");
            user.setUserName("日志测试用户");
            SoloFrameworkUserContextHolder.setUser(user);
            request.setContentType("application/octet-stream");
            interceptor.preHandle(request, response, new Object());
            interceptor.afterCompletion(request, response, new Object(), null);
        } finally {
            SoloFrameworkUserContextHolder.setUser(previous);
        }
    }

    /**
     * 请求和响应 Advice 同时检查当前路径、原处理器、方法与类型注解。
     *
     * @throws Exception 方法解析失败时抛出
     */
    @Test
    public void appliesAdviceExclusionsAcrossRequestScopes() throws Exception {
        RequestAttributes previous = RequestContextHolder.getRequestAttributes();
        SoloFrameworkWebRequestLoggingProperties config =
                new SoloFrameworkWebRequestLoggingProperties();
        config.setLogRequestBody(true);
        config.setLogResponseBody(true);
        config.setExcludeUris(Collections.singletonList("/skip"));
        HttpBodyLoggingAdvice advice = new HttpBodyLoggingAdvice(config);
        MethodParameter plain = new MethodParameter(Endpoint.class.getMethod("plain"), -1);
        MethodParameter ignored = new MethodParameter(Endpoint.class.getMethod("ignored"), -1);
        MethodParameter constructor = new MethodParameter(Endpoint.class.getConstructor(), -1);
        try {
            RequestContextHolder.resetRequestAttributes();
            Object body = Collections.singletonMap("value", "kept");
            assertSame(
                    body,
                    advice.afterBodyRead(
                            body, null, plain, Object.class, StringHttpMessageConverter.class));
            assertTrue(advice.supports(constructor, StringHttpMessageConverter.class));
            assertFalse(advice.supports(ignored, StringHttpMessageConverter.class));
            assertFalse(
                    advice.supports(
                            plain.withContainingClass(Excluded.class),
                            StringHttpMessageConverter.class));
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/logged");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            assertTrue(advice.supports(plain, StringHttpMessageConverter.class));
            request.setAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE, new Object());
            assertTrue(advice.supports(plain, StringHttpMessageConverter.class));
            request.setAttribute(
                    HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                    new HandlerMethod(new Endpoint(), Endpoint.class.getMethod("ignored")));
            assertFalse(advice.supports(plain, StringHttpMessageConverter.class));
            request.setAttribute(
                    HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                    new HandlerMethod(new Excluded(), Excluded.class.getMethod("plain")));
            assertFalse(advice.supports(plain, StringHttpMessageConverter.class));
            request.removeAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
            request.setRequestURI("/skip");
            assertFalse(advice.supports(plain, StringHttpMessageConverter.class));
            assertSame(
                    body,
                    advice.beforeBodyWrite(
                            body,
                            plain,
                            MediaType.APPLICATION_JSON,
                            StringHttpMessageConverter.class,
                            new ServletServerHttpRequest(request),
                            new ServletServerHttpResponse(new MockHttpServletResponse())));
            assertEquals(Ordered.HIGHEST_PRECEDENCE, advice.getOrder());
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }

    /**
     * 方法级日志排除测试入口。
     */
    public static class Endpoint {

        /**
         * 普通返回入口。
         */
        public void plain() {}

        /**
         * 排除日志入口。
         */
        @NoRequestLogging
        public void ignored() {}

    }

    /**
     * 类型级日志排除测试入口。
     */
    @NoRequestLogging
    public static class Excluded extends Endpoint {

    }

}
