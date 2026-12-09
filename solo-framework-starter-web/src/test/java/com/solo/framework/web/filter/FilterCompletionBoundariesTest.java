package com.solo.framework.web.filter;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import ch.qos.logback.classic.*;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.turbo.TurboFilter;
import ch.qos.logback.core.read.ListAppender;
import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.web.annotation.NoRequestLogging;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.servlet.*;
import javax.servlet.http.*;
import org.junit.*;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.*;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 验证 Filter 异步错误、完成竞争、参数故障及不完整缓存的完成语义。
 */
public class FilterCompletionBoundariesTest {

    private Logger logger;
    private ListAppender<ILoggingEvent> logs;
    private LoginUser<?> previousUser;

    /**
     * 捕获完成日志并保存当前用户。
     */
    @Before
    public void attach() {
        logger = (Logger) LoggerFactory.getLogger(HttpRequestLoggingFilter.class);
        logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        previousUser = SoloFrameworkUserContextHolder.getUser();
    }

    /**
     * 清理捕获器并恢复当前用户。
     */
    @After
    public void cleanup() {
        logger.detachAppender(logs);
        logs.stop();
        SoloFrameworkUserContextHolder.setUser(previousUser);
    }

    /**
     * 关闭日志、非法媒体类型和结构化 JSON 类型均不影响下游执行。
     *
     * @throws Exception 过滤链失败时抛出
     */
    @Test
    public void handlesDisabledAndMalformedContentTypes() throws Exception {
        SoloFrameworkWebRequestLoggingProperties config = config();
        config.setEnabled(false);
        new HttpRequestLoggingFilter(config)
                .doFilter(
                        new MockHttpServletRequest(),
                        new MockHttpServletResponse(),
                        (request, response) -> {});
        assertTrue(logs.list.isEmpty());
        config.setEnabled(true);
        for (String type :
                new String[] {"invalid-content-type", "application/custom+json", "text/plain"}) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/content");
            request.setContentType(type);
            request.setContent("{}".getBytes(StandardCharsets.UTF_8));
            config.setMaxCachedBodyBytes(0);
            new HttpRequestLoggingFilter(config)
                    .doFilter(
                            request,
                            new MockHttpServletResponse(),
                            (incoming, response) -> {
                                while (incoming.getInputStream().read() != -1) {}
                            });
        }
        assertEquals(3, logs.list.size());
    }

    /**
     * 未读取及只读取部分正文时显示空对象，完整读取后显示正文。
     *
     * @throws Exception 过滤链失败时抛出
     */
    @Test
    public void logsBodyOnlyAfterCompleteRead() throws Exception {
        String body = "{\"value\":\"kept\"}";
        for (int mode = 0; mode < 3; mode++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/cached");
            request.setContentType("application/json");
            request.setContent(body.getBytes(StandardCharsets.UTF_8));
            request.setCharacterEncoding(mode == 2 ? "UTF-8" : null);
            request.setAttribute(
                    HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                    new HandlerMethod(new Endpoint(), Endpoint.class.getMethod("body", Map.class)));
            int readMode = mode;
            new HttpRequestLoggingFilter(config())
                    .doFilter(
                            request,
                            new MockHttpServletResponse(),
                            (incoming, response) -> {
                                if (readMode == 1) {
                                    incoming.getInputStream().read();
                                }
                                if (readMode == 2) {
                                    while (incoming.getInputStream().read() != -1) {}
                                }
                            });
        }
        assertTrue(logs.list.get(0).getFormattedMessage().endsWith("body = {}"));
        assertTrue(logs.list.get(1).getFormattedMessage().endsWith("body = {}"));
        assertTrue(logs.list.get(2).getFormattedMessage().endsWith("body = " + body));
    }

    /**
     * 404 补读遵循日志缓存上限，读取失败时仍输出请求状态。
     *
     * @throws Exception 过滤链失败时抛出
     */
    @Test
    public void boundsNotFoundBodyCaptureAndKeepsLoggingOnReadFailure() throws Exception {
        SoloFrameworkWebRequestLoggingProperties config = config();
        String body = "{\"value\":\"kept\"}";
        byte[] content = body.getBytes(StandardCharsets.UTF_8);

        // 恰好达到上限时仍可记录完整 JSON，超限时丢弃不完整副本。
        for (int limit : new int[] {content.length, content.length - 1}) {
            config.setMaxCachedBodyBytes(limit);
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/missing");
            request.setContentType("application/json");
            request.setContent(content);
            request.setAttribute(
                    HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                    new HandlerMethod(new Endpoint(), Endpoint.class.getMethod("body", Map.class)));
            new HttpRequestLoggingFilter(config)
                    .doFilter(request, new MockHttpServletResponse(), (incoming, response) -> {
                        incoming.getInputStream().read();
                        ((HttpServletResponse) response).setStatus(HttpServletResponse.SC_NOT_FOUND);
                    });
        }
        assertTrue(logs.list.get(0).getFormattedMessage().endsWith("body = " + body));
        assertTrue(logs.list.get(1).getFormattedMessage().endsWith("body = [请求体缓存已超限]"));

        // 连接中断时仍记录 404 及已有参数。
        MockHttpServletRequest failed = spy(new MockHttpServletRequest("POST", "/missing"));
        failed.setContentType("application/json");
        failed.addParameter("page", "1");
        ServletInputStream unavailable = mock(ServletInputStream.class);
        when(unavailable.read(any(byte[].class), anyInt(), anyInt()))
                .thenThrow(new IOException("请求流不可用"));
        doReturn(unavailable).when(failed).getInputStream();
        new HttpRequestLoggingFilter(config)
                .doFilter(failed, new MockHttpServletResponse(), (incoming, response) ->
                        ((HttpServletResponse) response).setStatus(HttpServletResponse.SC_NOT_FOUND));
        String failureLog = logs.list.get(2).getFormattedMessage();
        assertTrue(failureLog.contains("status=404"));
        assertTrue(failureLog.endsWith("params={\"page\":\"1\"}, body = {}"));
    }

    /**
     * 文件请求只读取查询串，请求体为空时输出空对象。
     *
     * @throws Exception 过滤链失败时抛出
     */
    @Test
    public void logsMultipartQueriesAndCurrentUser() throws Exception {
        LoginUser<Object> user = new LoginUser<>();
        user.setUserCode("integration-user");
        user.setUserName("测试用户");
        SoloFrameworkUserContextHolder.setUser(user);
        SoloFrameworkWebRequestLoggingProperties config = config();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/multipart");
        request.setContentType("multipart/form-data");
        request.setQueryString("value=hello%20world&flag");
        new HttpRequestLoggingFilter(config)
                .doFilter(request, new MockHttpServletResponse(),
                        (incoming, response) -> HttpRequestLoggingFilter.recordRequestStart(request));
        assertTrue(text().contains("hello world"));
        assertTrue(text().contains("integration-user"));
        SoloFrameworkUserContextHolder.clear();
        new HttpRequestLoggingFilter(config)
                .doFilter(
                        new MockHttpServletRequest(),
                        new MockHttpServletResponse(),
                        (incoming, response) -> {});
        assertTrue(logs.list.get(logs.list.size() - 1).getFormattedMessage().endsWith("body = {}"));
    }

    /**
     * 跨异步周期重新注册监听器，发生完成竞争时仅输出一条结束日志。
     *
     * @throws Exception 异步回调失败时抛出
     */
    @Test
    public void recordsErrorsAndAsyncRegistrationRaces() throws Exception {
        for (Throwable failure : new Throwable[] {null, new IllegalArgumentException("仅供测试")}) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/async-error");
            request.setAsyncSupported(true);
            new HttpRequestLoggingFilter(config())
                    .doFilter(
                            request,
                            new MockHttpServletResponse(),
                            (incoming, response) -> incoming.startAsync(incoming, response));
            MockAsyncContext context = (MockAsyncContext) request.getAsyncContext();
            AsyncListener listener = context.getListeners().get(0);
            listener.onError(new AsyncEvent(context, failure));
            AsyncContext next = mock(AsyncContext.class);
            listener.onStartAsync(new AsyncEvent(next));
            verify(next).addListener(listener);
            doThrow(new IllegalStateException("已完成")).when(next).addListener(listener);
            listener.onStartAsync(new AsyncEvent(next));
            listener.onComplete(new AsyncEvent(context));
        }
        assertEquals(2, logs.list.size());
        assertFalse(text().contains("failureType"));
        assertFalse(text().contains("java.lang.IllegalArgumentException"));
        MockHttpServletRequest race = spy(new MockHttpServletRequest("GET", "/registration-race"));
        AsyncContext completed = mock(AsyncContext.class);
        doReturn(true).when(race).isAsyncStarted();
        doReturn(completed).when(race).getAsyncContext();
        doThrow(new IllegalStateException("已完成")).when(completed).addListener(any());
        new HttpRequestLoggingFilter(config())
                .doFilter(race, new MockHttpServletResponse(), (incoming, response) -> {});
        assertEquals(3, logs.list.size());
    }

    /**
     * 元信息读取失败、参数形态失败和日志后端失败均保留正常业务执行。
     *
     * @throws Exception 过滤链失败时抛出
     */
    @Test
    public void toleratesMetadataParameterAndBackendFailures() throws Exception {
        MockHttpServletRequest metadata = spy(new MockHttpServletRequest());
        doThrow(new IllegalStateException("元信息不可用"))
                .when(metadata)
                .getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        new HttpRequestLoggingFilter(config())
                .doFilter(metadata, new MockHttpServletResponse(), (incoming, response) -> {});
        assertTrue(logs.list.isEmpty());
        MockHttpServletRequest parameter = spy(new MockHttpServletRequest());
        // 第三次读取处理方法发生在参数元信息推导阶段。
        doReturn(null, null)
                .doThrow(new IllegalStateException("参数元信息不可用"))
                .when(parameter)
                .getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        new HttpRequestLoggingFilter(config())
                .doFilter(parameter, new MockHttpServletResponse(), (incoming, response) -> {});
        assertTrue(text().contains("参数类型无法安全记录"));
        MockHttpServletRequest broken = spy(new MockHttpServletRequest());
        doThrow(new IllegalStateException("请求头不可用")).when(broken).getHeaderNames();
        LoggerContext context = logger.getLoggerContext();
        TurboFilter backend = mock(TurboFilter.class);
        when(backend.decide(any(), eq(logger), eq(Level.INFO), startsWith("Http请求开始"), any(), any()))
                .thenThrow(new IllegalStateException("开始日志不可用"));
        when(backend.decide(any(), eq(logger), eq(Level.WARN), anyString(), any(), any()))
                .thenThrow(new IllegalStateException("日志后端失败"));
        context.addTurboFilter(backend);
        try {
            boolean[] executed = {false};
            new HttpRequestLoggingFilter(config())
                    .doFilter(
                            broken,
                            new MockHttpServletResponse(),
                            (incoming, response) -> {
                                HttpRequestLoggingFilter.recordRequestStart((HttpServletRequest) incoming);
                                executed[0] = true;
                            });
            assertTrue(executed[0]);
        } finally {
            context.getTurboFilterList().remove(backend);
        }
    }

    /**
     * 类型级日志排除同样影响完成记录。
     *
     * @throws Exception 方法查询失败时抛出
     */
    @Test
    public void excludesWholeController() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(
                HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                new HandlerMethod(new Excluded(), Excluded.class.getMethod("call")));
        new HttpRequestLoggingFilter(config())
                .doFilter(request, new MockHttpServletResponse(), (incoming, response) -> {});
        assertTrue(logs.list.isEmpty());
    }

    /**
     * 原始路由未排除而异步完成时改为排除路由，完成记录仍遵守当前路由。
     *
     * @throws Exception 过滤链或方法解析失败时抛出
     */
    @Test
    public void respectsExclusionAddedDuringAsyncDispatch() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/later-excluded");
        request.setAsyncSupported(true);
        new HttpRequestLoggingFilter(config())
                .doFilter(
                        request,
                        new MockHttpServletResponse(),
                        (incoming, response) -> incoming.startAsync(incoming, response));
        request.setAttribute(
                HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                new HandlerMethod(new Excluded(), Excluded.class.getMethod("call")));
        ((MockAsyncContext) request.getAsyncContext()).complete();
        assertTrue(logs.list.isEmpty());
    }

    /**
     * 创建启用正文记录的日志配置。
     *
     * @return 本场景独立配置
     */
    private SoloFrameworkWebRequestLoggingProperties config() {
        SoloFrameworkWebRequestLoggingProperties properties =
                new SoloFrameworkWebRequestLoggingProperties();
        return properties;
    }

    /**
     * 合并捕获日志，仅用于验证固定标记。
     *
     * @return 捕获的日志文本
     */
    private String text() {
        StringBuilder text = new StringBuilder();
        for (ILoggingEvent log : logs.list) {
            text.append(log.getFormattedMessage());
        }
        return text.toString();
    }

    /**
     * 用于缓存正文类型识别的端点。
     */
    public static class Endpoint {

        /**
         * 接受 JSON 对象。
         *
         * @param body 请求正文
         */
        public void body(@RequestBody Map<String, Object> body) {}

    }

    /**
     * 整类排除日志的端点。
     */
    @NoRequestLogging
    public static class Excluded {

        /**
         * 提供类型标记识别入口。
         */
        public void call() {}

    }

}
