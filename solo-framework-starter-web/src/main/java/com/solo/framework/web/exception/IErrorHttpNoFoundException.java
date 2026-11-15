package com.solo.framework.web.exception;

import lombok.Getter;

/**
 * 表示请求地址无效的框架业务异常。
 */
@Getter
public class IErrorHttpNoFoundException extends IErrorException {

    private static final long serialVersionUID = 1L;

    /**
     * 根据错误契约、消息及可选原因构建业务异常。
     *
     * @param errorCode 业务错误码
     * @param errorMessage 业务错误提示
     */
    public IErrorHttpNoFoundException(int errorCode, String errorMessage) {
        super(errorCode, errorMessage);
    }

}
