package com.solo.framework.core.context;

import com.alibaba.ttl.TransmittableThreadLocal;

/**
 * 当前执行链路标识的 TTL 上下文。
 */
public class SoloFrameworkTraceIdContextHolder {

    private static final TransmittableThreadLocal<String> traceIdThreadLocal =
            new TransmittableThreadLocal<>();

    /**
     * 设置当前执行链路的标识。
     *
     * @param traceId 当前请求链路标识
     */
    public static void setTraceId(String traceId) {
        traceIdThreadLocal.set(traceId);
    }

    /**
     * 读取当前执行链路的标识，未设置时返回空。
     *
     * @return 当前链路标识，未设置时为空
     */
    public static String getTraceId() {
        return traceIdThreadLocal.get();
    }

    /**
     * 清理当前执行链路的标识，避免线程复用残留。
     */
    public static void removeTraceId() {
        traceIdThreadLocal.remove();
    }

}
