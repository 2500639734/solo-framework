package com.solo.framework.web.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.solo.framework.web.enums.ErrorCodeEnums;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.wrapper.BufferingClientHttpResponseWrapper;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;

/**
 * HTTP 参数、请求头、媒体类型及日志文本处理工具。
 */
public class SoloFrameworkWebRequestUtil {

    /**
     * 标记正文包含受保护内容，供框架错误日志统一脱敏。
     */
    public static final String PROTECTED_BODY_ATTRIBUTE = "solo.framework.protected-body";

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private SoloFrameworkWebRequestUtil() {}

    /**
     * HTTP标准请求头集合，用于过滤
     */
    public static final Set<String> STANDARD_HTTP_HEADERS =
            CollUtil.newHashSet(
                    "accept",
                    "accept-charset",
                    "accept-encoding",
                    "accept-language",
                    "authorization",
                    "cache-control",
                    "connection",
                    "content-encoding",
                    "content-length",
                    "content-type",
                    "cookie",
                    "date",
                    "expect",
                    "from",
                    "host",
                    "if-match",
                    "if-modified-since",
                    "if-none-match",
                    "if-range",
                    "if-unmodified-since",
                    "max-forwards",
                    "pragma",
                    "proxy-authorization",
                    "range",
                    "referer",
                    "te",
                    "upgrade",
                    "user-agent",
                    "via",
                    "warning",
                    "origin",
                    "access-control-request-method",
                    "access-control-request-headers");

    /**
     * HTTP浏览器或常用第三方携带的标准请求头前缀集合，用于过滤
     */
    private static final Set<String> STANDARD_PREFIXES = CollUtil.newHashSet("sec-", "x-ignored-");

    /**
     * HTTP JSON/FORM子类型集合
     */
    private static final Set<String> HTTP_JSON_FORM_SUBTYPES =
            CollUtil.newHashSet(
                    "json",
                    "problem+json",
                    "vnd.api+json",
                    "ld+json",
                    "collection+json",
                    "x-www-form-urlencoded",
                    "form-data");

    /**
     * 获取自定义请求头 - 排除HTTP协议标准请求头，只保留应用自定义的请求头
     *
     * @param request HTTP 请求
     * @return 经过标准头过滤的请求头副本
     */
    public static Map<String, String> getHeaderMap(HttpServletRequest request) {
        // 从原请求复制头部多值信息，后续过滤只修改副本。
        Map<String, List<String>> headers = new HashMap<>();
        Enumeration<String> headerNames = request.getHeaderNames();

        while (headerNames.hasMoreElements()) {
            String key = headerNames.nextElement();
            Enumeration<String> values = request.getHeaders(key);
            List<String> valueList = new ArrayList<>();
            while (values.hasMoreElements()) {
                valueList.add(values.nextElement());
            }
            headers.put(key.toLowerCase(), valueList);
        }

        return getCustomHeaders(headers);
    }

    /**
     * 获取自定义请求头
     *
     * @param headers 响应头集合
     * @return 按既有名称及前缀规则保留的头部副本
     */
    public static Map<String, String> getCustomHeaders(Map<String, List<String>> headers) {
        // 空集合直接返回可用结果，其他头部按既有前缀与名称规则过滤。
        Map<String, String> result = new HashMap<>();

        if (CollUtil.isEmpty(headers)) {
            return result;
        }

        return headers.entrySet()
                .stream()
                .filter(e -> Objects.nonNull(e.getKey()))
                .filter(e -> CollUtil.isNotEmpty(e.getValue()))
                .filter(
                        e -> {
                            String lowerKey = e.getKey().toLowerCase();
                            return ! STANDARD_HTTP_HEADERS.contains(lowerKey)
                                    && STANDARD_PREFIXES.stream().noneMatch(lowerKey::startsWith);
                        })
                .collect(Collectors.toMap(Map.Entry::getKey, e -> String.join(",", e.getValue())));
    }

    /**
     * 获取Http请求参数
     *
     * @param request HTTP 请求
     * @return 容器参数首值的独立副本
     */
    public static Map<String, String> getRequestParams(HttpServletRequest request) {
        // 遍历容器参数名称并复制值，保留原请求参数。
        Map<String, String> paramMap = new HashMap<>();

        Enumeration<String> parameterNames = request.getParameterNames();

        while (parameterNames.hasMoreElements()) {
            String paramName = parameterNames.nextElement();
            String paramValue = request.getParameter(paramName);
            paramMap.put(paramName, paramValue);
        }

        return paramMap;
    }

    /**
     * 从日志用副本中移除指定名称，不区分大小写。
     *
     * @param values 可修改的日志字段副本
     * @param excludedNames 要排除的字段名称
     */
    public static void removeExcludedNames(Map<String, String> values, List<String> excludedNames) {
        if (CollUtil.isEmpty(values) || CollUtil.isEmpty(excludedNames)) {
            return;
        }

        values.keySet()
                .removeIf(
                        key ->
                                excludedNames
                                        .stream()
                                        .anyMatch(
                                                name ->
                                                        name != null
                                                                && name.equalsIgnoreCase(key)));
    }

    /**
     * 获取请求体内容
     *
     * @param body 请求体字节数组
     * @param mediaType Content-Type
     * @return 请求体字符串
     */
    public static String getRequestBody(byte[] body, MediaType mediaType) {
        // 空正文按空文本处理，其他内容使用媒体类型声明的字符集。
        if (body == null || body.length == 0) {
            return "";
        }

        // 未声明媒体类型时沿用 JSON 默认字符集，日志读取不影响远程调用。
        MediaType contentType = ObjectUtil.defaultIfNull(mediaType, MediaType.APPLICATION_JSON);
        Charset charset =
                ObjectUtil.defaultIfNull(contentType.getCharset(), StandardCharsets.UTF_8);
        return new String(body, charset);
    }

    /**
     * 提取响应体内容（BufferingClientHttpResponseWrapper）
     *
     * @param responseWrapper BufferingClientHttpResponseWrapper对象
     * @param maxLength 最大长度，0表示不限制
     * @return 响应体字符串
     */
    public static String extractResponseBody(
            BufferingClientHttpResponseWrapper responseWrapper, int maxLength) {
        // 按响应媒体类型确定字符集，再读取缓存副本及截断文本。
        MediaType mediaType =
                ObjectUtil.defaultIfNull(
                        responseWrapper.getHeaders().getContentType(), MediaType.APPLICATION_JSON);
        Charset charset = ObjectUtil.defaultIfNull(mediaType.getCharset(), StandardCharsets.UTF_8);

        try {
            return truncateIfNeeded(new String(responseWrapper.getBodyBytes(), charset), maxLength);
        } catch (IOException e) {
            throw new IErrorException(ErrorCodeEnums.ERROR.getCode(), "解析响应体失败");
        }
    }

    /**
     * 截断字符串（如果超过最大长度截取）
     *
     * @param content 原始内容
     * @param maxLength 最大长度，0表示不限制
     * @return 截断后的内容
     */
    private static String truncateIfNeeded(String content, int maxLength) {
        if (maxLength <= 0 || content.length() <= maxLength) {
            return content;
        }

        return content.substring(0, maxLength) + "... [已截断, 原始长度: " + content.length() + " 字符]";
    }

    /**
     * 格式化为单行，去除换行符
     *
     * @param content 原始内容
     * @return 去除换行符后的单行内容
     */
    public static String formatToSingleLine(String content) {
        if (StrUtil.isBlank(content)) {
            return "{}";
        }

        // 将所有换行符、制表符替换为空格，并压缩多余空格
        return content.replaceAll("[\r\n\t]+", " ").replaceAll(" +", " ").trim();
    }

    /**
     * 判断请求 URI 是否匹配排除列表中的任一模式。
     *
     * @param uri 请求 URI
     * @param excludeUris 支持末尾双星号通配符的排除列表
     * @return 匹配成功时返回 true
     */
    public static boolean matchesExcludeUri(String uri, List<String> excludeUris) {
        if (StrUtil.isBlank(uri) || excludeUris == null || excludeUris.isEmpty()) {
            return false;
        }

        return excludeUris.stream().anyMatch(pattern -> matchesUriPattern(uri, pattern));
    }

    /**
     * 匹配完整 URI 或末尾双星号指定的路径前缀。
     *
     * @param uri 请求 URI
     * @param pattern 匹配模式
     * @return 当前模式是否命中
     */
    private static boolean matchesUriPattern(String uri, String pattern) {
        if (StrUtil.isBlank(pattern)) {
            return false;
        }

        // 优先处理完整路径，再处理应用声明的路径前缀。
        if (uri.equals(pattern)) {
            return true;
        }

        if (pattern.endsWith("/**")) {
            String prefix = pattern.substring(0, pattern.length() - 2);
            return uri.startsWith(prefix);
        }

        return false;
    }

    /**
     * 判断媒体类型是否属于 JSON 或表单。
     *
     * @param mediaType 请求或响应的媒体类型
     * @return 支持记录参数时返回 true
     */
    public static boolean isJsonOrFormContentType(MediaType mediaType) {
        // 缺少媒体类型时返回不匹配，再检查 JSON 及表单子类型。
        if (Objects.isNull(mediaType)) {
            return false;
        }

        String subtype = mediaType.getSubtype().toLowerCase();
        return HTTP_JSON_FORM_SUBTYPES.contains(subtype) || subtype.endsWith("+json");
    }

}
