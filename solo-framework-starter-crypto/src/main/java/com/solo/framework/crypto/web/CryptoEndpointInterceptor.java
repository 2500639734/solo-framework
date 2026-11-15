package com.solo.framework.crypto.web;

import com.solo.framework.crypto.annotation.DecryptRequest;
import com.solo.framework.crypto.annotation.EncryptResponse;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.util.SoloFrameworkWebRequestUtil;
import java.io.*;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;
import java.util.function.Supplier;
import javax.servlet.http.*;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpEntity;
import org.springframework.web.context.request.async.*;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.mvc.method.annotation.*;

/**
 * 在业务执行前检查注解接口的加解密处理器及 JSON 响应类型。
 */
public class CryptoEndpointInterceptor implements HandlerInterceptor {

    private final Supplier<Boolean> available;

    /**
     * 创建用于已明确提供处理器的手动接入拦截器。
     */
    public CryptoEndpointInterceptor() {
        this(() -> true);
    }

    /**
     * 根据应用处理器状态创建端点保护。
     *
     * @param available 处理器是否已配置
     */
    public CryptoEndpointInterceptor(Supplier<Boolean> available) {
        this.available = available;
    }

    /**
     * 在业务执行前核对加解密处理器及声明的响应类型。
     *
     * @param request 当前请求，记录受保护正文标记供异常日志使用
     * @param response 当前响应
     * @param handler MVC 映射的处理器
     * @return 无需保护或保护条件满足时返回 true
     * @throws IErrorException 缺少处理器或声明的响应类型不受支持时抛出
     */
    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 静态资源等非控制器处理器直接沿用原有流程。
        if (! (handler instanceof HandlerMethod)) {
            return true;
        }

        // 方法或类型上的注解均可启用加解密，统一按合并注解规则识别。
        HandlerMethod method = (HandlerMethod) handler;
        boolean encrypted =
                AnnotatedElementUtils.hasAnnotation(method.getMethod(), EncryptResponse.class)
                        || AnnotatedElementUtils.hasAnnotation(
                                method.getBeanType(), EncryptResponse.class);
        boolean decrypted =
                AnnotatedElementUtils.hasAnnotation(method.getMethod(), DecryptRequest.class)
                        || AnnotatedElementUtils.hasAnnotation(
                                method.getBeanType(), DecryptRequest.class);

        // 先标记受保护正文，确保配置错误及后续业务异常同样遵守日志脱敏。
        if (encrypted || decrypted) {
            request.setAttribute(
                    SoloFrameworkWebRequestUtil.PROTECTED_BODY_ATTRIBUTE, Boolean.TRUE);
            if (! available.get()) {
                throw new IErrorException(-1, "未配置 HTTP 加解密处理器");
            }
        }

        // 仅请求解密的接口无需限制其原有响应类型。
        if (! encrypted) {
            return true;
        }

        // 解析最终响应类型，为异步结果和 ResponseEntity 使用相同检查规则。
        ResolvableType type = ResolvableType.forMethodReturnType(method.getMethod());
        Class<?> raw = type.resolve(Object.class);
        Set<Class<?>> wrappers = new HashSet<>();

        // 逐层展开响应包装类型，记录已展开类型以避免循环展开。
        while (HttpEntity.class.isAssignableFrom(raw)
                || Callable.class.isAssignableFrom(raw)
                || DeferredResult.class.isAssignableFrom(raw)
                || CompletionStage.class.isAssignableFrom(raw)
                || WebAsyncTask.class.isAssignableFrom(raw)) {
            if (! wrappers.add(raw)) {
                throw new IErrorException(-5, "响应加密接口需要声明明确的 JSON 返回类型");
            }
            type = type.getGeneric(0);
            raw = type.resolve(Object.class);
        }

        // 未声明的结果和文件流无法进入既定 JSON 加密链路，在业务前拒绝。
        if (raw == Object.class
                || raw == void.class
                || Resource.class.isAssignableFrom(raw)
                || InputStream.class.isAssignableFrom(raw)
                || Reader.class.isAssignableFrom(raw)
                || StreamingResponseBody.class.isAssignableFrom(raw)
                || ResponseBodyEmitter.class.isAssignableFrom(raw)) {
            throw new IErrorException(-5, "响应加密接口需要声明明确的 JSON 返回类型");
        }

        return true;
    }

}
