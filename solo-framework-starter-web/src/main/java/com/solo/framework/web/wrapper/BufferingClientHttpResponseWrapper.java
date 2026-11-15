package com.solo.framework.web.wrapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.StreamUtils;

/**
 * 响应包装类，用于缓存响应体，允许多次读取。
 */
public class BufferingClientHttpResponseWrapper implements ClientHttpResponse {

    private final ClientHttpResponse response;
    private byte[] body;

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param response 当前响应
     */
    public BufferingClientHttpResponseWrapper(ClientHttpResponse response) {
        this.response = response;
    }

    /**
     * 获取响应正文输入流，缓存包装器为每次读取提供独立视图。
     *
     * @return 当前正文的输入流
     * @throws IOException 处理失败时继续向调用方传递
     */
    @Override
    public InputStream getBody() throws IOException {
        if (this.body == null) {
            this.body = StreamUtils.copyToByteArray(this.response.getBody());
        }

        return new ByteArrayInputStream(this.body);
    }

    /**
     * 获取已缓存的响应体字节数组
     *
     * @return 缓存的响应体字节数组
     * @throws IOException 处理失败时继续向调用方传递
     */
    public byte[] getBodyBytes() throws IOException {
        if (this.body == null) {
            this.body = StreamUtils.copyToByteArray(this.response.getBody());
        }

        return this.body;
    }

    /**
     * 获取当前请求或响应的 HTTP 头。
     *
     * @return HTTP 头信息
     */
    @Override
    public HttpHeaders getHeaders() {
        return this.response.getHeaders();
    }

    /**
     * 从原 HTTP 响应读取状态码。
     *
     * @return 原响应的 HTTP 状态
     * @throws IOException 处理失败时继续向调用方传递
     */
    @Override
    public HttpStatus getStatusCode() throws IOException {
        return this.response.getStatusCode();
    }

    /**
     * 从原 HTTP 响应读取数值状态码。
     *
     * @return 原响应的数值状态码
     * @throws IOException 处理失败时继续向调用方传递
     */
    @Override
    public int getRawStatusCode() throws IOException {
        return this.response.getRawStatusCode();
    }

    /**
     * 从原 HTTP 响应读取状态说明。
     *
     * @return 原响应的状态说明
     * @throws IOException 处理失败时继续向调用方传递
     */
    @Override
    public String getStatusText() throws IOException {
        return this.response.getStatusText();
    }

    /**
     * 关闭当前适配器管理的底层资源。
     */
    @Override
    public void close() {
        this.response.close();
    }

}
