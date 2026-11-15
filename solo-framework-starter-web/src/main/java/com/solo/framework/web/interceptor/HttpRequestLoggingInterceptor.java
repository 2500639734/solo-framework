package com.solo.framework.web.interceptor;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import com.solo.framework.common.util.LogUtil;
import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.web.annotation.NoRequestLogging;
import com.solo.framework.web.util.RequestLogFormatter;
import com.solo.framework.web.util.SoloFrameworkWebRequestUtil;
import java.util.Map;
import java.util.Objects;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.MediaType;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * HTTP请求日志拦截器, 打印接口请求和响应信息。
 */
@Slf4j
public class HttpRequestLoggingInterceptor implements HandlerInterceptor {

    private static final String REQUEST_START_TIME = "requestStartTime";

    private final SoloFrameworkWebRequestLoggingProperties loggingConfig;

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param loggingConfig HTTP 日志配置
     */
    public HttpRequestLoggingInterceptor(SoloFrameworkWebRequestLoggingProperties loggingConfig) {
        this.loggingConfig = loggingConfig;
    }

    /**
     * 在业务入口前执行当前模块的接口适用性检查。
     *
     * @param request HTTP 请求
     * @param response HTTP 响应
     * @param handler 请求处理方法
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 检查是否需要排除该URI
        if (shouldExcludeUri(request.getRequestURI())) {
            return true;
        }

        // 检查是否标注了@NoRequestLogging注解
        if (hasNoRequestLoggingAnnotation(handler)) {
            return true;
        }

        request.setAttribute(REQUEST_START_TIME, System.currentTimeMillis());

        // 打印请求日志
        logRequest(request);

        return true;
    }

    /**
     * 在请求或事务完成后执行当前组件的收尾处理。
     *
     * @param request HTTP 请求
     * @param response HTTP 响应
     * @param handler 请求处理方法
     * @param ex 当前请求异常
     */
    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            Exception ex) {
        // 检查是否需要排除该URI
        if (shouldExcludeUri(request.getRequestURI())) {
            return;
        }

        // 检查是否标注了@NoRequestLogging注解
        if (hasNoRequestLoggingAnnotation(handler)) {
            return;
        }

        // 计算耗时
        Long startTime = (Long) request.getAttribute(REQUEST_START_TIME);
        long duration = startTime != null ? System.currentTimeMillis() - startTime : 0;

        // 打印响应日志
        logResponse(request, duration);
    }

    /**
     * 检查URI是否需要排除（不打印日志）
     *
     * @param requestUri 请求 URI 路径
     * @return 满足上述条件时返回 true，否则返回 false
     */
    private boolean shouldExcludeUri(String requestUri) {
        return SoloFrameworkWebRequestUtil.matchesExcludeUri(
                requestUri, loggingConfig.getExcludeUris());
    }

    /**
     * 检查是否标注了@NoRequestLogging注解
     *
     * @param handler 请求处理方法
     * @return 满足上述条件时返回 true，否则返回 false
     */
    private boolean hasNoRequestLoggingAnnotation(Object handler) {
        if (! (handler instanceof HandlerMethod)) {
            return false;
        }

        HandlerMethod handlerMethod = (HandlerMethod) handler;

        // 检查方法上是否有注解
        if (AnnotatedElementUtils.hasAnnotation(
                handlerMethod.getMethod(), NoRequestLogging.class)) {
            return true;
        }

        // 检查类上是否有注解
        return AnnotatedElementUtils.hasAnnotation(
                handlerMethod.getBeanType(), NoRequestLogging.class);
    }

    /**
     * 打印请求日志
     *
     * @param request HTTP 请求
     */
    private void logRequest(HttpServletRequest request) {
        String url = StrUtil.emptyToDefault(request.getRequestURL().toString(), "");
        String method = StrUtil.emptyToDefault(request.getMethod(), "");

        // 是否是json或者表单格式, 如果不是就不打印入参
        String paramsJson = "";

        if (StrUtil.isBlank(request.getContentType())
                || SoloFrameworkWebRequestUtil.isJsonOrFormContentType(
                        MediaType.parseMediaType(request.getContentType()))) {
            Map<String, String> paramsMap = SoloFrameworkWebRequestUtil.getRequestParams(request);
            SoloFrameworkWebRequestUtil.removeExcludedNames(
                    paramsMap, loggingConfig.getExcludeParams());
            paramsMap.keySet().removeIf(RequestLogFormatter::isSensitiveName);
            paramsJson = JSON.toJSONString(paramsMap);
        }

        Map<String, String> headersMap = SoloFrameworkWebRequestUtil.getHeaderMap(request);
        SoloFrameworkWebRequestUtil.removeExcludedNames(
                headersMap, loggingConfig.getExcludeHeaders());
        headersMap.keySet().removeIf(RequestLogFormatter::isSensitiveName);
        String headersJsonLog = JSON.toJSONString(headersMap);
        String paramsJsonLog = SoloFrameworkWebRequestUtil.formatToSingleLine(paramsJson);

        LogUtil.log(
                "接口请求开始 ======>>> url = {}, method = {}, headers = {}, params = {}",
                SoloFrameworkLoggingEnum.INFO,
                url,
                method,
                headersJsonLog,
                paramsJsonLog);

        if (loggingConfig.isLogUserInfo()) {
            LoginUser<?> loginUser = SoloFrameworkUserContextHolder.getUser();
            if (Objects.nonNull(loginUser)) {
                LogUtil.log(
                        "接口请求用户 ======>>> userCode = {}, userName = {}",
                        SoloFrameworkLoggingEnum.INFO,
                        loginUser.getUserCode(),
                        loginUser.getUserName());
            }
        }
    }

    /**
     * 打印响应日志
     *
     * @param request HTTP 请求
     * @param duration 有效期
     */
    private void logResponse(HttpServletRequest request, long duration) {
        String url = StrUtil.emptyToDefault(request.getRequestURL().toString(), "");
        LogUtil.log(
                "接口请求结束 ======>>> url = {}, duration = {}ms",
                SoloFrameworkLoggingEnum.INFO,
                url,
                duration);
    }

}
