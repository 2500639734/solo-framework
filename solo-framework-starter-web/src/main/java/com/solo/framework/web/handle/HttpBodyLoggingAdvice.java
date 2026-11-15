package com.solo.framework.web.handle;

import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.web.annotation.NoRequestLogging;
import com.solo.framework.web.util.RequestLogFormatter;
import com.solo.framework.web.util.SoloFrameworkWebRequestUtil;
import java.lang.reflect.Type;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 在消息转换入口记录经过过滤的请求和响应对象。
 */
@Slf4j
@RestControllerAdvice
public class HttpBodyLoggingAdvice extends RequestBodyAdviceAdapter
        implements ResponseBodyAdvice<Object>, Ordered {

    /**
     * 标记已记录的转换后请求体，供 Filter 避免重复输出。
     */
    public static final String REQUEST_BODY_LOGGED_ATTRIBUTE = "solo.framework.request-body-logged";

    private final SoloFrameworkWebRequestLoggingProperties properties;
    private final RequestLogFormatter formatter = new RequestLogFormatter();

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param properties 模块配置
     */
    public HttpBodyLoggingAdvice(SoloFrameworkWebRequestLoggingProperties properties) {
        this.properties = properties;
    }

    /**
     * 根据接口标记和当前配置判断是否适用消息处理。
     *
     * @param parameter 调用参数
     * @param targetType 目标对象类型
     * @param converter 当前消息转换器类型
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean supports(
            MethodParameter parameter,
            Type targetType,
            Class<? extends HttpMessageConverter<?>> converter) {
        return properties.isLogRequestBody() && shouldLog(parameter, currentPath());
    }

    /**
     * 记录完成转换的请求副本并标记正文已记录状态。
     *
     * @param body 请求或响应对象
     * @param input 输入流
     * @param parameter 调用参数
     * @param type 目标类型
     * @param converter 当前消息转换器类型
     * @return 传入的原请求对象
     */
    @Override
    public Object afterBodyRead(
            Object body,
            HttpInputMessage input,
            MethodParameter parameter,
            Type type,
            Class<? extends HttpMessageConverter<?>> converter) {
        // 只格式化日志副本，业务继续使用原转换对象。
        log.info(
                "接口请求体 ======>>> body = {}",
                formatter.format(
                        body, properties.getExcludeParams(), properties.getMaxBodyLength()));

        // 在请求作用域标记正文已记录，供 Filter 路径去重。
        Object attributes = RequestContextHolder.getRequestAttributes();

        if (attributes instanceof ServletRequestAttributes) {
            ((ServletRequestAttributes) attributes)
                    .getRequest()
                    .setAttribute(REQUEST_BODY_LOGGED_ATTRIBUTE, Boolean.TRUE);
        }

        return body;
    }

    /**
     * 根据接口标记和当前配置判断是否适用消息处理。
     *
     * @param returnType 响应方法及其返回类型
     * @param converter 当前消息转换器类型
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean supports(
            MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converter) {
        return properties.isLogResponseBody() && shouldLog(returnType, currentPath());
    }

    /**
     * 记录经过过滤的响应副本，并继续传递原业务对象。
     *
     * @param body 请求或响应对象
     * @param returnType 响应方法及其返回类型
     * @param contentType 选定的响应媒体类型
     * @param converter 当前消息转换器类型
     * @param request HTTP 请求
     * @param response HTTP 响应
     * @return 传入的原响应对象
     */
    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converter,
            ServerHttpRequest request,
            ServerHttpResponse response) {
        // 输出前再次检查接口排除规则，保留原响应对象。
        if (shouldLog(returnType, request.getURI().getPath())) {
            log.info(
                    "接口响应体 ======>>> body = {}",
                    formatter.format(
                            body, properties.getExcludeParams(), properties.getMaxBodyLength()));
        }

        return body;
    }

    /**
     * 复用 URI 及类、方法上的日志排除约定。
     *
     * @param parameter 调用参数
     * @param path 当前请求路径
     * @return 满足上述条件时返回 true，否则返回 false
     */
    private boolean shouldLog(MethodParameter parameter, String path) {
        // 优先保留原控制器方法的排除规则，覆盖后续异常响应。
        Object attributes = RequestContextHolder.getRequestAttributes();

        if (attributes instanceof ServletRequestAttributes) {
            Object handler =
                    ((ServletRequestAttributes) attributes)
                            .getRequest()
                            .getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
            if (handler instanceof HandlerMethod) {
                HandlerMethod method = (HandlerMethod) handler;
                if (AnnotatedElementUtils.hasAnnotation(method.getMethod(), NoRequestLogging.class)
                        || AnnotatedElementUtils.hasAnnotation(
                                method.getBeanType(), NoRequestLogging.class)) {
                    return false;
                }
            }
        }

        return ! SoloFrameworkWebRequestUtil.matchesExcludeUri(path, properties.getExcludeUris())
                && ! (parameter.getMethod() != null
                        && AnnotatedElementUtils.hasAnnotation(
                                parameter.getMethod(), NoRequestLogging.class))
                && ! AnnotatedElementUtils.hasAnnotation(
                        parameter.getContainingClass(), NoRequestLogging.class);
    }

    /**
     * 从 MVC 当前请求获取路径。
     *
     * @return 当前请求的 URI 路径，非 Web 线程返回空文本
     */
    private String currentPath() {
        Object attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes
                ? ((ServletRequestAttributes) attributes).getRequest().getRequestURI()
                : "";
    }

    /**
     * 在统一响应包装之前记录 Controller 返回对象。
     *
     * @return Spring 排序使用的优先级数值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

}
