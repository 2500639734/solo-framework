package com.solo.framework.common.util;

import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import lombok.extern.slf4j.Slf4j;

/**
 * 按框架日志级别输出消息和异常的工具。
 */
@Slf4j
public class LogUtil {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private LogUtil() {}

    /**
     * 按指定日志级别输出消息，按重载选择格式化参数或异常。
     *
     * @param message 响应或日志提示
     * @param loggingEnum 输出日志级别
     */
    public static void log(String message, SoloFrameworkLoggingEnum loggingEnum) {
        logMessage(loggingEnum, message);
    }

    /**
     * 按指定日志级别输出消息，按重载选择格式化参数或异常。
     *
     * @param message 响应或日志提示
     * @param loggingEnum 输出日志级别
     * @param args 调用参数或日志占位参数
     */
    public static void log(String message, SoloFrameworkLoggingEnum loggingEnum, Object... args) {
        logMessage(loggingEnum, message, args);
    }

    /**
     * 按指定日志级别输出消息，按重载选择格式化参数或异常。
     *
     * @param message 响应或日志提示
     * @param loggingEnum 输出日志级别
     * @param ex 待处理异常
     */
    public static void log(String message, SoloFrameworkLoggingEnum loggingEnum, Throwable ex) {
        logMessage(loggingEnum, message, ex);
    }

    /**
     * 检查日志级别并委托底层日志实现输出消息。
     *
     * @param loggingEnum 输出日志级别
     * @param message 响应或日志提示
     * @param args 调用参数或日志占位参数
     */
    private static void logMessage(
            SoloFrameworkLoggingEnum loggingEnum, String message, Object... args) {
        // 仅在对应级别开启时委托底层日志，维持当前消息及异常输出约定。
        switch (loggingEnum) {
            case TRACE:
                if (log.isTraceEnabled()) {
                    log.trace(message, args);
                }
                break;
            case DEBUG:
                if (log.isDebugEnabled()) {
                    log.debug(message, args);
                }
                break;
            case WARN:
                if (log.isWarnEnabled()) {
                    log.warn(message, args);
                }
                break;
            case ERROR:
                if (log.isErrorEnabled()) {
                    log.error(message, args);
                }
                break;

            default:
                if (log.isInfoEnabled()) {
                    log.info(message, args);
                }
        }
    }

    /**
     * 检查日志级别并委托底层日志实现输出消息。
     *
     * @param loggingEnum 输出日志级别
     * @param message 响应或日志提示
     * @param ex 待处理异常
     */
    private static void logMessage(
            SoloFrameworkLoggingEnum loggingEnum, String message, Throwable ex) {
        // 仅在对应级别开启时委托底层日志，维持当前消息及异常输出约定。
        switch (loggingEnum) {
            case TRACE:
                if (log.isTraceEnabled()) {
                    log.trace(message, ex);
                }
                break;
            case DEBUG:
                if (log.isDebugEnabled()) {
                    log.debug(message, ex);
                }
                break;
            case WARN:
                if (log.isWarnEnabled()) {
                    log.warn(message, ex);
                }
                break;
            case ERROR:
                if (log.isErrorEnabled()) {
                    log.error(message, ex);
                }
                break;
            default:
                if (log.isInfoEnabled()) {
                    log.info(message, ex);
                }
        }
    }

}
