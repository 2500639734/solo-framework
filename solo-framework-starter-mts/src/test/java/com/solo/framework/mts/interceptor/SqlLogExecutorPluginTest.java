package com.solo.framework.mts.interceptor;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.solo.framework.mts.properties.SqlExecutionLogProperties;
import java.sql.SQLException;
import java.util.*;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.*;
import org.apache.ibatis.session.*;
import org.junit.Test;
import org.slf4j.LoggerFactory;

/**
 * 验证执行日志的最终 SQL、异常保留、行数与关闭分支。
 */
public class SqlLogExecutorPluginTest {

    /**
     * 数字、字符串、注释和绑定值不会进入日志，查询行数正常统计。
     *
     * @throws Exception 查询调用失败时抛出
     */
    @Test
    public void masksValuesAndCountsRows() throws Exception {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        Executor executor = mock(Executor.class);
        when(executor.query(any(), any(), any(), any(), any(), any()))
                .thenReturn(Arrays.asList("a", "b"));
        SqlExecutionLogProperties properties = enabled();
        Executor proxy = (Executor) new SqlLogExecutorPlugin(properties).plugin(executor);
        MappedStatement statement =
                statement(
                        "select * from item where note='private-example' and n=123 /* private-example */ and id=?",
                        SqlCommandType.SELECT);
        ListAppender<ILoggingEvent> records = attach();

        try {
            BoundSql bound = statement.getBoundSql(Collections.singletonMap("id", "private-bound"));
            proxy.query(
                    statement,
                    bound.getParameterObject(),
                    RowBounds.DEFAULT,
                    null,
                    new org.apache.ibatis.cache.CacheKey(),
                    bound);
            String text = records.list.get(0).getFormattedMessage();
            assertTrue(text.contains("ROWS=2"));
            assertTrue(text.contains("success=true"));
            assertFalse(text.contains("private-example"));
            assertFalse(text.contains("private-bound"));
            assertFalse(text.contains("123"));
            assertTrue(text.contains("note=?"));
        } finally {
            detach(records);
        }
    }

    /**
     * 分页插件在外层改写，执行日志从六参数入口取得最终 BoundSql。
     *
     * @throws Exception 查询失败时抛出
     */
    @Test
    public void logsPaginationRewrite() throws Exception {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        Executor executor = mock(Executor.class);
        when(executor.query(any(), any(), any(), any(), any(), any()))
                .thenReturn(Collections.emptyList());
        Executor logged = (Executor) new SqlLogExecutorPlugin(enabled()).plugin(executor);
        MybatisPlusInterceptor mybatis = new MybatisPlusInterceptor();
        mybatis.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        Executor proxy = (Executor) mybatis.plugin(logged);
        ListAppender<ILoggingEvent> records = attach();

        try {
            Page<Object> page = new Page<>(2, 10, false);
            proxy.query(
                    statement("select id from item", SqlCommandType.SELECT),
                    Collections.singletonMap("page", page),
                    RowBounds.DEFAULT,
                    null);
            assertEquals(1, records.list.size());
            assertTrue(records.list.get(0).getFormattedMessage().contains("LIMIT"));
            assertTrue(records.list.get(0).getFormattedMessage().contains("ROWS=0"));
        } finally {
            detach(records);
        }
    }

    /**
     * 关闭日志时直接调用数据库，更新与失败日志保持原结果和异常。
     *
     * @throws Exception 数据库调用失败时抛出
     */
    @Test
    public void preservesFailureAndDisableSemantics() throws Exception {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        Executor executor = mock(Executor.class);
        when(executor.update(any(), any())).thenReturn(3);
        SqlExecutionLogProperties properties = new SqlExecutionLogProperties();
        Executor proxy = (Executor) new SqlLogExecutorPlugin(properties).plugin(executor);
        ListAppender<ILoggingEvent> records = attach();

        try {
            MappedStatement statement =
                    statement("update item set status=?", SqlCommandType.UPDATE);
            assertEquals(3, proxy.update(statement, null));
            assertTrue(records.list.isEmpty());
            properties.setEnabled(true);
            properties.setLogSql(false);
            assertEquals(3, proxy.update(statement, null));
            assertTrue(records.list.get(0).getFormattedMessage().contains("ROWS=3"));
            SQLException failure = new SQLException("private-failure");
            when(executor.update(any(), any())).thenThrow(failure);
            try {
                proxy.update(statement, null);
                fail("应保留数据库异常");
            } catch (SQLException expected) {
                assertSame(failure, expected);
            }
            assertTrue(records.list.get(1).getFormattedMessage().contains("success=false"));
            assertFalse(records.list.get(1).getFormattedMessage().contains("private-failure"));
        } finally {
            detach(records);
        }
    }

    /**
     * 更新语句从实际 StatementHandler 取得模板，日志不重复触发动态求值。
     *
     * @throws Exception 插件调用失败时抛出
     */
    @Test
    public void capturesStatementWithoutReevaluatingDynamicSql() throws Exception {
        SqlLogExecutorPlugin plugin = new SqlLogExecutorPlugin(enabled());
        java.util.concurrent.atomic.AtomicInteger evaluations =
                new java.util.concurrent.atomic.AtomicInteger();
        Configuration configuration = new Configuration();
        MappedStatement statement =
                new MappedStatement.Builder(
                                configuration,
                                "test.dynamic",
                                parameter -> {
                                    evaluations.incrementAndGet();
                                    return new BoundSql(
                                            configuration,
                                            "update item set note='private-example'",
                                            Collections.emptyList(),
                                            parameter);
                                },
                                SqlCommandType.UPDATE)
                        .build();
        Executor executor = mock(Executor.class);
        when(executor.update(any(), any()))
                .thenAnswer(
                        call -> {
                            // 模拟 MyBatis 正常创建一次实际执行语句。
                            BoundSql bound = statement.getBoundSql(call.getArgument(1));
                            org.apache.ibatis.executor.statement.StatementHandler handler =
                                    mock(
                                            org.apache.ibatis.executor.statement.StatementHandler
                                                    .class);
                            when(handler.getBoundSql()).thenReturn(bound);
                            org.apache.ibatis.executor.statement.StatementHandler wrapped =
                                    (org.apache.ibatis.executor.statement.StatementHandler)
                                            plugin.plugin(handler);
                            if (evaluations.get() == 1) {
                                wrapped.prepare(null, null);
                            }

                            // 模拟复用或批处理语句仅重新绑定参数的路径。
                            wrapped.parameterize(null);
                            return 1;
                        });
        Executor proxy = (Executor) plugin.plugin(executor);
        ListAppender<ILoggingEvent> records = attach();

        try {
            assertEquals(1, proxy.update(statement, null));
            assertEquals(1, evaluations.get());
            String text = records.list.get(0).getFormattedMessage();
            assertTrue(text.contains("update item set note=?"));
            assertFalse(text.contains("private-example"));
            assertEquals(1, proxy.update(statement, null));
            assertEquals(2, evaluations.get());
            assertEquals(2, records.list.size());
            assertTrue(
                    records.list.get(1).getFormattedMessage().contains("update item set note=?"));
        } finally {
            detach(records);
        }
    }

    /**
     * 创建启用的执行日志配置。
     *
     * @return 日志配置
     */
    private SqlExecutionLogProperties enabled() {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        SqlExecutionLogProperties properties = new SqlExecutionLogProperties();
        properties.setEnabled(true);
        return properties;
    }

    /**
     * 创建真实映射语句。
     *
     * @param sql 合成 SQL
     * @param type 命令类型
     * @return 映射语句
     */
    private MappedStatement statement(String sql, SqlCommandType type) {
        Configuration configuration = new Configuration();
        return new MappedStatement.Builder(
                        configuration,
                        "test.operation",
                        new StaticSqlSource(configuration, sql),
                        type)
                .build();
    }

    /**
     * 捕获插件日志以核对输出。
     *
     * @return 日志收集器
     */
    private ListAppender<ILoggingEvent> attach() {
        // 准备本场景的输入和依赖，随后核对声明的返回与失败行为。
        ListAppender<ILoggingEvent> records = new ListAppender<>();
        records.start();
        ((Logger) LoggerFactory.getLogger(SqlLogExecutorPlugin.class)).addAppender(records);
        return records;
    }

    /**
     * 清理日志收集器。
     *
     * @param records 当前用例收集器
     */
    private void detach(ListAppender<ILoggingEvent> records) {
        ((Logger) LoggerFactory.getLogger(SqlLogExecutorPlugin.class)).detachAppender(records);
        records.stop();
    }

}
