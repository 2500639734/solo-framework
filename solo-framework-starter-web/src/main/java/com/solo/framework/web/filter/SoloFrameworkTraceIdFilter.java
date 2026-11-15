package com.solo.framework.web.filter;

import com.solo.framework.core.constant.SoloFrameworkRequestHeaderConstant;
import com.solo.framework.core.context.SoloFrameworkTraceIdContextHolder;
import com.solo.framework.web.trace.ISoloFrameworkTraceId;
import java.io.IOException;
import javax.servlet.*;
import javax.servlet.http.HttpServletRequest;
import org.slf4j.MDC;

/**
 * 在请求期间写入及清理链路上下文的过滤器。
 */
public class SoloFrameworkTraceIdFilter implements Filter {

    private final ISoloFrameworkTraceId soloFrameworkTraceId;

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param soloFrameworkTraceId 链路标识解析器
     */
    public SoloFrameworkTraceIdFilter(ISoloFrameworkTraceId soloFrameworkTraceId) {
        this.soloFrameworkTraceId = soloFrameworkTraceId;
    }

    /**
     * 在请求调用链作用域中设置上下文，并在结束后执行清理。
     *
     * @param request 当前请求
     * @param response 当前响应
     * @param chain 过滤器调用链
     * @throws ServletException 处理失败时继续向调用方传递
     * @throws IOException 处理失败时继续向调用方传递
     */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            String traceId = soloFrameworkTraceId.getTraceId((HttpServletRequest) request);
            SoloFrameworkTraceIdContextHolder.setTraceId(traceId);
            MDC.put(SoloFrameworkRequestHeaderConstant.TRACE_ID, traceId);
            chain.doFilter(request, response);
        } finally {
            MDC.remove(SoloFrameworkRequestHeaderConstant.TRACE_ID);
            SoloFrameworkTraceIdContextHolder.removeTraceId();
        }
    }

}
