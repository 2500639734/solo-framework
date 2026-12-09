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

    private static final String REQUEST_COMPLETION_ATTRIBUTE =
            HttpRequestLoggingFilter.class.getName() + ".completion";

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

        if (isJson(request)) {
            int limit =
                    properties.getMaxCachedBodyBytes() > 0
                            ? properties.getMaxCachedBodyBytes()
                            : 65536;
            wrapped = new CachedRequest(request, limit);
        }

        Completion completion = new Completion(wrapped, response);
        wrapped.setAttribute(REQUEST_COMPLETION_ATTRIBUTE, completion);

        try {
            chain.doFilter(wrapped, response);
        } finally {
            wrapped.removeAttribute(REQUEST_COMPLETION_ATTRIBUTE);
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
     * 在已解析处理器的 MVC 请求中输出一次开始日志。
     *
     * @param request 当前请求
     */
    public static void recordRequestStart(HttpServletRequest request) {
        Object pending = request.getAttribute(REQUEST_COMPLETION_ATTRIBUTE);

        if (pending instanceof Completion) {
            request.removeAttribute(REQUEST_COMPLETION_ATTRIBUTE);
            ((Completion) pending).recordStart();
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
     * 提取查询和表单参数，普通文件请求只读取查询串。
     *
     * @param request 当前请求
     * @param notFound 请求是否已返回 404
     * @return 参数副本
     * @throws IOException 查询字符串解码失败时抛出
     */
    private Map<String, String> parameters(HttpServletRequest request, boolean notFound)
            throws IOException {
        // 404 请求已经结束，可通过容器获取表单中的文本字段。
        String contentType = request.getContentType();

        if (notFound || contentType == null
                || ! contentType.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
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
         * 记录已通过接口排除检查的请求及当前用户。
         */
        private void recordStart() {
            try {
                if (excluded(request)) {
                    return;
                }

                String userDetails = Objects.nonNull(user)
                        ? ", userCode=" + user.getUserCode() + ", userName=" + user.getUserName()
                        : "";
                log.info(
                        "Http请求开始, uri={}, method={}{}",
                        request.getRequestURI(),
                        request.getMethod(),
                        userDetails);
            } catch (RuntimeException loggingFailure) {
                warnLoggingFailure(loggingFailure);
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
                int status = response.getStatus();
                boolean notFound = status == HttpServletResponse.SC_NOT_FOUND;
                Map<String, String> params = parameters(request, notFound);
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
                Object convertedBody =
                        request.getAttribute(HttpBodyLoggingAdvice.REQUEST_BODY_LOG_VALUE_ATTRIBUTE);
                String body =
                        convertedBody instanceof String ? (String) convertedBody : cachedBody(notFound);
                log.info(
                        "Http请求结束, uri={}, method={}, status={}, duration={}ms, headers={}, params={}, body = {}",
                        request.getRequestURI(),
                        request.getMethod(),
                        status,
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                        formatter.format(
                                headers,
                                properties.getExcludeHeaders(),
                                properties.getMaxBodyLength()),
                        parameterLog,
                        body.isEmpty() ? "{}" : body);
            } catch (Exception loggingFailure) {
                warnLoggingFailure(loggingFailure);
            } finally {
                if (previous == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(previous);
                }
            }
        }

        /**
         * 记录日志组件故障，保留业务处理结果。
         *
         * @param failure 日志处理异常
         */
        private void warnLoggingFailure(Exception failure) {
            try {
                log.warn("Http请求日志记录失败, exceptionType={}", failure.getClass().getName());
            } catch (RuntimeException ignored) {
                // 日志后端故障不能覆盖原业务调用的结果。
            }
        }

        /**
         * 读取完整的 JSON 日志副本，404 请求允许限量补读。
         *
         * @param notFound 请求是否已返回 404
         * @return 经过过滤的正文、空文本或固定标记
         * @throws IOException 容器无法提供输入流状态时抛出
         */
        private String cachedBody(boolean notFound) throws IOException {
            // 表单参数、文件及未缓存的正文不从请求流重新读取。
            if (! (request instanceof CachedRequest)) {
                return "";
            }

            CachedRequest cached = (CachedRequest) request;

            // 缓存超限或业务未读完时不解析不完整的 JSON。
            if (cached.overflow) {
                return "[请求体缓存已超限]";
            }

            byte[] content = cached.getContentAsByteArray();
            if (notFound) {
                // 请求已处理结束，补读仅用于 404 日志，并沿用同一个缓存上限。
                try {
                    cached.cacheRemainingBody(content.length);
                } catch (IOException | IllegalStateException unavailableBody) {
                    return "";
                }
                if (cached.overflow) {
                    return "[请求体缓存已超限]";
                }
                content = cached.getContentAsByteArray();
            }

            if (content.length == 0 || ! cached.getInputStream().isFinished()) {
                return "";
            }

            // 按请求字符集和目标方法元信息创建经过过滤的日志副本。
            // 缓存包装器已为未声明的字符集提供默认值，保持与业务读取一致。
            Charset charset = Charset.forName(cached.getCharacterEncoding());
            Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
            if (notFound && ! (handler instanceof HandlerMethod)) {
                return formatter.formatCachedJson(
                        content, charset, properties.getExcludeParams(), properties.getMaxBodyLength());
            }
            return formatter.formatCachedJson(
                    content,
                    charset,
                    handler,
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
         * 等待最终完成回调记录响应。
         *
         * @param event 当前生命周期事件
         */
        @Override
        public void onTimeout(AsyncEvent event) {
        }

        /**
         * 等待最终完成回调记录响应。
         *
         * @param event 当前生命周期事件
         */
        @Override
        public void onError(AsyncEvent event) {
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

        private final int limit;
        private boolean overflow;

        /**
         * 创建缓存包装。
         *
         * @param request 原请求
         * @param limit 缓存字节上限
         */
        private CachedRequest(HttpServletRequest request, int limit) {
            super(request, limit);
            this.limit = limit;
        }

        /**
         * 补读缓存剩余额度，再探测一个字节判断正文是否超限。
         *
         * @param cachedBytes 日志缓存中已有的字节数
         * @throws IOException 读取请求流失败时抛出
         */
        private void cacheRemainingBody(int cachedBytes) throws IOException {
            ServletInputStream input = getInputStream();
            byte[] buffer = new byte[Math.min(limit, 4096)];
            int remaining = limit - cachedBytes;

            while (remaining > 0) {
                int count = input.read(buffer, 0, Math.min(remaining, buffer.length));
                if (count <= 0) {
                    return;
                }
                remaining -= count;
            }

            input.read();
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
