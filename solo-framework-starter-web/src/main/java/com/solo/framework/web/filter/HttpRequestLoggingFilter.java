package com.solo.framework.web.filter;

import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.web.annotation.NoRequestLogging;
import com.solo.framework.web.handle.HttpBodyLoggingAdvice;
import com.solo.framework.web.util.RequestLogFormatter;
import com.solo.framework.web.util.SoloFrameworkWebRequestUtil;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.servlet.*;
import javax.servlet.http.*;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ContentCachingRequestWrapper;

/**
 * 覆盖 Servlet 调用链的请求日志，在同步或异步完成后统一记录。
 */
@Slf4j
public class HttpRequestLoggingFilter extends OncePerRequestFilter {

    private final SoloFrameworkWebRequestLoggingProperties properties;
    private final RequestLogFormatter formatter = new RequestLogFormatter();

    /**
     * 创建 Filter 日志入口。
     *
     * @param properties 共享的 HTTP 日志配置
     */
    public HttpRequestLoggingFilter(SoloFrameworkWebRequestLoggingProperties properties) {
        this.properties = properties;
    }

    /**
     * 根据总开关与 URI 排除规则决定是否跳过过滤。
     *
     * @param request 当前请求
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return ! properties.isEnabled()
                || SoloFrameworkWebRequestUtil.matchesExcludeUri(
                        request.getRequestURI(), properties.getExcludeUris());
    }

    /**
     * 委托请求调用链，并在同步或异步完成后记录请求结果。
     *
     * @param request 当前请求
     * @param response 当前响应
     * @param chain 过滤器调用链
     * @throws IOException 处理失败时继续向调用方传递
     * @throws ServletException 处理失败时继续向调用方传递
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest wrapped = request;

        if (properties.isLogRequestBody() && isJson(request)) {
            int limit =
                    properties.getMaxCachedBodyBytes() > 0
                            ? properties.getMaxCachedBodyBytes()
                            : 65536;
            wrapped = new CachedRequest(request, limit);
        }

        Completion completion = new Completion(wrapped, response);

        try {
            chain.doFilter(wrapped, response);
        } catch (IOException | ServletException | RuntimeException | Error failure) {
            completion.failure = failure.getClass().getName();
            throw failure;
        } finally {
            completion.rememberExclusion();

            // 异步结束时响应状态才稳定，监听器统一负责一次性记录。
            if (wrapped.isAsyncStarted()) {
                try {
                    wrapped.getAsyncContext().addListener(completion);
                } catch (RuntimeException race) {
                    completion.record();
                }
            } else {
                completion.record();
            }
        }
    }

    /**
     * 仅缓存 JSON，表单和文件继续使用容器原生读取流程。
     *
     * @param request 当前请求
     * @return 当前内容是否为 JSON
     */
    private boolean isJson(HttpServletRequest request) {
        // 只识别可安全解析的 JSON 媒体类型，其余请求保持原有读取流程。
        try {
            String contentType = request.getContentType();
            if (contentType == null) {
                return false;
            }
            MediaType type = MediaType.parseMediaType(contentType);
            return "json".equalsIgnoreCase(type.getSubtype())
                    || type.getSubtype().toLowerCase(Locale.ROOT).endsWith("+json");
        } catch (RuntimeException invalidType) {
            return false;
        }
    }

    /**
     * 在 MVC 路由解析后检查方法、类型和受保护正文标记。
     *
     * @param request 当前请求
     * @return 是否排除该请求的日志
     */
    private boolean excluded(HttpServletRequest request) {
        // 受保护正文及接口排除标记均优先于日志记录。
        if (Boolean.TRUE.equals(
                request.getAttribute(SoloFrameworkWebRequestUtil.PROTECTED_BODY_ATTRIBUTE))) {
            return true;
        }

        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);

        if (handler instanceof HandlerMethod) {
            HandlerMethod method = (HandlerMethod) handler;
            return AnnotatedElementUtils.hasAnnotation(method.getMethod(), NoRequestLogging.class)
                    || AnnotatedElementUtils.hasAnnotation(
                            method.getBeanType(), NoRequestLogging.class);
        }

        return false;
    }

    /**
     * 提取容器参数，文件请求只解析查询串以避免提前触发文件读取。
     *
     * @param request 当前请求
     * @return 参数副本
     * @throws IOException 查询字符串解码失败时抛出
     */
    private Map<String, String> parameters(HttpServletRequest request) throws IOException {
        // 普通参数使用容器副本，文件请求仅解析查询串。
        String contentType = request.getContentType();

        if (contentType == null || ! contentType.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
            return SoloFrameworkWebRequestUtil.getRequestParams(request);
        }

        Map<String, String> values = new LinkedHashMap<>();
        String query = request.getQueryString();

        if (query != null) {
            for (String pair : query.split("&")) {
                String[] parts = pair.split("=", 2);
                values.put(
                        URLDecoder.decode(parts[0], "UTF-8"),
                        parts.length == 2 ? URLDecoder.decode(parts[1], "UTF-8") : "");
            }
        }

        return values;
    }

    /**
     * 保存异步记录所需的上下文，所有完成路径共用一次性开关。
     */
    private class Completion implements AsyncListener {

        private final HttpServletRequest request;
        private final HttpServletResponse response;
        private final long started = System.nanoTime();
        private final Map<String, String> context = MDC.getCopyOfContextMap();
        private final LoginUser<?> user = SoloFrameworkUserContextHolder.getUser();
        private final AtomicBoolean recorded = new AtomicBoolean();
        private volatile String failure = "无";
        private volatile boolean excludedAtExit;

        /**
         * 保存当前请求和响应引用。
         *
         * @param request 实际传递到业务的请求
         * @param response 当前响应
         */
        private Completion(HttpServletRequest request, HttpServletResponse response) {
            this.request = request;
            this.response = response;
        }

        /**
         * 保存初始路由的排除结果，避免异步错误派发覆盖处理方法后重新输出。
         */
        private void rememberExclusion() {
            try {
                excludedAtExit = excluded(request);
            } catch (RuntimeException unavailableMetadata) {
                excludedAtExit = true;
            }
        }

        /**
         * 尽力记录完成日志，格式化或日志组件失败均不影响业务结果。
         */
        private void record() {
            if (! recorded.compareAndSet(false, true)) {
                return;
            }

            Map<String, String> previous = MDC.getCopyOfContextMap();

            try {
                if (context == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(context);
                }
                if (excludedAtExit || excluded(request)) {
                    return;
                }
                Map<String, String> headers = SoloFrameworkWebRequestUtil.getHeaderMap(request);
                SoloFrameworkWebRequestUtil.removeExcludedNames(
                        headers, properties.getExcludeHeaders());
                Map<String, String> params = parameters(request);
                String parameterLog;
                try {
                    List<String> excludedParams =
                            formatter.exclusionsForHandler(
                                    request.getAttribute(
                                            HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE),
                                    properties.getExcludeParams());
                    parameterLog =
                            formatter.format(params, excludedParams, properties.getMaxBodyLength());
                } catch (RuntimeException | StackOverflowError unsupportedShape) {
                    parameterLog = "[参数类型无法安全记录]";
                }
                String body = "[未启用]";
                if (properties.isLogRequestBody()
                        && ! Boolean.TRUE.equals(
                                request.getAttribute(
                                        HttpBodyLoggingAdvice.REQUEST_BODY_LOGGED_ATTRIBUTE))) {
                    body = cachedBody();
                } else if (Boolean.TRUE.equals(
                        request.getAttribute(
                                HttpBodyLoggingAdvice.REQUEST_BODY_LOGGED_ATTRIBUTE))) {
                    body = "[已记录转换后正文]";
                }
                log.info(
                        "Filter请求完成, uri={}, method={}, status={}, duration={}ms, failureType={}, headers={}, params={}, body={}",
                        request.getRequestURI(),
                        request.getMethod(),
                        response.getStatus(),
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                        failure,
                        formatter.format(
                                headers,
                                properties.getExcludeHeaders(),
                                properties.getMaxBodyLength()),
                        parameterLog,
                        body);
                if (properties.isLogUserInfo() && Objects.nonNull(user)) {
                    log.info(
                            "Filter请求用户, userCode={}, userName={}",
                            user.getUserCode(),
                            user.getUserName());
                }
            } catch (Exception loggingFailure) {
                try {
                    log.warn(
                            "Filter请求日志记录失败, exceptionType={}",
                            loggingFailure.getClass().getName());
                } catch (RuntimeException ignored) {
                    // 日志后端故障不能覆盖原业务调用的结果。
                }
            } finally {
                if (previous == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(previous);
                }
            }
        }

        /**
         * 仅记录已经由业务完整读取且没有超限的 JSON 副本。
         *
         * @return 经过过滤的正文或固定标记
         * @throws IOException 容器无法提供输入流状态时抛出
         */
        private String cachedBody() throws IOException {
            // 只处理当前 Filter 创建的有界缓存，其他正文使用固定标记。
            if (! (request instanceof CachedRequest)) {
                return "[非 JSON 正文]";
            }

            CachedRequest cached = (CachedRequest) request;

            // 缓存超限或业务未读完时不解析不完整的 JSON。
            if (cached.overflow) {
                return "[请求体缓存已超限]";
            }

            if (cached.getContentAsByteArray().length == 0
                    || ! cached.getInputStream().isFinished()) {
                return "[请求体未完整读取]";
            }

            // 按请求字符集和目标方法元信息创建经过过滤的日志副本。
            // 缓存包装器已为未声明的字符集提供默认值，保持与业务读取一致。
            Charset charset = Charset.forName(cached.getCharacterEncoding());
            return formatter.formatCachedJson(
                    cached.getContentAsByteArray(),
                    charset,
                    request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE),
                    properties.getExcludeParams(),
                    properties.getMaxBodyLength());
        }

        /**
         * 在异步请求结束时触发一次性完成日志。
         *
         * @param event 当前生命周期事件
         */
        @Override
        public void onComplete(AsyncEvent event) {
            record();
        }

        /**
         * 保存异步超时标记，等待最终完成时统一记录。
         *
         * @param event 当前生命周期事件
         */
        @Override
        public void onTimeout(AsyncEvent event) {
            failure = "异步超时";
        }

        /**
         * 保存异步失败类型，供最终完成日志使用。
         *
         * @param event 当前生命周期事件
         */
        @Override
        public void onError(AsyncEvent event) {
            failure =
                    event.getThrowable() == null
                            ? "异步失败"
                            : event.getThrowable().getClass().getName();
        }

        /**
         * 为新的异步周期重新注册完成监听器。
         *
         * @param event 当前生命周期事件
         */
        @Override
        public void onStartAsync(AsyncEvent event) {
            try {
                event.getAsyncContext().addListener(this);
            } catch (RuntimeException completed) {
                record();
            }
        }

    }

    /**
     * 有界按需缓存，超限后继续向业务传递完整输入流。
     */
    private static class CachedRequest extends ContentCachingRequestWrapper {

        private boolean overflow;

        /**
         * 创建缓存包装。
         *
         * @param request 原请求
         * @param limit 缓存字节上限
         */
        private CachedRequest(HttpServletRequest request, int limit) {
            super(request, limit);
        }

        /**
         * 标记日志缓存超限，保留业务输入流继续读取。
         *
         * @param limit 数量或位置参数
         */
        @Override
        protected void handleContentOverflow(int limit) {
            overflow = true;
        }

    }

}
