package com.solo.framework.web.util;

import java.util.Collection;
import java.util.Map;

/**
 * 忽略大小写读取 HTTP 响应头。
 */
public final class HttpResponseUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private HttpResponseUtils() {}

    /**
     * 返回匹配响应头的首个值，未匹配时为空。
     *
     * @param headers 响应头集合
     * @param name 目标名称
     * @return 匹配响应头的首个值，未匹配时为空
     */
    public static String getFirstHeader(
            Map<String, ? extends Collection<String>> headers, String name) {
        // 缺少请求名称或响应头集合时按未匹配处理。
        if (headers == null || name == null) {
            return null;
        }

        // 忽略大小写取首个非空响应头集合中的值。
        for (Map.Entry<String, ? extends Collection<String>> entry : headers.entrySet()) {
            if (name.equalsIgnoreCase(entry.getKey())
                    && entry.getValue() != null
                    && ! entry.getValue().isEmpty()) {
                return entry.getValue().iterator().next();
            }
        }

        return null;
    }

}
