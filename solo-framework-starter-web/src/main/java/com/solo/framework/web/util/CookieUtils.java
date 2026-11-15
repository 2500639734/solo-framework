package com.solo.framework.web.util;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;

/**
 * Cookie 读取工具。
 */
public final class CookieUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private CookieUtils() {}

    /**
     * 返回请求中第一个指定名称的 Cookie 值。
     *
     * @param request HTTP 请求
     * @param cookieName Cookie 名称
     * @return 对应的值，未找到时返回 null
     */
    public static String getValue(HttpServletRequest request, String cookieName) {
        // 缺少 Cookie 时返回空，否则按原顺序取首个同名值。
        Cookie[] cookies = request.getCookies();

        if (cookies == null) {
            return null;
        }

        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }

        return null;
    }

}
