package com.solo.framework.web.annotation;

import java.lang.annotation.*;

/**
 * 从 HTTP 请求与响应的日志副本中排除字段，支持字段及 getter。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD})
public @interface NoRequestLoggingField {

}
