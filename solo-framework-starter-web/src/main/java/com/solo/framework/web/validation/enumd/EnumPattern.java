package com.solo.framework.web.validation.enumd;

import static java.lang.annotation.ElementType.*;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import javax.validation.Constraint;
import javax.validation.Payload;

/**
 * 自定义枚举校验。
 */
@Documented
@Target({METHOD, FIELD, ANNOTATION_TYPE, CONSTRUCTOR, PARAMETER, TYPE_USE})
@Retention(RUNTIME)
@Repeatable(EnumPattern.List.class)
@Constraint(validatedBy = {EnumPatternValidator.class})
public @interface EnumPattern {

    /**
     * 需要校验的枚举类型
     *
     * @return 需要参与校验的枚举类型
     */
    Class<? extends Enum<?>> type();

    /**
     * 枚举类型校验值字段名称 非空时需确保该字段实现了 getter 方法；空白时比较枚举的 toString()。
     *
     * @return 用于匹配的枚举字段名称
     */
    String fieldName();

    /**
     * 声明校验失败时的默认提示。
     *
     * @return 枚举值校验失败时的提示
     */
    String message() default "输入值不在枚举范围内";

    /**
     * 声明本约束参与的校验分组。
     *
     * @return 本约束参与的校验分组
     */
    Class<?>[] groups() default {};

    /**
     * 声明标准 Bean Validation 扩展负载。
     *
     * @return 标准校验扩展负载类型集合
     */
    Class<? extends Payload>[] payload() default {};

    /**
     * 支持在同一位置重复声明枚举校验约束。
     */
    @Documented
    @Target({METHOD, FIELD, ANNOTATION_TYPE, CONSTRUCTOR, PARAMETER, TYPE_USE})
    @Retention(RUNTIME)
    @interface List {

        /**
         * 声明可重复枚举校验约束的集合。
         *
         * @return 当前位置声明的枚举校验约束数组
         */
        EnumPattern[] value();

    }

}
