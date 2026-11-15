package com.solo.framework.web.util;

import static org.junit.Assert.*;

import javax.servlet.http.Cookie;
import org.junit.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * 验证请求 Cookie 的读取顺序及未命中行为。
 */
public class CookieUtilsTest {

    /**
     * 无 Cookie 或无匹配项时返回空，重复名称取第一个。
     */
    @Test
    public void returnsFirstMatchingValue() {
        // 准备测试数据和依赖。
        MockHttpServletRequest request = new MockHttpServletRequest();

        // 验证返回值、状态及依赖调用。
        assertNull(CookieUtils.getValue(request, "key"));

        // 执行当前场景。
        request.setCookies(
                new Cookie("other", "x"), new Cookie("key", "first"), new Cookie("key", "second"));

        // 验证返回值、状态及依赖调用。
        assertEquals("first", CookieUtils.getValue(request, "key"));
        assertNull(CookieUtils.getValue(request, "missing"));
    }

}
