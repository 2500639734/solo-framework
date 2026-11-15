package com.solo.framework.web.response;

import com.solo.framework.core.context.SoloFrameworkTraceIdContextHolder;
import com.solo.framework.web.enums.ErrorCodeEnums;
import com.solo.framework.web.enums.IErrorCode;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.util.SoloFrameworkMessageUtil;
import io.swagger.annotations.ApiModel;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;
import lombok.NonNull;
import lombok.experimental.Accessors;

/**
 * 统一响应对象及成功、失败响应构建入口。
 *
 * @param <T> 当前模型或处理结果的数据类型
 */
@ApiModel(description = "Api响应结果")
@Accessors(chain = true)
public class ApiResponse<T> extends ApiResponseAbstract<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 委托统一工厂构建成功响应。
     *
     * @param data 业务数据
     * @return 包含业务状态和数据的成功响应
     */
    @Override
    protected ApiResponseAbstract<T> successResponse(T data) {
        return ApiResponse.success(data);
    }

    /**
     * 委托统一工厂构建成功响应。
     *
     * @param iErrorCode 错误契约
     * @param data 业务数据
     * @return 包含业务状态和数据的成功响应
     */
    @Override
    protected ApiResponseAbstract<T> successResponse(@NonNull IErrorCode iErrorCode, T data) {
        return ApiResponse.success(iErrorCode, data);
    }

    /**
     * 委托统一工厂构建成功响应。
     *
     * @param code 响应状态码
     * @param message 响应或日志提示
     * @param data 业务数据
     * @return 包含业务状态和数据的成功响应
     */
    @Override
    protected ApiResponseAbstract<T> successResponse(
            @NonNull int code, @NonNull String message, T data) {
        return ApiResponse.success(code, message, data);
    }

    /**
     * 委托统一工厂构建失败响应。
     *
     * @param iErrorCode 错误契约
     * @param exception 响应关联异常
     * @return 包含业务状态及异常元信息的失败响应
     */
    @Override
    protected ApiResponseAbstract<T> errorResponse(
            @NonNull IErrorCode iErrorCode, Throwable exception) {
        return ApiResponse.error(iErrorCode, exception);
    }

    /**
     * 委托统一工厂构建失败响应。
     *
     * @param code 响应状态码
     * @param message 响应或日志提示
     * @param exception 响应关联异常
     * @return 包含业务状态及异常元信息的失败响应
     */
    @Override
    protected ApiResponseAbstract<T> errorResponse(
            @NonNull int code, @NonNull String message, Throwable exception) {
        return ApiResponse.error(code, message, exception);
    }

    /**
     * 委托统一工厂构建失败响应。
     *
     * @param code 响应状态码
     * @param message 响应或日志提示
     * @param data 业务数据
     * @param exception 响应关联异常
     * @return 包含业务状态及异常元信息的失败响应
     */
    @Override
    protected ApiResponseAbstract<T> errorResponse(
            @NonNull int code, @NonNull String message, T data, Throwable exception) {
        return ApiResponse.error(code, message, data, exception);
    }

    /**
     * 按调用方提供的状态、数据和异常构建统一响应。
     *
     * @param code 响应状态码
     * @param message 响应或日志提示
     * @param data 业务数据
     * @param exception 响应关联异常
     * @return 当前响应契约构建的统一响应
     */
    @Override
    protected ApiResponseAbstract<T> buildResponse(
            @NonNull int code, @NonNull String message, T data, Throwable exception) {
        return ApiResponse.buildApiResponse(code, message, data, exception);
    }

    /**
     * 按指定错误契约和业务数据创建成功响应。
     *
     * @param <T> 响应数据类型
     * @param data 业务数据
     * @return 包含业务状态和数据的成功响应
     */
    public static <T> ApiResponse<T> success(T data) {
        return success(ErrorCodeEnums.SUCCESS, data);
    }

    /**
     * 按指定错误契约和业务数据创建成功响应。
     *
     * @param <T> 响应数据类型
     * @param iErrorCode 错误契约
     * @param data 业务数据
     * @return 包含业务状态和数据的成功响应
     */
    public static <T> ApiResponse<T> success(@NonNull IErrorCode iErrorCode, T data) {
        return success(iErrorCode.getCode(), iErrorCode.getMessage(), data);
    }

    /**
     * 按指定错误契约和业务数据创建成功响应。
     *
     * @param <T> 响应数据类型
     * @param code 响应状态码
     * @param message 响应或日志提示
     * @param data 业务数据
     * @return 包含业务状态和数据的成功响应
     */
    public static <T> ApiResponse<T> success(@NonNull int code, @NonNull String message, T data) {
        return buildApiResponse(code, message, data, null);
    }

    /**
     * 按指定错误契约、业务数据及异常创建失败响应。
     *
     * @param <T> 响应数据类型
     * @param iErrorCode 错误契约
     * @param exception 响应关联异常
     * @return 包含业务状态及异常元信息的失败响应
     */
    public static <T> ApiResponse<T> error(@NonNull IErrorCode iErrorCode, Throwable exception) {
        return error(iErrorCode.getCode(), iErrorCode.getMessage(), exception);
    }

    /**
     * 按指定错误契约、业务数据及异常创建失败响应。
     *
     * @param <T> 响应数据类型
     * @param code 响应状态码
     * @param message 响应或日志提示
     * @param exception 响应关联异常
     * @return 包含业务状态及异常元信息的失败响应
     */
    public static <T> ApiResponse<T> error(
            @NonNull int code, @NonNull String message, Throwable exception) {
        return error(code, message, null, exception);
    }

    /**
     * 按指定错误契约、业务数据及异常创建失败响应。
     *
     * @param <T> 响应数据类型
     * @param code 响应状态码
     * @param message 响应或日志提示
     * @param data 业务数据
     * @param exception 响应关联异常
     * @return 包含业务状态及异常元信息的失败响应
     */
    public static <T> ApiResponse<T> error(
            @NonNull int code, @NonNull String message, T data, Throwable exception) {
        return buildApiResponse(code, message, data, exception);
    }

    /**
     * 填充业务状态、数据、链路标识、时间戳及异常元信息。
     *
     * @param <T> 响应数据类型
     * @param code 响应状态码
     * @param message 响应或日志提示
     * @param data 业务数据
     * @param exception 响应关联异常
     * @return 已填充业务字段、链路及时间元信息的统一响应
     */
    private static <T> ApiResponse<T> buildApiResponse(
            @NonNull int code, @NonNull String message, T data, Throwable exception) {
        // 先填充公开业务状态和数据，再附加链路及时间元信息。
        ApiResponse<T> response = new ApiResponse<>();
        response.setCode(code);
        response.setMessage(SoloFrameworkMessageUtil.getInternationMessage(message, message));
        response.setData(data);
        response.setTraceId(SoloFrameworkTraceIdContextHolder.getTraceId());
        response.setTimestamp(
                LocalDateTime.now().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());

        if (Objects.nonNull(exception)) {
            response.setException(exception);
            response.setExceptionClass(exception.getClass().getName());
            if (exception instanceof IErrorException) {
                response.setExceptionMessage(((IErrorException) exception).getErrorMessage());
            } else {
                response.setExceptionMessage(exception.getMessage());
            }
        }

        // 异常细节按响应模型中的序列化排除约定保存。
        return response;
    }

}
