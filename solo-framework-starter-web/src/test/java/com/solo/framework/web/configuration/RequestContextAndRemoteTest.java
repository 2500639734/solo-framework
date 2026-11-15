package com.solo.framework.web.configuration;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.core.constant.SoloFrameworkRequestHeaderConstant;
import com.solo.framework.core.context.*;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.SoloFrameworkProperties;
import com.solo.framework.core.properties.web.remote.SoloFrameworkWebRemoteProperties;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.web.configuration.web.remote.SoloFrameworkWebRemoteAutoConfiguration;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.filter.*;
import com.solo.framework.web.interceptor.*;
import com.solo.framework.web.trace.DefaultSoloFrameworkTraceId;
import com.solo.framework.web.wrapper.BufferingClientHttpResponseWrapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.servlet.ServletException;
import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;
import org.junit.*;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.*;
import org.springframework.http.client.*;
import org.springframework.mock.http.client.*;
import org.springframework.mock.web.*;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestTemplate;

/**
 * 验证请求上下文清理、两种实际 HTTP 客户端及远程响应缓存。
 */
public class RequestContextAndRemoteTest {

    private SoloFrameworkProperties previous;

    /**
     * 为远程日志提供本测试专用运行配置。
     */
    @Before
    public void prepare() {
        previous = SoloFrameworkRuntimeInfo.INSTANCE.getSoloFrameworkProperties();
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(new SoloFrameworkProperties());
    }

    /**
     * 恢复配置并清除线程数据。
     */
    @After
    public void cleanup() {
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(previous);
        SoloFrameworkTraceIdContextHolder.removeTraceId();
        SoloFrameworkUserContextHolder.clear();
        MDC.clear();
    }

    /**
     * 链路解析保留传入标识，正常结束和异常结束均清理线程上下文。
     *
     * @throws Exception 过滤链执行失败时抛出
     */
    @Test
    public void managesTraceAndUserFilterScopes() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(SoloFrameworkRequestHeaderConstant.X_REQUEST_ID, "incoming-trace");
        DefaultSoloFrameworkTraceId resolver = new DefaultSoloFrameworkTraceId();
        assertEquals("incoming-trace", resolver.getTraceId(request));
        assertNotNull(UUID.fromString(resolver.getTraceId(new MockHttpServletRequest())));
        SoloFrameworkTraceIdFilter traces = new SoloFrameworkTraceIdFilter(resolver);
        LoginUser<Object> user = new LoginUser<>();
        user.setUserCode("user");
        SoloFrameworkUserFilter users = new SoloFrameworkUserFilter(() -> user);
        MockHttpServletResponse response = new MockHttpServletResponse();
        traces.doFilter(
                request,
                response,
                (req, res) ->
                        users.doFilter(
                                req,
                                res,
                                (inner, result) -> {
                                    assertEquals(
                                            "incoming-trace",
                                            SoloFrameworkTraceIdContextHolder.getTraceId());
                                    assertEquals(
                                            "incoming-trace",
                                            MDC.get(SoloFrameworkRequestHeaderConstant.TRACE_ID));
                                    assertSame(user, SoloFrameworkUserContextHolder.getUser());
                                }));
        assertNull(SoloFrameworkTraceIdContextHolder.getTraceId());
        assertNull(SoloFrameworkUserContextHolder.getUser());
        assertNull(MDC.get(SoloFrameworkRequestHeaderConstant.TRACE_ID));
        assertThrows(
                ServletException.class,
                () ->
                        traces.doFilter(
                                request,
                                response,
                                (req, res) ->
                                        users.doFilter(
                                                req,
                                                res,
                                                (inner, result) -> {
                                                    throw new ServletException("测试异常");
                                                })));
        assertNull(SoloFrameworkTraceIdContextHolder.getTraceId());
        assertNull(SoloFrameworkUserContextHolder.getUser());
    }

    /**
     * 缓存响应体可反复读取，状态、头和关闭操作均委托原响应。
     *
     * @throws Exception 响应读取失败时抛出
     */
    @Test
    public void buffersBodyWithoutChangingResponseContract() throws Exception {
        ClientHttpResponse original = mock(ClientHttpResponse.class);
        when(original.getBody())
                .thenReturn(
                        new java.io.ByteArrayInputStream("body".getBytes(StandardCharsets.UTF_8)));
        HttpHeaders headers = new HttpHeaders();
        when(original.getHeaders()).thenReturn(headers);
        when(original.getStatusCode()).thenReturn(HttpStatus.CREATED);
        when(original.getRawStatusCode()).thenReturn(201);
        when(original.getStatusText()).thenReturn("Created");
        BufferingClientHttpResponseWrapper wrapper =
                new BufferingClientHttpResponseWrapper(original);
        assertEquals("body", new String(wrapper.getBodyBytes(), StandardCharsets.UTF_8));
        assertEquals("body", new String(wrapper.getBodyBytes(), StandardCharsets.UTF_8));
        assertEquals("body", StreamUtils.copyToString(wrapper.getBody(), StandardCharsets.UTF_8));
        assertEquals(HttpStatus.CREATED, wrapper.getStatusCode());
        assertEquals(201, wrapper.getRawStatusCode());
        assertEquals("Created", wrapper.getStatusText());
        assertSame(headers, wrapper.getHeaders());
        wrapper.close();
        verify(original).close();
        verify(original).getBody();
        BufferingClientHttpResponseWrapper fresh =
                new BufferingClientHttpResponseWrapper(
                        new MockClientHttpResponse(new byte[] {1}, HttpStatus.OK));
        assertEquals(1, fresh.getBody().read());
        assertEquals(1, fresh.getBody().read());
    }

    /**
     * JSON、二进制及缺省媒体类型均保留可读正文，远程异常映射为框架错误码。
     *
     * @throws Exception 请求处理失败时抛出
     */
    @Test
    public void handlesLoggingMediaTypesAndTransportFailure() throws Exception {
        RestTemplateLoggingInterceptor interceptor =
                new RestTemplateLoggingInterceptor(
                        new SoloFrameworkWebRemoteProperties.RequestLoggingProperties());
        for (MediaType requestType :
                new MediaType[] {
                    null, MediaType.APPLICATION_JSON, MediaType.APPLICATION_OCTET_STREAM
                }) {
            for (MediaType responseType :
                    new MediaType[] {
                        null, MediaType.APPLICATION_JSON, MediaType.APPLICATION_OCTET_STREAM
                    }) {
                MockClientHttpRequest request =
                        new MockClientHttpRequest(
                                HttpMethod.POST, URI.create("http://127.0.0.1/test"));
                request.getHeaders().setContentType(requestType);
                MockClientHttpResponse response =
                        new MockClientHttpResponse(
                                "{}".getBytes(StandardCharsets.UTF_8), HttpStatus.OK);
                response.getHeaders().setContentType(responseType);
                ClientHttpResponse result =
                        interceptor.intercept(
                                request,
                                "{}".getBytes(StandardCharsets.UTF_8),
                                (req, body) -> response);
                assertEquals(
                        "{}", StreamUtils.copyToString(result.getBody(), StandardCharsets.UTF_8));
            }
        }
        MockClientHttpRequest request =
                new MockClientHttpRequest(HttpMethod.GET, URI.create("http://127.0.0.1/test"));
        IErrorException failure =
                assertThrows(
                        IErrorException.class,
                        () ->
                                interceptor.intercept(
                                        request,
                                        new byte[0],
                                        (req, body) -> {
                                            throw new IOException("测试传输失败");
                                        }));
        assertEquals(-7, failure.getErrorCode());
        assertTrue(failure.getCause() instanceof IOException);
        new RestTemplateTraceIdInterceptor()
                .intercept(
                        request,
                        new byte[0],
                        (req, body) -> {
                            assertNotNull(
                                    UUID.fromString(
                                            req.getHeaders()
                                                    .getFirst(
                                                            SoloFrameworkRequestHeaderConstant
                                                                    .X_REQUEST_ID)));
                            return new MockClientHttpResponse(new byte[0], HttpStatus.OK);
                        });
    }

    /**
     * 配置生成的 OkHttp 与 Apache 客户端均通过本机 HTTP 服务验证拦截器和正文。
     *
     * @throws Exception 服务创建或客户端关闭失败时抛出
     */
    @Test
    public void callsLocalServerWithBothConfiguredClients() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> trace = new AtomicReference<>();
        AtomicReference<String> custom = new AtomicReference<>();
        server.createContext(
                "/echo",
                exchange -> {
                    trace.set(
                            exchange.getRequestHeaders()
                                    .getFirst(SoloFrameworkRequestHeaderConstant.X_REQUEST_ID));
                    custom.set(exchange.getRequestHeaders().getFirst("X-Test"));
                    byte[] bytes = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, bytes.length);
                    try (java.io.OutputStream output = exchange.getResponseBody()) {
                        output.write(bytes);
                    }
                });
        server.start();
        SoloFrameworkWebRemoteAutoConfiguration auto =
                new SoloFrameworkWebRemoteAutoConfiguration();
        SoloFrameworkWebRemoteProperties properties = new SoloFrameworkWebRemoteProperties();
        auto.setWebRemoteProperties(properties);
        ObjectProvider<ConnectionPool> okProvider = mock(ObjectProvider.class);
        ConnectionPool okPool = auto.okHttpConnectionPool();
        when(okProvider.getIfAvailable()).thenReturn(okPool);
        OkHttpClient ok = auto.okHttpClient(okProvider);
        ObjectProvider<PoolingHttpClientConnectionManager> apacheProvider =
                mock(ObjectProvider.class);
        PoolingHttpClientConnectionManager apachePool = auto.poolingHttpClientConnectionManager();
        when(apacheProvider.getIfAvailable()).thenReturn(apachePool);
        try (CloseableHttpClient apache = auto.httpClient(apacheProvider)) {
            List<ClientHttpRequestFactory> factories =
                    Arrays.asList(
                            auto.okHttp3ClientHttpRequestFactory(ok),
                            auto.httpComponentsClientHttpRequestFactory(apache));
            ObjectProvider<List<ClientHttpRequestInterceptor>> interceptors =
                    mock(ObjectProvider.class);
            when(interceptors.getIfAvailable())
                    .thenReturn(
                            Collections.singletonList(
                                    (req, body, execution) -> {
                                        req.getHeaders().set("X-Test", "custom");
                                        return execution.execute(req, body);
                                    }));
            for (ClientHttpRequestFactory factory : factories) {
                RestTemplate template = auto.restTemplate(factory, interceptors);
                SoloFrameworkTraceIdContextHolder.setTraceId("outgoing-trace");
                assertEquals(
                        "{\"ok\":true}",
                        template.getForObject(
                                "http://127.0.0.1:" + server.getAddress().getPort() + "/echo",
                                String.class));
                assertEquals("outgoing-trace", trace.get());
                assertEquals("custom", custom.get());
            }

            // 关闭可选功能后保留调用方拦截器的空配置语义。
            properties.setEnableRequestLogging(false);
            properties.setEnableTraceIdPropagation(false);
            when(interceptors.getIfAvailable()).thenReturn(null);
            assertTrue(
                    auto.restTemplate(factories.get(0), interceptors).getInterceptors().isEmpty());
            when(interceptors.getIfAvailable()).thenReturn(Collections.emptyList());
            assertTrue(
                    auto.restTemplate(factories.get(0), interceptors).getInterceptors().isEmpty());
            when(okProvider.getIfAvailable()).thenReturn(null);
            OkHttpClient defaults = auto.okHttpClient(okProvider);
            defaults.connectionPool().evictAll();
            defaults.dispatcher().executorService().shutdownNow();
            when(apacheProvider.getIfAvailable()).thenReturn(null);
            auto.httpClient(apacheProvider).close();
        } finally {
            server.stop(0);
            apachePool.close();
            okPool.evictAll();
            ok.dispatcher().executorService().shutdownNow();
        }
    }

}
