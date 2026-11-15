package com.solo.framework.mts.model;

import static org.junit.Assert.*;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.mts.configuration.SoloFrameworkMybatisPlusAutoConfiguration;
import com.solo.framework.mts.dto.request.*;
import com.solo.framework.mts.dto.response.PageResponse;
import com.solo.framework.mts.entity.BaseEntity;
import com.solo.framework.mts.handler.DefaultMetaObjectHandler;
import com.solo.framework.mts.properties.SoloFrameworkMtsProperties;
import com.solo.framework.mts.util.*;
import com.zaxxer.hikari.HikariDataSource;
import java.time.LocalDateTime;
import java.util.*;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.Test;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;

/**
 * 验证查询参数、分页响应、数据源配置和基础审计模型的全部公开入口。
 */
public class PersistenceModelsTest {

    /**
     * 字段白名单兼容驼峰和下划线，非法字段不参与选择及排序。
     */
    @Test
    public void buildsSelectedFieldsAndOrderSafely() {
        QueryRequest request = new QueryRequest();
        assertNull(request.buildQueryWrapper(Model.class).getSqlSelect());
        request.setFields(Arrays.asList("userName", "missing; DROP TABLE test"));
        request.setSortFields(Arrays.asList("user_name", "missing"));
        QueryWrapper<Model> wrapper = request.buildQueryWrapper(Model.class);
        assertEquals("user_name", wrapper.getSqlSelect());
        assertTrue(wrapper.getSqlSegment().contains("user_name DESC"));
        request.setSortOrder("asc");
        assertTrue(
                request.buildQueryWrapper(Model.class).getSqlSegment().contains("user_name ASC"));
        request.setFields(Collections.singletonList("missing"));
        assertNull(request.buildQueryWrapper(Model.class).getSqlSelect());
        request.setSortFields(Collections.emptyList());
        assertEquals("", request.buildQueryWrapper(Model.class).getSqlSegment());
        PageQueryRequest page = new PageQueryRequest();
        assertEquals(0, page.getOffset());
        assertEquals(10, page.getLimit());
        page.setPageNum(3);
        page.setPageSize(20);
        assertEquals(40, page.getOffset());
        assertEquals(20, page.getLimit());
    }

    /**
     * 分页响应覆盖空值、零值和向上取整，保留来源分页信息。
     */
    @Test
    public void convertsPagesAndHandlesEmptyBoundaries() {
        assertNotNull(new PageResponse<>());
        PageResponse<String> normal =
                new PageResponse<>(2L, 3L, 7L, Collections.singletonList("row"));
        assertEquals(Long.valueOf(3), normal.getTotalPages());
        assertEquals(Collections.singletonList("row"), normal.getRecords());
        for (Long[] values : new Long[][] {{null, 3L}, {1L, null}, {0L, 3L}, {1L, 0L}}) {
            assertEquals(
                    Long.valueOf(0),
                    new PageResponse<>(1L, values[1], values[0], null).getTotalPages());
        }
        Page<String> source = new Page<>(2, 3, 7);
        source.setRecords(Collections.singletonList("row"));
        PageResponse<String> copied = new PageResponse<>(source);
        assertEquals(Long.valueOf(2), copied.getPageNum());
        assertEquals(Long.valueOf(3), copied.getPageSize());
        assertEquals(Long.valueOf(7), copied.getTotal());
        assertEquals(Long.valueOf(3), copied.getTotalPages());
        PageResponse<String> empty = new PageResponse<>((Page<String>) null);
        assertEquals(Long.valueOf(0), empty.getPageNum());
        assertNull(empty.getRecords());
        assertTrue(PageUtils.abstractQueryPage(p -> new Page<>().setRecords(null), 2).isEmpty());
        assertTrue(PageUtils.abstractQueryPage(p -> new Page<>(), 2).isEmpty());
    }

    /**
     * 自动填充仅作用于基础实体，更新覆盖旧修改信息并保留创建信息。
     */
    @Test
    public void fillsAuditFieldsWithAndWithoutUser() {
        LoginUser<?> previous = SoloFrameworkUserContextHolder.getUser();
        DefaultMetaObjectHandler handler = new DefaultMetaObjectHandler();
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "unit"), Model.class);
        try {
            SoloFrameworkUserContextHolder.clear();
            handler.insertFill(SystemMetaObject.forObject(new Object()));
            handler.updateFill(SystemMetaObject.forObject(new Object()));
            Model anonymous = new Model();
            handler.insertFill(SystemMetaObject.forObject(anonymous));
            assertNotNull(anonymous.getCreatedAt());
            assertNull(anonymous.getCreatorCode());
            handler.updateFill(SystemMetaObject.forObject(anonymous));
            assertNull(anonymous.getModifierCode());

            LoginUser<Object> user = new LoginUser<>();
            user.setUserCode("creator");
            user.setUserName("创建人");
            SoloFrameworkUserContextHolder.setUser(user);
            Model entity = new Model();
            handler.insertFill(SystemMetaObject.forObject(entity));
            LocalDateTime created = entity.getCreatedAt();
            assertEquals("creator", entity.getCreatorCode());
            user.setUserCode("modifier");
            user.setUserName("修改人");
            handler.updateFill(SystemMetaObject.forObject(entity));
            assertEquals("modifier", entity.getModifierCode());
            assertEquals("修改人", entity.getModifierName());
            assertEquals(created, entity.getCreatedAt());
            entity.setUserName("business");
            Model copied = EntityCopyUtils.copyObjectIgnoreBase(entity, Model.class);
            assertEquals("business", copied.getUserName());
            assertNull(copied.getCreatorCode());
        } finally {
            SoloFrameworkUserContextHolder.setUser(previous);
        }
    }

    /**
     * 数据源创建沿用配置的连接池参数，单独关闭后不发出连接请求。
     */
    @Test
    public void appliesDataSourcePoolProperties() {
        DataSourceProperties source = new DataSourceProperties();
        source.setUrl("jdbc:mysql://127.0.0.1:3306/solo_unit");
        SoloFrameworkMtsProperties properties = new SoloFrameworkMtsProperties();
        properties.getDatasource().setMaximumPoolSize(4);
        properties.getDatasource().setMinimumIdle(1);
        try (HikariDataSource pool =
                (HikariDataSource)
                        new SoloFrameworkMybatisPlusAutoConfiguration()
                                .dataSource(source, properties)) {
            assertEquals(4, pool.getMaximumPoolSize());
            assertEquals(1, pool.getMinimumIdle());
            assertEquals(
                    properties.getDatasource().getConnectionTimeout().longValue(),
                    pool.getConnectionTimeout());
        }
    }

    /**
     * 带业务字段的基础实体测试模型。
     */
    @TableName("it_unit")
    public static class Model extends BaseEntity {

        private String userName;

        /**
         * 获取业务名称。
         *
         * @return 业务名称
         */
        public String getUserName() {
            return userName;
        }

        /**
         * 设置业务名称。
         *
         * @param name 新名称
         */
        public void setUserName(String name) {
            userName = name;
        }

    }

}
