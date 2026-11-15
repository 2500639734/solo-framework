package com.solo.framework.web.validation.enumd;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * 验证枚举字段与字符串两种匹配方式。
 */
public class EnumPatternValidatorTest {

    /**
     * 非空字段按 getter 原值比较，空白字段按枚举字符串比较。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void supportsFieldAndStringModes() throws Exception {
        // 准备测试数据和依赖。
        EnumPatternValidator field = validator("field");

        // 验证返回值、状态及依赖调用。
        assertTrue(field.isValid(1, null));
        assertFalse(field.isValid("1", null));
        assertTrue(field.isValid(null, null));

        // 准备测试数据和依赖。
        EnumPatternValidator name = validator("name");

        // 验证返回值、状态及依赖调用。
        assertTrue(name.isValid("custom", null));
        assertFalse(name.isValid("ONE", null));
    }

    /**
     * 根据测试字段上的注解创建校验器。
     *
     * @param fieldName 目标字段名称
     * @return 按测试字段注解初始化的枚举校验器
     * @throws Exception 当前操作无法完成时抛出
     */
    private EnumPatternValidator validator(String fieldName) throws Exception {
        // 准备测试数据和依赖。
        EnumPatternValidator validator = new EnumPatternValidator();

        // 执行当前场景。
        validator.initialize(
                Values.class.getDeclaredField(fieldName).getAnnotation(EnumPattern.class));
        return validator;
    }

    /**
     * 提供两种枚举校验模式的注解载体。
     */
    private static class Values {

        @EnumPattern(type = Example.class, fieldName = "code")
        private Integer field;

        @EnumPattern(type = Example.class, fieldName = " ")
        private String name;

    }

    /**
     * 用于字段匹配与字符串匹配的测试枚举。
     */
    public enum Example {

        ONE;

        /**
         * 获取错误码。
         *
         * @return 测试或业务契约声明的错误码
         */
        public int getCode() {
            // 执行当前场景。
            return 1;
        }

        /**
         * 返回用于当前枚举或测试模型比较的文本表示。
         *
         * @return 枚举声明的匹配文本
         */
        @Override
        public String toString() {
            // 执行当前场景。
            return "custom";
        }

    }

}
