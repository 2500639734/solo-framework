package com.solo.framework.mts.util;

import static org.junit.Assert.*;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.solo.framework.mts.configuration.SoloFrameworkMybatisPlusAutoConfiguration;
import com.solo.framework.mts.properties.SoloFrameworkMtsProperties;
import org.apache.ibatis.logging.nologging.NoLoggingImpl;
import org.apache.ibatis.logging.slf4j.Slf4jImpl;
import org.junit.Test;

/**
 * 验证默认日志实现及应用配置覆盖。
 */
public class SqlLogConfigurationTest {

    /**
     * 验证默认 SQL 日志及应用配置覆盖。
     */
    @Test
    public void defaultsToSlf4jAndAcceptsConfiguredImplementation() {
        // 准备测试数据和依赖。
        SoloFrameworkMybatisPlusAutoConfiguration configuration =
                new SoloFrameworkMybatisPlusAutoConfiguration();
        SoloFrameworkMtsProperties properties = new SoloFrameworkMtsProperties();
        MybatisConfiguration mybatis = new MybatisConfiguration();

        // 执行当前场景。
        configuration.configurationCustomizer(properties).customize(mybatis);

        // 验证返回值、状态及依赖调用。
        assertEquals(Slf4jImpl.class, mybatis.getLogImpl());

        // 执行当前场景。
        properties.setSqlLogImpl(NoLoggingImpl.class);
        configuration.configurationCustomizer(properties).customize(mybatis);

        // 验证返回值、状态及依赖调用。
        assertEquals(NoLoggingImpl.class, mybatis.getLogImpl());
    }
    /**
     * SQL 执行日志按开关装配，并保持在 MyBatis-Plus 插件内层。
     */
    @org.junit.Test
    public void assemblesPluginWithRequiredOrder() {
        // 提供模拟数据源，验证配置而不连接外部数据库。
        try (org.springframework.context.annotation.AnnotationConfigApplicationContext context =
                new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(
                            new org.springframework.core.env.MapPropertySource(
                                    "test",
                                    java.util.Collections.singletonMap(
                                            "solo.framework.mts.sql-execution-log.enabled",
                                            "true")));
            context.registerBean(
                    javax.sql.DataSource.class,
                    () -> org.mockito.Mockito.mock(javax.sql.DataSource.class));
            context.register(SoloFrameworkMybatisPlusAutoConfiguration.class);
            context.refresh();
            java.util.List<org.apache.ibatis.plugin.Interceptor> plugins =
                    context.getBeanProvider(org.apache.ibatis.plugin.Interceptor.class)
                            .orderedStream()
                            .collect(java.util.stream.Collectors.toList());
            assertTrue(
                    plugins.get(0)
                            instanceof com.solo.framework.mts.interceptor.SqlLogExecutorPlugin);
            assertTrue(
                    plugins.get(1)
                            instanceof
                            com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor);

            // 默认同时关闭原生日志，防止同一调用重复记录绑定参数。
            MybatisConfiguration mybatis = new MybatisConfiguration();
            context.getBean(com.baomidou.mybatisplus.autoconfigure.ConfigurationCustomizer.class)
                    .customize(mybatis);
            assertEquals(NoLoggingImpl.class, mybatis.getLogImpl());
        }

        // 未开启时保持既有 MyBatis 日志配置。
        try (org.springframework.context.annotation.AnnotationConfigApplicationContext context =
                new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.registerBean(
                    javax.sql.DataSource.class,
                    () -> org.mockito.Mockito.mock(javax.sql.DataSource.class));
            context.register(SoloFrameworkMybatisPlusAutoConfiguration.class);
            context.refresh();
            assertTrue(
                    context.getBeansOfType(
                                    com.solo.framework.mts.interceptor.SqlLogExecutorPlugin.class)
                            .isEmpty());
        }
    }
    /**
     * 行数兜底通过配置加入默认链，并验证上限实际作用于 SQL。
     *
     * @throws Exception SQL 处理失败时抛出
     */
    @org.junit.Test
    public void bindsSqlSecurityOptions() throws Exception {
        SoloFrameworkMybatisPlusAutoConfiguration defaults =
                new SoloFrameworkMybatisPlusAutoConfiguration();
        assertEquals(
                2,
                defaults.mybatisPlusInterceptor(new SoloFrameworkMtsProperties())
                        .getInterceptors()
                        .size());

        // 通过 Spring 配置绑定启用插件及其上限。
        try (org.springframework.context.annotation.AnnotationConfigApplicationContext context =
                new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            java.util.Map<String, Object> values = new java.util.HashMap<>();
            values.put("solo.framework.mts.sql-security.enabled", "true");
            values.put("solo.framework.mts.sql-security.max-limit", "7");
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(new org.springframework.core.env.MapPropertySource("test", values));
            context.registerBean(
                    javax.sql.DataSource.class,
                    () -> org.mockito.Mockito.mock(javax.sql.DataSource.class));
            context.register(SoloFrameworkMybatisPlusAutoConfiguration.class);
            context.refresh();
            com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor plugins =
                    context.getBean(
                            com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor
                                    .class);
            assertEquals(3, plugins.getInterceptors().size());
            assertTrue(
                    plugins.getInterceptors().get(2)
                            instanceof com.solo.framework.mts.interceptor.SqlSecurityInterceptor);

            // 从拦截器入口验证配置上限，避免只检查属性绑定。
            MybatisConfiguration configuration = new MybatisConfiguration();
            org.apache.ibatis.mapping.MappedStatement statement =
                    new org.apache.ibatis.mapping.MappedStatement.Builder(
                                    configuration,
                                    "test.limit",
                                    new org.apache.ibatis.builder.StaticSqlSource(
                                            configuration, "select id from item"),
                                    org.apache.ibatis.mapping.SqlCommandType.SELECT)
                            .build();
            org.apache.ibatis.mapping.BoundSql bound = statement.getBoundSql(null);
            plugins.getInterceptors()
                    .get(2)
                    .beforeQuery(
                            null,
                            statement,
                            null,
                            org.apache.ibatis.session.RowBounds.DEFAULT,
                            null,
                            bound);
            assertTrue(bound.getSql().endsWith("LIMIT 7"));
        }

        // 非法上限仅在插件启用时阻止装配。
        SoloFrameworkMtsProperties invalid = new SoloFrameworkMtsProperties();
        invalid.getSqlSecurity().setEnabled(true);
        invalid.getSqlSecurity().setMaxLimit(0);

        try {
            defaults.mybatisPlusInterceptor(invalid);
            fail("应拒绝无效行数上限");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

}
