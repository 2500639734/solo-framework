package com.solo.framework.web.util;

import com.solo.framework.core.context.SoloFrameworkContextHolder;
import com.solo.framework.web.enums.ErrorCodeEnums;
import com.solo.framework.web.enums.IErrorCode;
import com.solo.framework.web.exception.IErrorException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import javax.validation.ConstraintViolation;
import javax.validation.Validator;

/**
 * 基于框架错误契约的参数校验和条件异常。
 */
public final class ValidatorUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private ValidatorUtils() {}

    /**
     * 按指定分组校验对象，失败时抛出参数校验业务异常。
     *
     * @param <T> 数据类型
     * @param object 当前待序列化对象
     * @param groups 待执行的校验分组
     */
    public static <T> void validate(T object, Class<?>... groups) {
        Set<ConstraintViolation<T>> violations =
                SoloFrameworkContextHolder.getBean(Validator.class).validate(object, groups);

        if (! violations.isEmpty()) {
            throw new IErrorException(
                    ErrorCodeEnums.ERROR_REQUEST_PARAMS_INVALID.getCode(),
                    violations.iterator().next().getMessage());
        }
    }

    /**
     * 条件为真时抛出指定业务异常，支持错误消息占位参数。
     *
     * @param condition 触发业务异常的条件
     * @param error 业务错误契约
     * @param messageArgs 错误消息格式化参数
     */
    public static void isTrue(boolean condition, IErrorCode error, Object... messageArgs) {
        if (condition) {
            if (messageArgs == null || messageArgs.length == 0) {
                throw new IErrorException(error);
            }
            throw new IErrorException(error, messageArgs);
        }
    }

    /**
     * 条件为假时抛出指定业务异常。
     *
     * @param condition 触发业务异常的条件
     * @param error 业务错误契约
     * @param messageArgs 错误消息格式化参数
     */
    public static void isFalse(boolean condition, IErrorCode error, Object... messageArgs) {
        isTrue(! condition, error, messageArgs);
    }

    /**
     * 对象为空时抛出指定业务异常。
     *
     * @param value 待处理的值
     * @param error 业务错误契约
     * @param messageArgs 错误消息格式化参数
     */
    public static void isNull(Object value, IErrorCode error, Object... messageArgs) {
        isTrue(value == null, error, messageArgs);
    }

    /**
     * 字符串为空白时抛出指定业务异常。
     *
     * @param value 待处理的值
     * @param error 业务错误契约
     * @param messageArgs 错误消息格式化参数
     */
    public static void isBlank(String value, IErrorCode error, Object... messageArgs) {
        isTrue(value == null || value.trim().isEmpty(), error, messageArgs);
    }

    /**
     * 集合为空时抛出指定业务异常。
     *
     * @param value 待处理的值
     * @param error 业务错误契约
     * @param messageArgs 错误消息格式化参数
     */
    public static void isEmpty(Collection<?> value, IErrorCode error, Object... messageArgs) {
        isTrue(value == null || value.isEmpty(), error, messageArgs);
    }

    /**
     * Map 为空时抛出指定业务异常。
     *
     * @param value 待处理的值
     * @param error 业务错误契约
     * @param messageArgs 错误消息格式化参数
     */
    public static void isEmpty(Map<?, ?> value, IErrorCode error, Object... messageArgs) {
        isTrue(value == null || value.isEmpty(), error, messageArgs);
    }

}
