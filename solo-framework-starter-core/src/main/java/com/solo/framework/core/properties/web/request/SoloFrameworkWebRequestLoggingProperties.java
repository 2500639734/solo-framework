package com.solo.framework.core.properties.web.request;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lombok.Data;

/**
 * HTTP请求日志配置。
 */
@Data
public class SoloFrameworkWebRequestLoggingProperties {

    /**
     * Filter 请求体缓存字节上限，非正值使用 65536。
     */
    private int maxCachedBodyBytes = 65536;

    /**
     * 是否启用HTTP请求日志 默认: true
     */
    private boolean enabled = true;

    /**
     * 请求体与响应体日志最大字符数，非正值使用 20000。
     */
    private int maxBodyLength = 20000;

    /**
     * 不记录的请求头名称，忽略大小写。
     */
    private List<String> excludeHeaders = Collections.emptyList();

    /**
     * 不记录的查询或表单参数名称，忽略大小写。
     */
    private List<String> excludeParams = Collections.emptyList();

    /**
     * 需要排除的URI路径列表（不打印日志） 默认排除Swagger、Knife4j、error及favicon.ico等系统路径
     */
    private List<String> excludeUris =
            Arrays.asList(
                    "/swagger-ui/**",
                    "/swagger-resources/**",
                    "/swagger-resources",
                    "/v2/api-docs",
                    "/v3/api-docs",
                    "/doc.html",
                    "/webjars/**",
                    "/favicon.ico",
                    "/error");

}
