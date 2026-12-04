package com.solo.framework.crypto;

import static org.junit.Assert.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.support.spring.http.converter.FastJsonHttpMessageConverter;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.crypto.annotation.*;
import com.solo.framework.crypto.configuration.CryptoAutoConfiguration;
import com.solo.framework.crypto.spi.*;
import com.solo.framework.crypto.web.HttpCryptoAdvice;
import com.solo.framework.web.configuration.web.request.SoloFrameworkWebRequestLoggingAutoConfiguration;
import com.solo.framework.web.filter.HttpRequestLoggingFilter;
import com.solo.framework.web.handle.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.*;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 验证真实 RSA 分段、MVC 自动加解密和模块条件装配。
 */
public class HttpCryptoTest {

    /**
     * 超过单块长度的正文可以往返，非法密文使用固定失败消息。
     *
     * @throws Exception 密钥生成或测试调用失败时抛出
     */
    @Test
    public void supportsRsaMultiBlockAndRejectsInvalidCiphertext() throws Exception {
        // 使用临时测试密钥，所有内容仅在内存中处理。
        HttpCryptoProvider provider = provider();
        byte[] data = new byte[700];
        Arrays.fill(data, (byte) 'x');
        String encrypted = provider.encrypt(data, new HttpHeaders());

        // 验证多块和空数据边界。
        assertArrayEquals(data, provider.decrypt(encrypted, new HttpHeaders()));
        assertArrayEquals(
                new byte[0],
                provider.decrypt(
                        provider.encrypt(new byte[0], new HttpHeaders()), new HttpHeaders()));

        try {
            provider.decrypt("invalid", new HttpHeaders());
            fail("应拒绝无效密文");
        } catch (IllegalArgumentException expected) {
            assertEquals("RSA 解密失败", expected.getMessage());
            assertNull(expected.getCause());
        }
    }

    /**
     * 从实际 MVC 入口解密 JSON，返回加密信封并排除明文日志。
     *
     * @throws Exception 密钥或 MVC 调用失败时抛出
     */
    @Test
    public void encryptsAndDecryptsAtMvcBoundary() throws Exception {
        HttpCryptoProvider provider = provider();
        FastJsonHttpMessageConverter converter = new FastJsonHttpMessageConverter();
        converter.setSupportedMediaTypes(Collections.singletonList(MediaType.APPLICATION_JSON));
        SoloFrameworkWebRequestLoggingProperties properties =
                new SoloFrameworkWebRequestLoggingProperties();
        HttpBodyLoggingAdvice logging = new HttpBodyLoggingAdvice(properties);
        HandlerInterceptor start =
                new SoloFrameworkWebRequestLoggingAutoConfiguration()
                        .httpRequestLoggingStartInterceptor().getInterceptor();
        MockMvc mvc =
                MockMvcBuilders.standaloneSetup(new Endpoint(), new ClassEndpoint())
                        .setControllerAdvice(logging, new HttpCryptoAdvice(provider))
                        .addFilters(new HttpRequestLoggingFilter(properties))
                        .addInterceptors(start)
                        .setMessageConverters(converter)
                        .build();
        Logger logger = (Logger) LoggerFactory.getLogger(HttpRequestLoggingFilter.class);
        ListAppender<ILoggingEvent> records = new ListAppender<>();
        records.start();
        logger.addAppender(records);

        try {
            // 构造来源协议的 encryptData 请求信封。
            String body = "{\"value\":\"example-private\"}";
            String input =
                    JSON.toJSONString(
                            Collections.singletonMap(
                                    "encryptData",
                                    provider.encrypt(
                                            body.getBytes(StandardCharsets.UTF_8),
                                            new HttpHeaders())));
            MvcResult result =
                    mvc.perform(
                                    post("/crypto")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(input))
                            .andReturn();
            String output = result.getResponse().getContentAsString();

            // 验证最终信封解密后仍是原始业务对象，明文未进入日志。
            String decoded =
                    new String(
                            provider.decrypt(
                                    JSON.parseObject(output).getString("encryptData"),
                                    new HttpHeaders()),
                            StandardCharsets.UTF_8);
            assertEquals("example-private", JSON.parseObject(decoded).getString("value"));
            assertFalse(output.contains("example-private"));
            assertTrue(records.list.isEmpty());
            String classResponse =
                    mvc.perform(
                                    post("/class-crypto")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(input))
                            .andReturn()
                            .getResponse()
                            .getContentAsString();
            assertEquals(
                    "example-private",
                    JSON.parseObject(
                                    new String(
                                            provider.decrypt(
                                                    JSON.parseObject(classResponse)
                                                            .getString("encryptData"),
                                                    new HttpHeaders()),
                                            StandardCharsets.UTF_8))
                            .getString("value"));
            assertTrue(records.list.isEmpty());

            // 未标注的接口维持原始消息转换结果。
            assertTrue(
                    mvc.perform(
                                    post("/plain")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(body))
                            .andReturn()
                            .getResponse()
                            .getContentAsString()
                            .contains("example-private"));
            assertEquals(
                    400,
                    mvc.perform(
                                    post("/crypto")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content("{}"))
                            .andReturn()
                            .getResponse()
                            .getStatus());
        } finally {
            logger.detachAppender(records);
            records.stop();
        }
    }

    /**
     * 字符串转换器可写出响应信封，模块仅在处理器存在时装配。
     *
     * @throws Exception 测试调用失败时抛出
     */
    @Test
    public void supportsStringResponsesAndConditionalAssembly() throws Exception {
        HttpCryptoProvider provider = provider();
        MockMvc mvc =
                MockMvcBuilders.standaloneSetup(new Endpoint())
                        .setControllerAdvice(new HttpCryptoAdvice(provider))
                        .setMessageConverters(
                                new StringHttpMessageConverter(StandardCharsets.UTF_8))
                        .build();
        String output = mvc.perform(get("/text")).andReturn().getResponse().getContentAsString();
        assertEquals(
                "\"example\"",
                new String(
                        provider.decrypt(
                                JSON.parseObject(output).getString("encryptData"),
                                new HttpHeaders()),
                        StandardCharsets.UTF_8));

        // 检查缺少处理器及提供处理器两种装配条件。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext(CryptoAutoConfiguration.class)) {
            assertTrue(context.getBeansOfType(HttpCryptoAdvice.class).isEmpty());
        }

        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.registerBean(HttpCryptoProvider.class, () -> provider);
            context.register(CryptoAutoConfiguration.class);
            context.refresh();
            assertNotNull(context.getBean(HttpCryptoAdvice.class));
        }
    }

    /**
     * 加密响应遵守组合注解排除统一包装，超限请求在算法调用前拒绝。
     *
     * @throws Exception 测试调用失败时抛出
     */
    @Test
    public void respectsResponsePackagingAndReadLimit() throws Exception {
        HttpCryptoProvider provider = provider();
        FastJsonHttpMessageConverter converter = new FastJsonHttpMessageConverter();
        converter.setSupportedMediaTypes(Collections.singletonList(MediaType.APPLICATION_JSON));
        ApiResponseAdvice api = new ApiResponseAdvice();
        api.setSoloFrameworkWebResponseProperties(
                new com.solo.framework.core.properties.web.response
                        .SoloFrameworkWebResponseProperties());
        MockMvc mvc =
                MockMvcBuilders.standaloneSetup(new Endpoint())
                        .setControllerAdvice(api, new HttpCryptoAdvice(provider))
                        .setMessageConverters(converter)
                        .build();

        // 即使统一响应 Advice 同时启用，加密响应仍为声明的信封。
        String output = mvc.perform(get("/text")).andReturn().getResponse().getContentAsString();
        assertNotNull(JSON.parseObject(output).getString("encryptData"));
        assertFalse(JSON.parseObject(output).containsKey("code"));

        // 超限输入不进入应用密钥或算法解析。
        HttpCryptoProvider mock = org.mockito.Mockito.mock(HttpCryptoProvider.class);
        HttpCryptoAdvice advice = new HttpCryptoAdvice(mock);
        org.springframework.mock.http.MockHttpInputMessage input =
                new org.springframework.mock.http.MockHttpInputMessage(new byte[1024 * 1024 + 1]);

        try {
            advice.beforeBodyRead(input, null, null, FastJsonHttpMessageConverter.class);
            fail("应拒绝超限请求");
        } catch (com.solo.framework.web.exception.IErrorException expected) {
            assertEquals(-5, expected.getErrorCode());
            assertNull(expected.getCause());
        }

        org.mockito.Mockito.verifyNoInteractions(mock);
    }

    /**
     * 模块关闭或应用提供自定义入口时遵守配置。
     */
    @Test
    public void respectsModuleSwitchAndCustomAdvice() {
        // 关闭开关优先于默认装配。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(
                            new org.springframework.core.env.MapPropertySource(
                                    "test",
                                    Collections.singletonMap(
                                            "solo.framework.crypto.enabled", "false")));
            context.registerBean(
                    HttpCryptoProvider.class,
                    () -> org.mockito.Mockito.mock(HttpCryptoProvider.class));
            context.register(CryptoAutoConfiguration.class);
            context.refresh();
            assertTrue(context.getBeansOfType(HttpCryptoAdvice.class).isEmpty());
        }

        // 自定义入口保持原实例。
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext()) {
            HttpCryptoProvider provider = org.mockito.Mockito.mock(HttpCryptoProvider.class);
            HttpCryptoAdvice custom = new HttpCryptoAdvice(provider);
            context.registerBean(HttpCryptoProvider.class, () -> provider);
            context.registerBean(HttpCryptoAdvice.class, () -> custom);
            context.register(CryptoAutoConfiguration.class);
            context.refresh();
            assertSame(custom, context.getBean(HttpCryptoAdvice.class));
        }
    }

    /**
     * 字节响应使用匹配转换器输出信封，流式接口在业务调用前拒绝。
     *
     * @throws Exception MVC 调用失败时抛出
     */
    @Test
    public void handlesBinaryConverterAndRejectsStreams() throws Exception {
        HttpCryptoProvider provider = provider();
        Endpoint endpoint = new Endpoint();
        MockMvc mvc =
                MockMvcBuilders.standaloneSetup(endpoint)
                        .addInterceptors(
                                new com.solo.framework.crypto.web.CryptoEndpointInterceptor())
                        .setControllerAdvice(new HttpCryptoAdvice(provider))
                        .setMessageConverters(
                                new org.springframework.http.converter
                                        .ByteArrayHttpMessageConverter(),
                                new StringHttpMessageConverter())
                        .build();
        MvcResult result = mvc.perform(get("/bytes")).andReturn();
        byte[] output = result.getResponse().getContentAsByteArray();
        String encrypted =
                JSON.parseObject(new String(output, StandardCharsets.UTF_8))
                        .getString("encryptData");
        assertEquals(
                JSON.toJSONString(new byte[] {1, 2, 3}),
                new String(provider.decrypt(encrypted, new HttpHeaders()), StandardCharsets.UTF_8));
        assertEquals(output.length, result.getResponse().getContentLength());
        assertEquals(400, mvc.perform(get("/stream")).andReturn().getResponse().getStatus());
        assertFalse(endpoint.streamCalled);

        // 自引用异步返回类型也在业务入口拒绝，避免类型解析无限循环。
        assertEquals(400, mvc.perform(get("/recursive")).andReturn().getResponse().getStatus());
    }

    /**
     * 缺少处理器时已标注接口在业务前拒绝，正文异常日志不携带明文。
     *
     * @throws Exception 测试方法解析失败时抛出
     */
    @Test
    public void failsClosedAndProtectsExceptionLogs() throws Exception {
        org.springframework.mock.web.MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest();
        org.springframework.mock.web.MockHttpServletResponse response =
                new org.springframework.mock.web.MockHttpServletResponse();
        org.springframework.web.method.HandlerMethod handler =
                new org.springframework.web.method.HandlerMethod(
                        new Endpoint(), Endpoint.class.getMethod("crypto", Map.class));
        com.solo.framework.crypto.web.CryptoEndpointInterceptor guard =
                new com.solo.framework.crypto.web.CryptoEndpointInterceptor(() -> false);

        // 缺少处理器也会标记受保护正文，随后返回固定配置错误。
        try {
            guard.preHandle(request, response, handler);
            fail("应拒绝未配置处理器的加密接口");
        } catch (com.solo.framework.web.exception.IErrorException expected) {
            assertEquals(-1, expected.getErrorCode());
        }

        Logger logger =
                (Logger) LoggerFactory.getLogger(com.solo.framework.common.util.LogUtil.class);
        ListAppender<ILoggingEvent> records = new ListAppender<>();
        records.start();
        logger.addAppender(records);
        org.springframework.web.context.request.RequestAttributes previous =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();

        try {
            // 模拟转换器把正文片段写入异常消息的失败分支。
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(request));
            new ErrorAdvice().record(new IllegalArgumentException("example-private"));
            assertEquals(1, records.list.size());
            assertFalse(records.list.get(0).getFormattedMessage().contains("example-private"));
            assertNull(records.list.get(0).getThrowableProxy());
        } finally {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    previous);
            logger.detachAppender(records);
            records.stop();
        }
    }

    /**
     * 解密正文的字段转换失败时，真实统一异常处理返回固定提示并隐藏错误日志中的正文。
     *
     * @throws Exception MVC 或密钥调用失败时抛出
     */
    @Test
    public void sanitizesMvcConversionFailure() throws Exception {
        com.solo.framework.core.properties.SoloFrameworkProperties previous =
                com.solo.framework.core.env.SoloFrameworkRuntimeInfo.INSTANCE
                        .getSoloFrameworkProperties();
        com.solo.framework.core.env.SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(
                new com.solo.framework.core.properties.SoloFrameworkProperties());
        HttpCryptoProvider provider = provider();
        ApiResponseAdvice api = new ApiResponseAdvice();
        api.setSoloFrameworkWebResponseProperties(
                new com.solo.framework.core.properties.web.response
                        .SoloFrameworkWebResponseProperties());
        FastJsonHttpMessageConverter converter = new FastJsonHttpMessageConverter();
        converter.setSupportedMediaTypes(Collections.singletonList(MediaType.APPLICATION_JSON));
        Logger logger =
                (Logger) LoggerFactory.getLogger(com.solo.framework.common.util.LogUtil.class);
        ListAppender<ILoggingEvent> records = new ListAppender<>();
        records.start();
        logger.addAppender(records);

        try {
            // 使用合法 JSON 中的错误字段类型触发实际转换失败。
            MockMvc mvc =
                    MockMvcBuilders.standaloneSetup(new ConversionEndpoint())
                            .addInterceptors(
                                    new com.solo.framework.crypto.web.CryptoEndpointInterceptor())
                            .setControllerAdvice(api, new HttpCryptoAdvice(provider))
                            .setMessageConverters(converter)
                            .build();
            String encrypted =
                    provider.encrypt(
                            "{\"count\":\"example-private\"}".getBytes(StandardCharsets.UTF_8),
                            new HttpHeaders());
            MvcResult result =
                    mvc.perform(
                                    post("/conversion")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(
                                                    JSON.toJSONString(
                                                            Collections.singletonMap(
                                                                    "encryptData", encrypted))))
                            .andReturn();
            String output =
                    new String(
                            result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);

            // 错误码沿用消息转换失败契约，正文不会出现在框架异常日志和响应中。
            assertEquals(-6, JSON.parseObject(output).getIntValue("code"));
            assertFalse(output.contains("example-private"));
            assertTrue(output.contains("请求正文无效"));
            assertFalse(records.list.isEmpty());
            for (ILoggingEvent event : records.list) {
                assertFalse(event.getFormattedMessage().contains("example-private"));
                assertNull(event.getThrowableProxy());
            }
        } finally {
            com.solo.framework.core.env.SoloFrameworkRuntimeInfo.INSTANCE
                    .setSoloFrameworkProperties(previous);
            logger.detachAppender(records);
            records.stop();
        }
    }

    /**
     * 创建临时 RSA 协议处理器。
     *
     * @return 内存密钥处理器
     * @throws Exception 密钥生成失败时抛出
     */
    private HttpCryptoProvider provider() throws Exception {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        return new RsaHttpCryptoProvider(headers -> pair.getPrivate(), headers -> pair.getPublic());
    }

    /**
     * 提供加密、普通及字符串响应三类测试接口。
     */
    @RestController
    public static class Endpoint {

        /**
         * 返回已解密的业务对象，交由响应加密入口处理。
         *
         * @param body 业务对象
         * @return 原对象
         */
        @PostMapping("/crypto")
        @DecryptRequest
        @EncryptResponse
        public Map<String, Object> crypto(@RequestBody Map<String, Object> body) {
            return body;
        }
        /**
         * 原样返回普通请求。
         *
         * @param body 请求对象
         * @return 原对象
         */
        @PostMapping("/plain")
        public Map<String, Object> plain(@RequestBody Map<String, Object> body) {
            return body;
        }
        /**
         * 返回用于验证字符串转换器的业务文本。
         *
         * @return 业务文本
         */
        @GetMapping("/text")
        @EncryptResponse
        public String text() {
            return "example";
        }

        private boolean streamCalled;

        /**
         * 返回预先设置长度的二进制响应。
         *
         * @return 字节响应
         */
        @GetMapping("/bytes")
        @EncryptResponse
        public ResponseEntity<byte[]> bytes() {
            return ResponseEntity.ok().contentLength(3).body(new byte[] {1, 2, 3});
        }

        /**
         * 提供应由前置拦截器拒绝的流式响应。
         *
         * @return 测试输出流回调
         */
        @GetMapping("/stream")
        @EncryptResponse
        public org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody
                stream() {
            streamCalled = true;
            return output -> output.write("private-example".getBytes(StandardCharsets.UTF_8));
        }

        /**
         * 提供无法声明最终 JSON 类型的递归包装接口。
         *
         * @return 自引用异步包装
         */
        @GetMapping("/recursive")
        @EncryptResponse
        public RecursiveResult recursive() {
            return null;
        }

        /**
         * 将协议错误映射为固定 HTTP 错误。
         *
         * @param error 协议异常
         * @return 固定错误信息
         */
        @ExceptionHandler(com.solo.framework.web.exception.IErrorException.class)
        @ResponseStatus(HttpStatus.BAD_REQUEST)
        public String failure(Exception error) {
            return "failed";
        }

    }
    /**
     * 验证类型级加解密标记的测试接口。
     */
    @RestController
    @DecryptRequest
    @EncryptResponse
    public static class ClassEndpoint {

        /**
         * 返回类型级标记解密后的业务对象。
         *
         * @param body 业务对象
         * @return 原业务对象
         */
        @PostMapping("/class-crypto")
        public Map<String, Object> value(@RequestBody Map<String, Object> body) {
            return body;
        }

    }
    /**
     * 暴露框架错误日志入口以验证受保护请求的异常处理。
     */
    public static class ErrorAdvice extends ApiResponseAdvice {

        /**
         * 触发实际错误日志处理。
         *
         * @param error 包含合成正文标记的异常
         */
        public void record(Throwable error) {
            printExceptionLog(error);
        }

    }
    /**
     * 提供可触发字段类型转换失败的请求模型。
     */
    public static class NumericBody {

        /**
         * 需要由转换器读取的数值。
         */
        public Integer count;

    }

    /**
     * 使用框架统一异常处理的解密接口。
     */
    @RestController
    public static class ConversionEndpoint {

        /**
         * 返回正确转换的数值对象。
         *
         * @param body 已解密并转换的输入
         * @return 原对象
         */
        @PostMapping("/conversion")
        @DecryptRequest
        public NumericBody convert(@RequestBody NumericBody body) {
            return body;
        }

    }
    /**
     * 用于检查异步返回类型循环保护的模型。
     */
    public static class RecursiveResult implements java.util.concurrent.Callable<RecursiveResult> {

        /**
         * 返回空结果作为模型桩。
         *
         * @return 空结果
         */
        @Override
        public RecursiveResult call() {
            return null;
        }

    }

}
