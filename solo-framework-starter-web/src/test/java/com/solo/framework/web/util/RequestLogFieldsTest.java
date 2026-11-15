package com.solo.framework.web.util;

import static org.junit.Assert.*;

import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import java.util.Arrays;
import java.util.Map;
import org.junit.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * 验证请求日志字段排除仅作用于日志副本。
 */
public class RequestLogFieldsTest {

    /**
     * 默认不额外排除字段，配置的名称忽略大小写且不更改原始请求。
     */
    @Test
    public void excludesNamesWithoutChangingRequest() {
        // 准备测试数据和依赖。
        MockHttpServletRequest request = new MockHttpServletRequest();

        // 执行当前场景。
        request.addParameter("privateField", "example");
        request.addParameter("ordinary", "kept");
        request.addHeader("customHeader", "example");

        // 准备测试数据和依赖。
        SoloFrameworkWebRequestLoggingProperties defaults =
                new SoloFrameworkWebRequestLoggingProperties();
        Map<String, String> params = SoloFrameworkWebRequestUtil.getRequestParams(request);

        // 执行当前场景。
        SoloFrameworkWebRequestUtil.removeExcludedNames(params, defaults.getExcludeParams());

        // 验证返回值、状态及依赖调用。
        assertTrue(params.containsKey("privateField"));

        // 执行当前场景。
        SoloFrameworkWebRequestUtil.removeExcludedNames(params, Arrays.asList("PRIVATEFIELD"));

        // 验证返回值、状态及依赖调用。
        assertFalse(params.containsKey("privateField"));
        assertEquals("kept", params.get("ordinary"));
        assertEquals("example", request.getParameter("privateField"));

        // 准备测试数据和依赖。
        Map<String, String> headers = SoloFrameworkWebRequestUtil.getHeaderMap(request);

        // 执行当前场景。
        SoloFrameworkWebRequestUtil.removeExcludedNames(headers, Arrays.asList("CUSTOMHEADER"));

        // 验证返回值、状态及依赖调用。
        assertTrue(headers.isEmpty());
        assertEquals("example", request.getHeader("customHeader"));
    }

    /**
     * 排除规则支持完整路径与通配前缀，并保留原有边界语义。
     */
    @Test
    public void matchesUriAndMediaTypeRules() {
        // 准备完整路径与前缀模式。
        java.util.List<String> patterns = java.util.Arrays.asList("/exact", "/private/**");

        // 验证匹配、未匹配和缺省分支。
        assertTrue(SoloFrameworkWebRequestUtil.matchesExcludeUri("/exact", patterns));
        assertTrue(SoloFrameworkWebRequestUtil.matchesExcludeUri("/private/item", patterns));
        assertFalse(SoloFrameworkWebRequestUtil.matchesExcludeUri("/private", patterns));
        assertFalse(SoloFrameworkWebRequestUtil.matchesExcludeUri("/other", patterns));
        assertFalse(SoloFrameworkWebRequestUtil.matchesExcludeUri("", patterns));
        assertFalse(SoloFrameworkWebRequestUtil.matchesExcludeUri("/exact", null));

        // 验证 JSON 扩展媒体类型及不支持类型。
        assertTrue(
                SoloFrameworkWebRequestUtil.isJsonOrFormContentType(
                        org.springframework.http.MediaType.valueOf("application/problem+json")));
        assertFalse(
                SoloFrameworkWebRequestUtil.isJsonOrFormContentType(
                        org.springframework.http.MediaType.TEXT_HTML));
        assertFalse(SoloFrameworkWebRequestUtil.isJsonOrFormContentType(null));
    }

}
