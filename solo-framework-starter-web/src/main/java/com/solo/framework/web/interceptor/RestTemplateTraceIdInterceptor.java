package com.solo.framework.web.interceptor;

import cn.hutool.core.util.StrUtil;
import com.solo.framework.core.constant.SoloFrameworkRequestHeaderConstant;
import com.solo.framework.core.context.SoloFrameworkTraceIdContextHolder;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * RestTemplate TraceId透传拦截器。
 */
public class RestTemplateTraceIdInterceptor implements ClientHttpRequestInterceptor {

    /**
     * 在委托实际调用前后执行当前拦截器的日志处理。
     *
     * @param request 当前请求
     * @param body 当前请求或响应正文
     * @param execution 远程请求执行链
     * @return 远程调用的原响应
     * @throws IOException 处理失败时继续向调用方传递
     */
    @Override
    public ClientHttpResponse intercept(
            HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        // 获取traceId, 如果为空就生成一个
        String traceId = SoloFrameworkTraceIdContextHolder.getTraceId();

        if (StrUtil.isBlank(traceId)) {
            traceId = UUID.randomUUID().toString();
        }

        request.getHeaders().set(SoloFrameworkRequestHeaderConstant.X_REQUEST_ID, traceId);
        return execution.execute(request, body);
    }

}
