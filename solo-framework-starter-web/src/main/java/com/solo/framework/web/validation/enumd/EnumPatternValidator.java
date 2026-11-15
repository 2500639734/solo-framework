package com.solo.framework.web.validation.enumd;

import cn.hutool.core.util.StrUtil;
import com.solo.framework.common.util.ReflectionUtils;
import java.util.Objects;
import javax.validation.ConstraintValidator;
import javax.validation.ConstraintValidatorContext;

/**
 * 自定义枚举校验注解实现。
 */
public class EnumPatternValidator implements ConstraintValidator<EnumPattern, Object> {

    private EnumPattern annotation;;

    /**
     * 使用传入的启动数据初始化当前组件。
     *
     * @param annotation 待解析的校验注解
     */
    @Override
    public void initialize(EnumPattern annotation) {
        ConstraintValidator.super.initialize(annotation);
        this.annotation = annotation;
    }

    /**
     * 按已初始化的枚举规则判断输入是否可接受。
     *
     * @param value 待处理的值
     * @param constraintValidatorContext 标准校验上下文
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean isValid(Object value, ConstraintValidatorContext constraintValidatorContext) {
        // 为空默认校验成功，如需校验为空，请设置@NotBlank注解
        if (Objects.isNull(value)) {
            return true;
        }

        return checkEnumValue(value);
    }

    /**
     * 按指定字段或枚举字符串匹配输入值。
     *
     * @param value 待校验的非空值
     * @return 是否存在匹配的枚举项
     */
    private boolean checkEnumValue(Object value) {
        // 按声明的枚举字段或枚举文本逐项查找匹配值。
        String fieldName = annotation.fieldName();

        for (Object e : annotation.type().getEnumConstants()) {
            if (StrUtil.isBlank(fieldName)
                    ? value.toString().equals(e.toString())
                    : value.equals(ReflectionUtils.invokeGetter(e, fieldName))) {
                return true;
            }
        }

        return false;
    }

}
