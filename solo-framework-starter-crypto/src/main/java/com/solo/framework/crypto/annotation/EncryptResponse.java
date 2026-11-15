package com.solo.framework.crypto.annotation;

import com.solo.framework.web.annotation.NoApiResponse;
import com.solo.framework.web.annotation.NoRequestLogging;
import java.lang.annotation.*;

/**
 * 选择 HTTP 加密协议并排除接口正文日志，类级标注作用于全部方法。
 */
@Documented
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@NoRequestLogging
@NoApiResponse
public @interface EncryptResponse {

}
