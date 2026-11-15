package com.solo.framework.web.handle;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import com.solo.framework.common.function.NoArgSupplier;
import com.solo.framework.common.util.LogUtil;
import com.solo.framework.common.util.ReflectionUtils;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.web.response.SoloFrameworkWebResponseProperties;
import com.solo.framework.web.annotation.NoApiResponse;
import com.solo.framework.web.enums.ErrorCodeEnums;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.exception.IErrorHttpNoFoundException;
import com.solo.framework.web.response.ApiResponse;
import com.solo.framework.web.response.ApiResponseAbstract;
import com.solo.framework.web.util.SoloFrameworkMessageUtil;
import com.solo.framework.web.util.SoloFrameworkWebRequestUtil;
import com.solo.framework.web.wrapper.PageResponseWrapper;
import java.util.Map;
import java.util.Objects;
import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 全局返参处理 / 全局异常处理。
 */
@Slf4j
@RestControllerAdvice
public class ApiResponseAdvice implements ResponseBodyAdvice<Object>, Ordered, IApiResponseAdvice {

    @Setter(onMethod_ = {@Autowired})
    private SoloFrameworkWebResponseProperties soloFrameworkWebResponseProperties;

    private static final String REQUEST_NOT_FOUND_STATUS = "status";
    private static final String REQUEST_NOT_FOUND_ERROR = "error";
    private static final String REQUEST_NOT_FOUND_PATH = "path";
    private static final String REQUEST_NOT_FOUND_MESSAGE = "Not Found";

    /**
     * 根据响应开关、接口排除标记和文档接口类型决定是否统一包装。
     *
     * @param methodParameter 当前方法使用的 methodParameter
     * @param converterType 当前方法使用的 converterType
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean supports(
            @NonNull MethodParameter methodParameter,
            @NonNull Class<? extends HttpMessageConverter<?>> converterType) {
        return soloFrameworkWebResponseProperties.isEnabled()
                && ! hasNoApiResponseAnnotation(methodParameter)
                && ! hasSwaggerRequest(methodParameter);
    }

    /**
     * 按既有响应类型及分页配置构建统一返回对象。
     *
     * @param body 当前请求或响应正文
     * @param methodParameter 当前方法使用的 methodParameter
     * @param selectedContentType 当前方法使用的 selectedContentType
     * @param converterType 当前方法使用的 converterType
     * @param request 当前请求
     * @param response 当前响应
     * @return 按当前配置包装后的响应对象
     */
    @Override
    public Object beforeBodyWrite(
            Object body,
            @NonNull MethodParameter methodParameter,
            @NonNull MediaType selectedContentType,
            @NonNull Class<? extends HttpMessageConverter<?>> converterType,
            @NonNull ServerHttpRequest request,
            @NonNull ServerHttpResponse response) {

        // 检查请求是否404
        checkRequestHttp404(body);

        // 直接返回ApiResponse类型,不做任何处理
        if (body instanceof ApiResponseAbstract) {
            return body;
        }

        // 如果返回值是String类型，Spring将选择{org.springframework.http.converter.StringHttpMessageConverter}
        // 将其统一包装为ApiResponse对象，然后手动构建为JSON字符串后返回
        if (body instanceof String) {
            return JSON.toJSONString(ApiResponse.success(body));
        }

        // 如果返回的是Mybatis Plus Page类型，则进行分页包装
        Object wrappedBody = PageResponseWrapper.wrapIfPage(body);

        if (soloFrameworkWebResponseProperties.isWrapperPage() && wrappedBody != body) {
            return ApiResponse.success(wrappedBody);
        }

        // 其它类型: 包装为ApiResponse统一返回结果
        return ApiResponse.success(body);
    }

    /**
     * 请求接口地址错误异常捕获
     *
     * @param ex 请求接口地址错误异常
     * @return {@link com.solo.framework.web.response.ApiResponseAbstract}
     */
    @ExceptionHandler(IErrorHttpNoFoundException.class)
    public ResponseEntity<ApiResponseAbstract<Void>> handleNoHandlerFoundException(
            IErrorHttpNoFoundException ex) {
        return buildApiResponseResponseEntity(
                ex,
                ErrorCodeEnums.ERROR_REQUEST_URI_INVALID,
                HttpStatus.valueOf(soloFrameworkWebResponseProperties.getApiNotFoundCode()));
    }

    /**
     * 请求接口地址错误异常捕获
     *
     * @param ex 请求接口地址错误异常
     * @return {@link com.solo.framework.web.response.ApiResponseAbstract}
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponseAbstract<Void>> handleHttpRequestMethodNotSupportedException(
            HttpRequestMethodNotSupportedException ex) {
        return buildApiResponseResponseEntity(
                ex,
                ErrorCodeEnums.ERROR_REQUEST_WAY_INVALID,
                HttpStatus.valueOf(soloFrameworkWebResponseProperties.getApiNotFoundCode()));
    }

    /**
     * 请求参数值校验错误异常捕获(Object类型参数校验)
     *
     * @param ex 请求接口参数值校验异常
     * @return {@link com.solo.framework.web.response.ApiResponseAbstract}
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponseAbstract<Void>> handleValidationExceptions(
            MethodArgumentNotValidException ex) {
        ObjectError error = ex.getBindingResult().getAllErrors().get(0);
        FieldError fieldError = (FieldError) ex.getBindingResult().getAllErrors().get(0);

        // 获取字段注解属性kv
        Map<String, Object> attributes =
                getErrorFiledAnnotationAttributesMap(
                        () ->
                                ReflectionUtils.getFieldAnnotationsAttributes(
                                        Objects.requireNonNull(ex.getBindingResult().getTarget())
                                                .getClass(),
                                        fieldError.getField()));

        return buildApiResponseResponseEntity(
                ex,
                ErrorCodeEnums.ERROR_REQUEST_PARAMS_INVALID.getCode(),
                handlerErrorMessage(error.getDefaultMessage(), fieldError.getField(), attributes),
                HttpStatus.valueOf(soloFrameworkWebResponseProperties.getApiBadRequestCode()));
    }

    /**
     * 请求参数值校验错误异常捕获(List类型参数校验)
     *
     * @param ex 请求接口参数值校验异常
     * @return {@link com.solo.framework.web.response.ApiResponseAbstract}
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponseAbstract<Void>> handleValidationExceptions(
            ConstraintViolationException ex) {
        ConstraintViolation<?> error = ex.getConstraintViolations().stream().iterator().next();

        // 获取字段注解属性kv
        Map<String, Object> attributes =
                getErrorFiledAnnotationAttributesMap(
                        () -> error.getConstraintDescriptor().getAttributes());

        return buildApiResponseResponseEntity(
                ex,
                ErrorCodeEnums.ERROR_REQUEST_PARAMS_INVALID.getCode(),
                handlerErrorMessage(
                        error.getMessage(), error.getPropertyPath().toString(), attributes),
                HttpStatus.valueOf(soloFrameworkWebResponseProperties.getApiBadRequestCode()));
    }

    /**
     * 请求接口参数格式错误异常捕获(如@RequestParam参数未传)
     *
     * @param ex 请求接口参数错误异常
     * @return {@link com.solo.framework.web.response.ApiResponseAbstract}
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponseAbstract<Void>> handleNoHandlerFoundException(
            MissingServletRequestParameterException ex) {
        return buildApiResponseResponseEntity(
                ex,
                ErrorCodeEnums.ERROR_REQUEST_PARAMS_FORMAT_INVALID,
                HttpStatus.valueOf(soloFrameworkWebResponseProperties.getApiBadRequestCode()));
    }

    /**
     * 请求接口参数格式错误异常捕获(兜底, 如JSON Object格式传参为List格式)
     *
     * @param ex 请求接口参数错误异常
     * @return {@link com.solo.framework.web.response.ApiResponseAbstract}
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponseAbstract<Void>> handleHttpMessageNotReadableException(
            HttpMessageNotReadableException ex) {
        return buildApiResponseResponseEntity(
                ex,
                ErrorCodeEnums.ERROR_REQUEST_PARAMS_FORMAT_INVALID,
                HttpStatus.valueOf(soloFrameworkWebResponseProperties.getApiBadRequestCode()));
    }

    /**
     * 框架自定义错误异常捕获
     *
     * @param ex 框架自定义错误异常
     * @return {@link com.solo.framework.web.response.ApiResponseAbstract}
     */
    @ExceptionHandler(IErrorException.class)
    public ResponseEntity<ApiResponseAbstract<Void>> handleIErrorException(IErrorException ex) {
        return buildApiResponseResponseEntity(ex);
    }

    /**
     * 系统级别错误异常捕获
     *
     * @param ex 未捕获的其它所有错误异常,兜底处理
     * @return {@link com.solo.framework.web.response.ApiResponseAbstract}
     */
    @ExceptionHandler(Throwable.class)
    public ResponseEntity<ApiResponseAbstract<Void>> handleIErrorException(Throwable ex) {
        return buildApiResponseResponseEntity(
                ex,
                ErrorCodeEnums.ERROR,
                HttpStatus.valueOf(soloFrameworkWebResponseProperties.getApiErrorCode()));
    }

    /**
     * 判断类或方法上是否标注了${@link com.solo.framework.web.annotation.NoApiResponse}注解
     *
     * @param methodParameter 方法参数
     * @return 是否标注了注解
     */
    protected boolean hasNoApiResponseAnnotation(MethodParameter methodParameter) {
        // 方法和类型的组合注解均参与统一响应排除。
        if (methodParameter.getMethod() != null
                && AnnotatedElementUtils.hasAnnotation(
                        methodParameter.getMethod(), NoApiResponse.class)) {
            return true;
        }

        Class<?> beanType = methodParameter.getContainingClass();
        return AnnotatedElementUtils.hasAnnotation(beanType, NoApiResponse.class);
    }

    /**
     * 判断是否是Swagger请求
     *
     * @param methodParameter 方法参数
     * @return 是否是Swagger请求
     */
    protected boolean hasSwaggerRequest(@NonNull MethodParameter methodParameter) {
        return methodParameter.getContainingClass().getName().contains("springfox")
                || methodParameter.getContainingClass().getName().contains("knife4j");
    }

    /**
     * 检查请求响应是否是404
     *
     * @param body 请求响应体
     */
    protected void checkRequestHttp404(Object body) {
        if (body instanceof Map) {
            Map<?, ?> responseMap = (Map<?, ?>) body;
            Object statusObj = responseMap.get(REQUEST_NOT_FOUND_STATUS);
            Object errorObj = responseMap.get(REQUEST_NOT_FOUND_ERROR);
            Object pathObj = responseMap.get(REQUEST_NOT_FOUND_PATH);

            // 过滤静态资源请求（favicon.ico、Swagger、Knife4j等），不抛出404异常
            String path = Objects.toString(pathObj, "");
            if (SoloFrameworkWebRequestUtil.matchesExcludeUri(
                    path,
                    SoloFrameworkRuntimeInfo.INSTANCE
                            .getSoloFrameworkProperties()
                            .getWeb()
                            .getRequestLogging()
                            .getExcludeUris())) {
                return;
            }

            if (Integer.valueOf(HttpStatus.NOT_FOUND.value()).equals(statusObj)
                    && REQUEST_NOT_FOUND_MESSAGE.equals(errorObj)) {
                throw new IErrorHttpNoFoundException(
                        ErrorCodeEnums.ERROR_REQUEST_URI_INVALID.getCode(),
                        Objects.toString(errorObj, "") + ": " + Objects.toString(pathObj, ""));
            }
        }
    }

    /**
     * 构建请求响应
     *
     * @param ex 捕获到的异常类型
     * @return 请求响应体
     */
    protected ResponseEntity<ApiResponseAbstract<Void>> buildApiResponseResponseEntity(
            IErrorException ex) {
        // 受保护正文的转换失败使用固定公开提示，避免响应携带输入片段。
        return buildApiResponseResponseEntity(
                ex,
                ex.getErrorCode(),
                ex.getErrorMessage(),
                HttpStatus.valueOf(soloFrameworkWebResponseProperties.getApiErrorCode()));
    }

    /**
     * 构建请求响应
     *
     * @param ex 捕获到的异常类型
     * @param iErrorCodeEnum 错误枚举
     * @param httpStatus 请求http响应码
     * @return 请求响应体
     */
    protected ResponseEntity<ApiResponseAbstract<Void>> buildApiResponseResponseEntity(
            Throwable ex, ErrorCodeEnums iErrorCodeEnum, HttpStatus httpStatus) {
        // 受保护正文的转换失败使用固定公开提示，避免响应携带输入片段。
        return buildApiResponseResponseEntity(
                ex, iErrorCodeEnum.getCode(), iErrorCodeEnum.getMessage(), httpStatus);
    }

    /**
     * 构建请求响应
     *
     * @param ex 捕获到的异常类型
     * @param resultCode 请求响应码
     * @param message 请求响应提示信息
     * @param httpStatus 请求http响应码
     * @return 请求响应体
     */
    protected ResponseEntity<ApiResponseAbstract<Void>> buildApiResponseResponseEntity(
            Throwable ex, Integer resultCode, String message, HttpStatus httpStatus) {
        // 受保护正文的转换失败使用固定公开提示，避免响应携带输入片段。
        if (protectedBody()
                && (ex instanceof HttpMessageNotReadableException
                        || ex instanceof MethodArgumentNotValidException
                        || ex instanceof ConstraintViolationException)) {
            message = "请求正文无效";
        }

        ApiResponseAbstract<Void> apiErrorResponse = ApiResponse.error(resultCode, message, ex);
        printExceptionLog(ex);
        return new ResponseEntity<>(apiErrorResponse, httpStatus);
    }

    /**
     * 打印异常日志
     *
     * @param ex 捕获到的异常类型
     */
    protected void printExceptionLog(Throwable ex) {
        if (protectedBody()) {
            // 转换及业务异常可能包含解密正文，受保护请求只记录异常类型。
            LogUtil.log(
                    "受保护请求处理失败, exceptionType={}",
                    SoloFrameworkLoggingEnum.ERROR,
                    ex.getClass().getName());
            return;
        }

        LogUtil.log(
                "服务异常,请查看错误日志",
                ObjectUtil.defaultIfNull(getExceptionLogLevel(ex), SoloFrameworkLoggingEnum.ERROR),
                ex);
    }

    /**
     * 获取校验错误字段注解属性Map
     *
     * @param func 自定义无参消费型接口
     * @return 校验错误字段注解属性Map(k-属性名称,v-属性值)
     */
    private static Map<String, Object> getErrorFiledAnnotationAttributesMap(
            NoArgSupplier<Map<String, Object>> func) {
        return SoloFrameworkRuntimeInfo.INSTANCE
                        .getSoloFrameworkProperties()
                        .getWeb()
                        .getInternation()
                        .isEnabled()
                ? func.get()
                : MapUtil.newHashMap();
    }

    /**
     * 处理校验错误信息
     *
     * @param errorMessage 校验错误信息
     * @param fieldName 校验错误字段
     * @param attributes 校验错误字段注解属性Map(k-属性名称,v-属性值)
     * @return 处理后的校验错误信息
     */
    private String handlerErrorMessage(
            String errorMessage, String fieldName, Map<String, Object> attributes) {
        // 是否开启了国际化
        String message =
                SoloFrameworkRuntimeInfo.INSTANCE
                                .getSoloFrameworkProperties()
                                .getWeb()
                                .getInternation()
                                .isEnabled()
                        ?

                        // 消息内容国际化处理, 并且替换占位符
                        SoloFrameworkMessageUtil.getInternationPlaceholdersMessage(
                                errorMessage, attributes)
                        :
                        // 未开启国际化, 不做处理
                        errorMessage;

        // 是否需要展示校验错误字段
        return showValidFailField(fieldName) ? message + ":[" + fieldName + "]" : message;
    }

    /**
     * 判断是否需要展示校验错误字段
     *
     * @param fieldName 字段名称
     * @return 是否需要展示校验错误字段
     */
    private boolean showValidFailField(String fieldName) {
        return soloFrameworkWebResponseProperties.isShowValidFailField()
                && StrUtil.isNotBlank(fieldName);
    }

    /**
     * 声明当前组件参与 Spring 排序时的执行优先级。
     *
     * @return Spring 排序使用的优先级数值
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
    /**
     * 判断当前请求是否携带受保护正文标记。
     *
     * @return 当前请求需要错误日志脱敏时返回 true
     */
    private boolean protectedBody() {
        Object attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes
                && Boolean.TRUE.equals(
                        ((ServletRequestAttributes) attributes)
                                .getRequest()
                                .getAttribute(
                                        SoloFrameworkWebRequestUtil.PROTECTED_BODY_ATTRIBUTE));
    }

}
