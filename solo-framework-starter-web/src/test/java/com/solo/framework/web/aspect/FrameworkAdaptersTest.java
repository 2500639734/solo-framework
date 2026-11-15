package com.solo.framework.web.aspect;

import static org.junit.Assert.*;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.solo.framework.core.context.SoloFrameworkContextHolder;
import com.solo.framework.web.enums.IErrorCode;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.serializer.FlexibleLocalDateTimeDeserializer;
import com.solo.framework.web.util.ValidatorUtils;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Collections;
import javax.validation.constraints.NotBlank;
import org.junit.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

/**
 * 验证可选限流代理、校验入口和多格式日期读取。
 */
public class FrameworkAdaptersTest {

    /**
     * 两种序列化器均通过显式注解兼容来源项目的三种格式。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void readsDeclaredDateFormats() throws Exception {
        // 执行当前场景。
        for (String value :
                new String[] {
                    "2026-01-02 03:04:05", "2026-01-02 03:04:05.000", "2026-01-02 03:04:05:000"
                }) {
            String text = "{\"time\":\"" + value + "\"}";
            LocalDateTime expected = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
            assertEquals(expected, new ObjectMapper().readValue(text, Dates.class).time);
            assertEquals(expected, JSON.parseObject(text, Dates.class).time);
        }

        // 执行当前场景，并在结束后清理测试资源。
        try {
            new ObjectMapper().readValue("{\"time\":\"invalid\"}", Dates.class);
            fail("应拒绝未声明格式");
        } catch (com.fasterxml.jackson.databind.JsonMappingException expected) {
            assertTrue(expected.getOriginalMessage().contains("时间格式"));
        }
    }

    /**
     * Validator 在调用时解析容器，条件异常保留无参数消息原文。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void validatesLazilyAndPreservesMessages() throws Exception {
        // 准备测试数据和依赖。
        IErrorCode error =
                new IErrorCode() {

                    /**
                     * 获取错误码。
                     *
                     * @return 测试或业务契约声明的错误码
                     */
                    public Integer getCode() {
                        // 执行当前场景。
                        return 42;
                    }

                    /**
                     * 获取错误提示。
                     *
                     * @return 测试错误契约的消息模板
                     */
                    public String getMessage() {
                        // 执行当前场景。
                        return "it's invalid";
                    }

                };

        // 执行当前场景。
        ValidatorUtils.isTrue(false, error);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            ValidatorUtils.isEmpty(Collections.emptyList(), error);
            fail("应抛出指定异常");
        } catch (IErrorException expected) {
            assertEquals(42, expected.getErrorCode());
            assertEquals("it's invalid", expected.getErrorMessage());
        }

        // 准备测试数据和依赖。
        ApplicationContext previous = SoloFrameworkContextHolder.getApplicationContext();
        Field field = SoloFrameworkContextHolder.class.getDeclaredField("applicationContext");

        // 执行当前场景。
        field.setAccessible(true);

        // 准备测试数据和依赖。
        GenericApplicationContext context = new GenericApplicationContext();
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();

        // 执行当前场景，并在结束后清理测试资源。
        try {
            validator.afterPropertiesSet();
            context.getBeanFactory().registerSingleton("validator", validator);
            context.refresh();
            field.set(null, context);
            try {
                ValidatorUtils.validate(new Input());
                fail("应报告非空校验");
            } catch (IErrorException expected) {
                assertEquals(-5, expected.getErrorCode());
            }
        } finally {
            field.set(null, previous);
            context.close();
            validator.close();
        }
    }

    /**
     * 显式选择两种日期读取器的测试模型。
     */
    public static class Dates {

        @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class)
        @JSONField(deserializeUsing = FlexibleLocalDateTimeDeserializer.class)
        public LocalDateTime time;

    }

    /**
     * 声明非空约束的校验测试输入。
     */
    public static class Input {

        @NotBlank public String name;

    }

}
