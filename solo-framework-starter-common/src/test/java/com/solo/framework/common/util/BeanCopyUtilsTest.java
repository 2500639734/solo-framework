package com.solo.framework.common.util;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * 验证对象复制的空值、忽略字段、顺序和构造异常行为。
 */
public class BeanCopyUtilsTest {

    /**
     * 空列表通过正常入口返回新的可变结果。
     */
    @Test
    public void returnsMutableCopyOfEmptyList() {
        java.util.List<Object> copied =
                BeanCopyUtils.copyList(java.util.Collections.emptyList(), Object.class);
        copied.add(new Object());
        assertEquals(1, copied.size());
    }

    /**
     * 同名字段复制，指定字段保持目标默认值。
     */
    @Test
    public void copiesAndIgnoresFields() {
        // 准备测试数据和依赖。
        Sample source = new Sample();

        // 执行当前场景。
        source.setName("name");
        source.setValue("value");

        // 准备测试数据和依赖。
        Sample target = BeanCopyUtils.copyObject(source, Sample.class, "value");

        // 验证返回值、状态及依赖调用。
        assertNotSame(source, target);
        assertEquals("name", target.getName());
        assertNull(target.getValue());
    }

    /**
     * 空源、空列表和列表中的空元素保持项目当前语义。
     */
    @Test
    public void handlesNullAndPreservesOrder() {
        // 验证返回值、状态及依赖调用。
        assertNotNull(BeanCopyUtils.copyObject(null, Sample.class));

        // 准备测试数据和依赖。
        List<Sample> empty = BeanCopyUtils.copyList(null, Sample.class);

        // 执行当前场景。
        empty.add(new Sample());

        // 准备测试数据和依赖。
        Sample source = new Sample();

        // 执行当前场景。
        source.setName("first");

        // 准备测试数据和依赖。
        List<Sample> result = BeanCopyUtils.copyList(Arrays.asList(source, null), Sample.class);

        // 验证返回值、状态及依赖调用。
        assertEquals(2, result.size());
        assertEquals("first", result.get(0).getName());
        assertNotNull(result.get(1));
        assertNull(result.get(1).getName());
    }

    /**
     * 构造器不可访问时保留异常类型和消息。
     */
    @Test
    public void reportsConstructionFailure() {
        // 执行当前场景，并在结束后清理测试资源。
        try {
            BeanCopyUtils.copyObject(null, NoDefaultConstructor.class);
            fail("应报告构造失败");
        } catch (RuntimeException e) {
            assertEquals("创建目标对象实例失败", e.getMessage());
            assertNotNull(e.getCause());
        }
    }

    /**
     * 用于对象复制的同名属性测试模型。
     */
    public static class Sample {

        private String name;
        private String value;

        /**
         * 获取名称。
         *
         * @return 当前模型的名称
         */
        public String getName() {
            // 执行当前场景。
            return name;
        }

        /**
         * 设置名称。
         *
         * @param name 目标名称
         */
        public void setName(String name) {
            // 执行当前场景。
            this.name = name;
        }

        /**
         * 获取属性值。
         *
         * @return 当前模型的属性值
         */
        public String getValue() {
            // 执行当前场景。
            return value;
        }

        /**
         * 设置属性值。
         *
         * @param value 待处理的值
         */
        public void setValue(String value) {
            // 执行当前场景。
            this.value = value;
        }

    }

    /**
     * 缺少无参构造器的复制失败测试模型。
     */
    public static class NoDefaultConstructor {

        /**
         * 使用调用方提供的参数创建当前适配器或数据对象。
         *
         * @param ignored 构造器占位参数
         */
        public NoDefaultConstructor(String ignored) {}

    }

}
