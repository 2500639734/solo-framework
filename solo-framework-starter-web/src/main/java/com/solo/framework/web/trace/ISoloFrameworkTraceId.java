package com.solo.framework.web.trace;

import javax.servlet.http.HttpServletRequest;

/**
 * 从请求获取链路标识的扩展契约。
 */
public interface ISoloFrameworkTraceId {

    /**
     * 获取请求全局追踪id
     *
     * @param request 当前请求
     * @return 请求全局追踪id
     */
    String getTraceId(HttpServletRequest request);

}
