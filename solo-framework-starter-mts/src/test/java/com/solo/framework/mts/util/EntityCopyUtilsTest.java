package com.solo.framework.mts.util;

import static org.junit.Assert.*;

import com.solo.framework.mts.entity.BaseEntity;
import java.util.Collections;
import org.junit.Test;

/**
 * 验证基础字段排除与业务字段复制共同生效。
 */
public class EntityCopyUtilsTest {

    /**
     * 验证复制时保留业务字段并排除基础审计字段。
     */
    @Test
    public void excludesFrameworkBaseFields() {
        // 准备测试数据和依赖。
        Entity source = new Entity();

        // 执行当前场景。
        source.setName("name");
        source.setCreatorCode("creator");
        source.setDeleted(1);
        source.setVersion(2);
        source.setRemark("remark");

        // 准备测试数据和依赖。
        Entity copy =
                EntityCopyUtils.copyListIgnoreBase(Collections.singletonList(source), Entity.class)
                        .get(0);

        // 验证返回值、状态及依赖调用。
        assertEquals("name", copy.getName());
        assertNull(copy.getCreatorCode());
        assertNull(copy.getDeleted());
        assertNull(copy.getVersion());
        assertNull(copy.getRemark());
    }

    /**
     * 用于验证基础实体复制的业务模型。
     */
    public static class Entity extends BaseEntity {

        private String name;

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

    }

}
