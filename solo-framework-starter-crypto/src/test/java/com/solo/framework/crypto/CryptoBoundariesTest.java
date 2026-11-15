package com.solo.framework.crypto;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.crypto.annotation.*;
import com.solo.framework.crypto.configuration.CryptoAutoConfiguration;
import com.solo.framework.crypto.spi.*;
import com.solo.framework.crypto.web.*;
import com.solo.framework.web.exception.IErrorException;
import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAKey;
import java.util.*;
import java.util.concurrent.*;
import org.junit.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.http.converter.*;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.async.*;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.mvc.method.annotation.*;

/**
 * 验证加解密输入边界、响应类型准入、默认装配及 RSA 失败处理。
 */
public class CryptoBoundariesTest {

    /**
     * 信封字段类型、空密文、解密后大小及处理器失败均映射为固定解密错误。
     *
     * @throws Exception 正常消息读取失败时抛出
     */
    @Test
    public void checksEnvelopeAndPlaintextBoundaries() throws Exception {
        HttpCryptoProvider provider = mock(HttpCryptoProvider.class);
        HttpCryptoAdvice advice = new HttpCryptoAdvice(provider, 64);
        assertThrows(IllegalArgumentException.class, () -> new HttpCryptoAdvice(provider, 0));
        for (String input :
                new String[] {
                    "null",
                    "{}",
                    "{\"encryptData\":42}",
                    "{\"encryptData\":\"\"}",
                    "{\"encryptData\":\"  \"}"
                }) {
            assertEquals(
                    -5,
                    assertThrows(IErrorException.class, () -> read(advice, input)).getErrorCode());
        }
        for (byte[] plaintext : new byte[][] {null, new byte[65]}) {
            when(provider.decrypt(anyString(), any())).thenReturn(plaintext);
            assertThrows(IErrorException.class, () -> read(advice, "{\"encryptData\":\"value\"}"));
        }
        when(provider.decrypt(anyString(), any()))
                .thenReturn("{}".getBytes(StandardCharsets.UTF_8));
        HttpInputMessage result = read(advice, "{\"encryptData\":\"value\"}");
        assertEquals(2, result.getHeaders().getContentLength());
        assertEquals(MediaType.APPLICATION_JSON, result.getHeaders().getContentType());
        assertEquals('{', result.getBody().read());
        assertEquals(Ordered.HIGHEST_PRECEDENCE, advice.getOrder());
    }

    /**
     * 空密文响应及处理器异常均失败，类型和构造器参数的注解判定一致。
     *
     * @throws Exception 方法元信息解析失败时抛出
     */
    @Test
    public void checksEncryptionOutputAndTypeAnnotations() throws Exception {
        HttpCryptoProvider provider = mock(HttpCryptoProvider.class);
        HttpCryptoAdvice advice = new HttpCryptoAdvice(provider);
        for (String ciphertext : new String[] {null, ""}) {
            when(provider.encrypt(any(), any())).thenReturn(ciphertext);
            assertEquals(
                    -1,
                    assertThrows(
                                    IErrorException.class,
                                    () ->
                                            advice.beforeBodyWrite(
                                                    "data",
                                                    null,
                                                    MediaType.APPLICATION_JSON,
                                                    StringHttpMessageConverter.class,
                                                    new org.springframework.http.server
                                                            .ServletServerHttpRequest(
                                                            new MockHttpServletRequest()),
                                                    new org.springframework.http.server
                                                            .ServletServerHttpResponse(
                                                            new MockHttpServletResponse())))
                            .getErrorCode());
        }
        MethodParameter plain = new MethodParameter(Endpoints.class.getMethod("plain"), -1);
        MethodParameter constructor = new MethodParameter(Endpoints.class.getConstructor(), -1);
        MethodParameter encrypted =
                new MethodParameter(Encrypted.class.getMethod("plain"), -1)
                        .withContainingClass(Encrypted.class);
        MethodParameter decrypted =
                new MethodParameter(Decrypted.class.getMethod("plain"), -1)
                        .withContainingClass(Decrypted.class);
        assertFalse(advice.supports(plain, StringHttpMessageConverter.class));
        assertFalse(advice.supports(constructor, StringHttpMessageConverter.class));
        assertFalse(advice.supports(constructor, String.class, StringHttpMessageConverter.class));
        assertTrue(advice.supports(encrypted, StringHttpMessageConverter.class));
        assertTrue(advice.supports(decrypted, String.class, StringHttpMessageConverter.class));
    }

    /**
     * 每种异步包装可展开，未声明类型和所有流类型在进入业务前拒绝。
     *
     * @throws Exception 处理器方法解析失败时抛出
     */
    @Test
    public void checksEveryResponseWrapperAndStreamType() throws Exception {
        CryptoEndpointInterceptor guard = new CryptoEndpointInterceptor();
        assertTrue(
                guard.preHandle(
                        new MockHttpServletRequest(), new MockHttpServletResponse(), new Object()));
        for (String name :
                new String[] {
                    "plain", "decrypt", "entity", "callable", "deferred", "stage", "async"
                }) {
            assertTrue(
                    guard.preHandle(
                            new MockHttpServletRequest(),
                            new MockHttpServletResponse(),
                            handler(Endpoints.class, name)));
        }
        for (String name :
                new String[] {
                    "object",
                    "empty",
                    "resource",
                    "input",
                    "reader",
                    "stream",
                    "emitter",
                    "raw",
                    "recursive"
                }) {
            assertEquals(
                    -5,
                    assertThrows(
                                    IErrorException.class,
                                    () ->
                                            guard.preHandle(
                                                    new MockHttpServletRequest(),
                                                    new MockHttpServletResponse(),
                                                    handler(Endpoints.class, name)))
                            .getErrorCode());
        }
        assertTrue(
                guard.preHandle(
                        new MockHttpServletRequest(),
                        new MockHttpServletResponse(),
                        handler(Encrypted.class, "plain")));
        assertTrue(
                guard.preHandle(
                        new MockHttpServletRequest(),
                        new MockHttpServletResponse(),
                        handler(Decrypted.class, "plain")));
    }

    /**
     * 自动配置注册的处理器守卫使用延迟提供者的当前状态。
     *
     * @throws Exception 处理器方法解析失败时抛出
     */
    @Test
    public void registersProviderAwareGuard() throws Exception {
        ObjectProvider<HttpCryptoProvider> providers = mock(ObjectProvider.class);
        CryptoAutoConfiguration config = new CryptoAutoConfiguration(providers);
        InterceptorRegistry registry = new InterceptorRegistry();
        config.addInterceptors(registry);
        List<HandlerInterceptor> interceptors =
                ReflectionTestUtils.invokeMethod(registry, "getInterceptors");
        HandlerInterceptor guard = interceptors.get(0);
        HandlerMethod method = handler(Encrypted.class, "plain");
        assertThrows(
                IErrorException.class,
                () ->
                        guard.preHandle(
                                new MockHttpServletRequest(),
                                new MockHttpServletResponse(),
                                method));
        when(providers.getIfAvailable()).thenReturn(mock(HttpCryptoProvider.class));
        assertTrue(
                guard.preHandle(
                        new MockHttpServletRequest(), new MockHttpServletResponse(), method));
    }

    /**
     * RSA 拒绝空块、残缺块、无效模数及缺少公钥，失败消息不包含底层原因。
     *
     * @throws Exception 临时密钥生成失败时抛出
     */
    @Test
    public void rejectsInvalidRsaKeysAndBlockLengths() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        KeyPair pair = generator.generateKeyPair();
        RsaHttpCryptoProvider provider =
                new RsaHttpCryptoProvider(headers -> pair.getPrivate(), headers -> null);
        assertEquals(
                "RSA 解密失败",
                assertThrows(
                                IllegalArgumentException.class,
                                () -> provider.decrypt("", new HttpHeaders()))
                        .getMessage());
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        provider.decrypt(
                                Base64.getEncoder().encodeToString(new byte[1]),
                                new HttpHeaders()));
        assertEquals(
                "RSA 加密失败",
                assertThrows(
                                IllegalArgumentException.class,
                                () -> provider.encrypt(new byte[0], new HttpHeaders()))
                        .getMessage());
        PublicKey tiny = mock(PublicKey.class, withSettings().extraInterfaces(RSAKey.class));
        when(((RSAKey) tiny).getModulus()).thenReturn(BigInteger.ONE);
        RsaHttpCryptoProvider invalid =
                new RsaHttpCryptoProvider(headers -> pair.getPrivate(), headers -> tiny);
        assertThrows(
                IllegalArgumentException.class,
                () -> invalid.encrypt(new byte[0], new HttpHeaders()));
    }

    /**
     * 从密文文本创建标准输入消息。
     *
     * @param advice 消息处理器
     * @param input 信封文本
     * @return 解密后的消息
     * @throws Exception 处理失败时抛出
     */
    private HttpInputMessage read(HttpCryptoAdvice advice, String input) throws Exception {
        return advice.beforeBodyRead(
                new MockHttpInputMessage(input.getBytes(StandardCharsets.UTF_8)),
                null,
                null,
                StringHttpMessageConverter.class);
    }

    /**
     * 创建指定方法的 MVC 元信息。
     *
     * @param type 控制器类型
     * @param method 方法名称
     * @return 控制器方法
     * @throws Exception 实例化或方法查询失败时抛出
     */
    private HandlerMethod handler(Class<?> type, String method) throws Exception {
        return new HandlerMethod(
                type.getDeclaredConstructor().newInstance(), type.getMethod(method));
    }

    /**
     * 声明响应类型的端点集合，返回值只用于类型检查。
     */
    public static class Endpoints {

        /**
         * 普通接口保持原响应类型。
         *
         * @return 空测试数据
         */
        public String plain() {
            return null;
        }

        /**
         * 仅解密接口允许原有流响应。
         *
         * @return 空测试数据
         */
        @DecryptRequest
        public InputStream decrypt() {
            return null;
        }

        /**
         * 声明 HttpEntity 包装。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public HttpEntity<String> entity() {
            return null;
        }

        /**
         * 声明 Callable 包装。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public Callable<String> callable() {
            return null;
        }

        /**
         * 声明延迟响应包装。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public DeferredResult<String> deferred() {
            return null;
        }

        /**
         * 声明完成阶段包装。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public CompletionStage<String> stage() {
            return null;
        }

        /**
         * 声明 Web 异步包装。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public WebAsyncTask<String> async() {
            return null;
        }

        /**
         * 自引用类型变量无法展开为确定 JSON 类型。
         *
         * @param <T> 自引用异步结果
         * @return 空测试数据
         */
        @EncryptResponse
        public <T extends Callable<T>> T recursive() {
            return null;
        }

        /**
         * 声明不确定的 Object 类型。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public Object object() {
            return null;
        }

        /**
         * 声明无响应正文。
         */
        @EncryptResponse
        public void empty() {}

        /**
         * 声明资源响应。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public Resource resource() {
            return null;
        }

        /**
         * 声明输入流响应。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public InputStream input() {
            return null;
        }

        /**
         * 声明字符流响应。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public Reader reader() {
            return null;
        }

        /**
         * 声明流式正文响应。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public StreamingResponseBody stream() {
            return null;
        }

        /**
         * 声明事件流响应。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public ResponseBodyEmitter emitter() {
            return null;
        }

        /**
         * 声明缺少泛型的包装。
         *
         * @return 空测试数据
         */
        @EncryptResponse
        public Callable raw() {
            return null;
        }

    }

    /**
     * 通过类型标记启用响应加密。
     */
    @EncryptResponse
    public static class Encrypted extends Endpoints {

    }

    /**
     * 通过类型标记启用请求解密。
     */
    @DecryptRequest
    public static class Decrypted extends Endpoints {

    }

}
