package com.solo.framework.web.exception;

import com.solo.framework.web.enums.IErrorCode;
import java.text.MessageFormat;
import java.util.Objects;
import lombok.Getter;

/**
 * 携带业务错误码和消息的统一异常。
 */
@Getter
public class IErrorException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * 异常错误码
     */
    private final int errorCode;

    /**
     * 异常错误信息
     */
    private final String errorMessage;

    /**
     * 根据错误契约、消息及可选原因构建业务异常。
     *
     * @param errorCode 业务错误码
     * @param errorMessage 业务错误提示
     */
    public IErrorException(int errorCode, String errorMessage) {
        // 将公开错误消息交给异常基类，并保留独立业务错误字段。
        super(errorMessage);
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    /**
     * 根据错误契约、消息及可选原因构建业务异常。
     *
     * @param errorCode 业务错误码
     * @param errorMessage 业务错误提示
     * @param cause 原因异常
     */
    public IErrorException(int errorCode, String errorMessage, Throwable cause) {
        // 将公开错误消息交给异常基类，并保留独立业务错误字段。
        this(errorCode, errorMessage);
        initCauseIfNoneNull(cause);
    }

    /**
     * 根据错误契约、消息及可选原因构建业务异常。
     *
     * @param iErrorCode 错误契约
     */
    public IErrorException(IErrorCode iErrorCode) {
        // 将公开错误消息交给异常基类，并保留独立业务错误字段。
        this(iErrorCode.getCode(), iErrorCode.getMessage());
    }

    /**
     * 根据错误契约、消息及可选原因构建业务异常。
     *
     * @param iErrorCode 错误契约
     * @param cause 原因异常
     */
    public IErrorException(IErrorCode iErrorCode, Throwable cause) {
        // 将公开错误消息交给异常基类，并保留独立业务错误字段。
        this(iErrorCode);
        initCauseIfNoneNull(cause);
    }

    /**
     * 根据错误契约、消息及可选原因构建业务异常。
     *
     * @param iErrorCode 错误契约
     * @param msgArgs 错误消息格式化参数
     */
    public IErrorException(IErrorCode iErrorCode, Object... msgArgs) {
        // 将公开错误消息交给异常基类，并保留独立业务错误字段。
        this(iErrorCode, null, msgArgs);
    }

    /**
     * 根据错误契约、消息及可选原因构建业务异常。
     *
     * @param iErrorCode 错误契约
     * @param cause 原因异常
     * @param msgArgs 错误消息格式化参数
     */
    public IErrorException(IErrorCode iErrorCode, Throwable cause, Object... msgArgs) {
        // 将公开错误消息交给异常基类，并保留独立业务错误字段。
        this(iErrorCode.getCode(), MessageFormat.format(iErrorCode.getMessage(), msgArgs), cause);
    }

    /**
     * 仅在调用方提供原因异常时保存异常链。
     *
     * @param cause 原因异常
     */
    private void initCauseIfNoneNull(Throwable cause) {
        if (Objects.nonNull(cause)) {
            initCause(cause);
        }
    }

}
