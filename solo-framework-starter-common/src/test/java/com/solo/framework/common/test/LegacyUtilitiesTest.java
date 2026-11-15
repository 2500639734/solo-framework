package com.solo.framework.common.test;

import static org.junit.Assert.*;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import com.solo.framework.common.util.LogUtil;
import com.solo.framework.common.util.ReflectionUtils;
import java.lang.annotation.*;
import java.util.Map;
import org.junit.Test;
import org.slf4j.LoggerFactory;

/**
 * 验证既有日志级别、异常输出及多级属性反射入口。
 */
public class LegacyUtilitiesTest {

    /**
     * 每种级别的普通消息、占位符和异常均只输出一次，并遵守日志阈值。
     */
    @Test
    public void logsOnceAtEveryEnabledLevel() {
        Logger logger = (Logger) LoggerFactory.getLogger(LogUtil.class);
        Level previous = logger.getLevel();
        ListAppender<ILoggingEvent> records = new ListAppender<>();
        records.start();
        logger.addAppender(records);
        try {
            for (SoloFrameworkLoggingEnum level : SoloFrameworkLoggingEnum.values()) {
                logger.setLevel(Level.TRACE);
                records.list.clear();
                Throwable failure = new IllegalStateException("测试异常");
                LogUtil.log("普通消息", level);
                LogUtil.log("参数 {}", level, "value");
                LogUtil.log("异常消息", level, failure);

                // 异常重载只应产生一个事件，同时保留对应堆栈。
                assertEquals(level.name(), 3, records.list.size());
                assertEquals("参数 value", records.list.get(1).getFormattedMessage());
                assertNotNull(records.list.get(2).getThrowableProxy());
                assertEquals(level.name(), records.list.get(2).getLevel().toString());
                logger.setLevel(Level.OFF);
                LogUtil.log("关闭消息", level);
                LogUtil.log("关闭异常", level, failure);
                assertEquals(3, records.list.size());
            }
        } finally {
            logger.detachAppender(records);
            records.stop();
            logger.setLevel(previous);
        }
    }

    /**
     * 公开字段注解可读取，缺失字段及不可访问注解按既有约定返回空集合。
     */
    @Test
    public void readsAnnotationsAndHandlesUnavailableFields() {
        Map<String, Object> attributes =
                ReflectionUtils.getFieldAnnotationsAttributes(Model.class, "name");
        assertEquals("label", attributes.get("value"));
        assertTrue(ReflectionUtils.getFieldAnnotationsAttributes(Model.class, "missing").isEmpty());
        assertTrue(ReflectionUtils.getFieldAnnotationsAttributes(Model.class, "hidden").isEmpty());
    }

    /**
     * Getter 和 Setter 通过多层路径定位，缺少访问器时明确失败。
     */
    @Test
    public void accessesNestedProperties() {
        Model root = new Model();
        Model child = new Model();
        root.setChild(child);
        ReflectionUtils.invokeSetter(root, "child.name", "nested");
        assertEquals("nested", ReflectionUtils.invokeGetter(root, "child.name"));
        ReflectionUtils.invokeSetter(root, "name", "root");
        assertEquals("root", ReflectionUtils.invokeGetter(root, "name"));
        assertThrows(RuntimeException.class, () -> ReflectionUtils.invokeGetter(root, "missing"));
    }

    /**
     * 对外公开的字段标记。
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface Label {

        /**
         * 返回字段显示名称。
         *
         * @return 注解中的名称
         */
        String value();

    }

    /**
     * 对工具包不可访问的标记，用于触发反射访问失败分支。
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    private @interface Hidden {

        /**
         * 返回内部标记值。
         *
         * @return 内部标记
         */
        String value();

    }

    /**
     * 支持层级访问的测试模型。
     */
    public static class Model {

        @Label("label")
        private String name;

        @Hidden("hidden")
        private String hidden;

        private Model child;

        /**
         * 获取名称。
         *
         * @return 当前名称
         */
        public String getName() {
            return name;
        }

        /**
         * 设置名称。
         *
         * @param name 新名称
         */
        public void setName(String name) {
            this.name = name;
        }

        /**
         * 获取子模型。
         *
         * @return 子模型
         */
        public Model getChild() {
            return child;
        }

        /**
         * 设置子模型。
         *
         * @param child 子模型
         */
        public void setChild(Model child) {
            this.child = child;
        }

    }

}
