package com.solo.framework.crypto.web;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.solo.framework.crypto.annotation.DecryptRequest;
import com.solo.framework.crypto.annotation.EncryptResponse;
import com.solo.framework.crypto.spi.HttpCryptoProvider;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.serializer.SensitiveFormatFilter;
import java.io.*;
import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.*;
import org.springframework.http.converter.*;
import org.springframework.http.server.*;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.*;

/**
 * 对显式标注的接口在消息转换前解密请求、在写出前加密响应。
 */
@RestControllerAdvice
public class HttpCryptoAdvice extends RequestBodyAdviceAdapter
        implements ResponseBodyAdvice<Object>, Ordered {

    private final int maxRequestBytes;
    private final HttpCryptoProvider provider;

    /**
     * 创建 HTTP 加解密入口。
     *
     * @param provider 应用提供的协议处理器
     */
    public HttpCryptoAdvice(HttpCryptoProvider provider) {
        this(provider, 1024 * 1024);
    }

    /**
     * 使用指定请求大小上限创建 HTTP 加解密入口。
     *
     * @param provider 应用协议处理器
     * @param maxRequestBytes 密文及解密正文的字节上限
     */
    public HttpCryptoAdvice(HttpCryptoProvider provider, int maxRequestBytes) {
        // 在装配时拒绝无效上限，避免请求到达后才发现配置错误。
        if (maxRequestBytes <= 0) {
            throw new IllegalArgumentException("请求大小上限必须大于零");
        }

        // 每个适配器实例固定使用同一处理器和读取限制。
        this.maxRequestBytes = maxRequestBytes;
        this.provider = provider;
    }

    /**
     * 根据接口标记和当前配置判断是否适用消息处理。
     *
     * @param parameter 方法或请求参数
     * @param type 目标类型
     * @param converter 当前方法使用的 converter
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean supports(
            MethodParameter parameter,
            Type type,
            Class<? extends HttpMessageConverter<?>> converter) {
        return annotated(parameter, DecryptRequest.class);
    }

    /**
     * 在消息转换前解析密文信封并替换请求正文。
     *
     * @param input 当前方法使用的 input
     * @param parameter 方法或请求参数
     * @param type 目标类型
     * @param converter 当前方法使用的 converter
     * @return 正文及长度头均已替换的输入消息
     * @throws IOException 处理失败时继续向调用方传递
     */
    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage input,
            MethodParameter parameter,
            Type type,
            Class<? extends HttpMessageConverter<?>> converter)
            throws IOException {
        try {
            // 限制读取量，信封中仅接受字符串密文。
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            InputStream encryptedInput = input.getBody();
            int count;
            while ((count = encryptedInput.read(buffer)) != -1) {
                if (count > maxRequestBytes - bytes.size()) {
                    throw new IllegalArgumentException();
                }
                bytes.write(buffer, 0, count);
            }
            JSONObject envelope =
                    JSON.parseObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            Object value = envelope == null ? null : envelope.get("encryptData");
            if (! (value instanceof String) || ((String) value).trim().isEmpty()) {
                throw new IllegalArgumentException();
            }
            byte[] plaintext = provider.decrypt((String) value, input.getHeaders());
            if (plaintext == null || plaintext.length > maxRequestBytes) {
                throw new IllegalArgumentException();
            }

            // 替换正文后同步长度，保留原请求头副本。
            HttpHeaders headers = new HttpHeaders();
            headers.putAll(input.getHeaders());
            headers.setContentLength(plaintext.length);
            headers.setContentType(MediaType.APPLICATION_JSON);
            ByteArrayInputStream body = new ByteArrayInputStream(plaintext);
            return new HttpInputMessage() {

                /**
                 * 返回解密正文对应的内存输入流。
                 *
                 * @return 当前正文的输入流
                 */
                public InputStream getBody() {
                    return body;
                }
                /**
                 * 返回与解密正文长度一致的请求头副本。
                 *
                 * @return HTTP 头信息
                 */
                public HttpHeaders getHeaders() {
                    return headers;
                }

            };
        } catch (Exception e) {
            // 应用或算法异常可能带有敏感内容，向上游仅报告固定错误。
            throw new IErrorException(-5, "请求解密失败");
        }
    }

    /**
     * 根据接口标记和当前配置判断是否适用消息处理。
     *
     * @param parameter 方法或请求参数
     * @param converter 当前方法使用的 converter
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean supports(
            MethodParameter parameter, Class<? extends HttpMessageConverter<?>> converter) {
        return annotated(parameter, EncryptResponse.class);
    }

    /**
     * 将业务对象的 JSON 加密后写入与当前转换器匹配的信封。
     *
     * @param body 当前请求或响应正文
     * @param parameter 方法或请求参数
     * @param mediaType 当前方法使用的 mediaType
     * @param converter 当前方法使用的 converter
     * @param request 当前请求
     * @param response 当前响应
     * @return 当前转换器可以写出的加密信封对象
     */
    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter parameter,
            MediaType mediaType,
            Class<? extends HttpMessageConverter<?>> converter,
            ServerHttpRequest request,
            ServerHttpResponse response) {
        try {
            String ciphertext =
                    provider.encrypt(
                            JSON.toJSONBytes(body, new SensitiveFormatFilter()),
                            request.getHeaders());
            if (ciphertext == null || ciphertext.isEmpty()) {
                throw new IllegalArgumentException();
            }
            Object envelope = Collections.singletonMap("encryptData", ciphertext);
            response.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            if (ByteArrayHttpMessageConverter.class.isAssignableFrom(converter)) {
                return JSON.toJSONBytes(envelope);
            }

            // 字符串转换器需要直接输出 JSON 文本。
            return StringHttpMessageConverter.class.isAssignableFrom(converter)
                    ? JSON.toJSONString(envelope)
                    : envelope;
        } catch (Exception e) {
            throw new IErrorException(-1, "响应加密失败");
        }
    }

    /**
     * 按方法和类型解析加解密标记。
     *
     * @param parameter 目标方法信息
     * @param annotation 注解类型
     * @return 是否启用该能力
     */
    private boolean annotated(MethodParameter parameter, Class<? extends Annotation> annotation) {
        return parameter.getMethod() != null
                        && AnnotatedElementUtils.hasAnnotation(parameter.getMethod(), annotation)
                || AnnotatedElementUtils.hasAnnotation(parameter.getContainingClass(), annotation);
    }

    /**
     * 声明当前组件参与 Spring 排序时的执行优先级。
     *
     * @return Spring 排序使用的优先级数值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

}
