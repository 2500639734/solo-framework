package com.solo.framework.web.annotation;

import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.solo.framework.web.serializer.SensitiveFormatSerializer;
import java.lang.annotation.*;

/**
 * 字符串字段的前后保留脱敏规则。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD})
@JacksonAnnotationsInside
@JsonSerialize(using = SensitiveFormatSerializer.class)
public @interface SensitiveFormat {

    /**
     * 前部保留的字符数。
     *
     * @return 当前操作返回的数值结果
     */
    int prefixKeep() default 4;
    /**
     * 尾部保留的字符数。
     *
     * @return 当前操作返回的数值结果
     */
    int suffixKeep() default 4;
    /**
     * 遮盖字符。
     *
     * @return 填充遮盖区间的字符
     */
    char maskChar() default '*';

}
