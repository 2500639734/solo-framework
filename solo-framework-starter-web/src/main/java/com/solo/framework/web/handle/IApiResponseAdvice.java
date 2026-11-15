package com.solo.framework.web.handle;

import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.exception.IErrorHttpNoFoundException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;

/**
 * 异常类型与日志级别的映射扩展契约。
 */
public interface IApiResponseAdvice {

    Map<Class<? extends Throwable>, SoloFrameworkLoggingEnum> exceptionHandlerLogLevel =
            new HashMap<Class<? extends Throwable>, SoloFrameworkLoggingEnum>() {

                private static final long serialVersionUID = 1L;

                {
                    put(HttpMessageNotReadableException.class, SoloFrameworkLoggingEnum.WARN);
                    put(MethodArgumentNotValidException.class, SoloFrameworkLoggingEnum.WARN);
                    put(IErrorHttpNoFoundException.class, SoloFrameworkLoggingEnum.WARN);
                    put(IErrorException.class, SoloFrameworkLoggingEnum.WARN);
                    put(RuntimeException.class, SoloFrameworkLoggingEnum.ERROR);
                    put(Exception.class, SoloFrameworkLoggingEnum.ERROR);
                }

            };

    /**
     * 为指定异常类型保存日志级别映射。
     *
     * @param exClass 异常类型
     * @param loggingEnum 输出日志级别
     */
    default void putExceptionLogLevel(
            Class<? extends Throwable> exClass, SoloFrameworkLoggingEnum loggingEnum) {
        exceptionHandlerLogLevel.put(exClass, loggingEnum);
    }

    /**
     * 读取指定异常类型的日志级别，未配置时返回空。
     *
     * @param exClass 异常类型
     * @return 已配置的日志级别，未配置时为空
     */
    default SoloFrameworkLoggingEnum getExceptionLogLevel(Class<? extends Throwable> exClass) {
        return exceptionHandlerLogLevel.get(exClass);
    }

    /**
     * 为指定异常类型保存日志级别映射。
     *
     * @param ex 待处理异常
     * @param loggingEnum 输出日志级别
     */
    default void putExceptionLogLevel(Throwable ex, SoloFrameworkLoggingEnum loggingEnum) {
        exceptionHandlerLogLevel.put(ex.getClass(), loggingEnum);
    }

    /**
     * 读取指定异常类型的日志级别，未配置时返回空。
     *
     * @param ex 待处理异常
     * @return 已配置的日志级别，未配置时为空
     */
    default SoloFrameworkLoggingEnum getExceptionLogLevel(Throwable ex) {
        return exceptionHandlerLogLevel.get(ex.getClass());
    }

}
