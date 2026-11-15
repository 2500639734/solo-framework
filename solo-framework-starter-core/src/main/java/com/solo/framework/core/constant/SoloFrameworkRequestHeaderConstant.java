package com.solo.framework.core.constant;

/**
 * 链路传递使用的请求头定义。
 */
public class SoloFrameworkRequestHeaderConstant {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private SoloFrameworkRequestHeaderConstant() {}

    public static final String X_REQUEST_ID = "x-request-id";
    public static final String TRACE_ID = "traceId";

}
