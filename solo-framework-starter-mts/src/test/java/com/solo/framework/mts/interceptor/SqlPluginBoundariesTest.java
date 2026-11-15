package com.solo.framework.mts.interceptor;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.mts.configuration.SoloFrameworkMybatisPlusAutoConfiguration;
import com.solo.framework.mts.properties.*;
import java.lang.reflect.Method;
import java.util.*;
import net.sf.jsqlparser.statement.select.*;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.cache.CacheKey;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.*;
import org.apache.ibatis.session.*;
import org.junit.Test;

/**
 * 验证 SQL 插件的词法边界、AST 分页声明及嵌套执行状态恢复。
 */
public class SqlPluginBoundariesTest {

    /**
     * 字符串转义、重复引号、注释结束与数字边界均按词法规则遮盖。
     *
     * @throws Exception 内部词法处理器调用失败时抛出
     */
    @Test
    public void masksEveryLiteralAndCommentBoundary() throws Exception {
        String[][] cases = {
            {"select 'a''b', \"c\"", "select ?, ?"},
            {"select 'a\\'b'", "select ?"},
            {"select 'a\\", "[模板无法记录]"},
            {"select 'unfinished", "[模板无法记录]"},
            {"''", "?"},
            {"/* unfinished", ""},
            {"-- comment\nselect 12.5e+2, 0xFF, .5", "select ?, ?, ?"},
            {"# comment", ""},
            {"-- comment", ""},
            {"1 + . + field1 + x.5", "? + . + field1 + x.?"},
            {"select \"a\"\"b\" /* complete */ # note\n from t", "select ? from t"}
        };
        SqlLogExecutorPlugin plugin = new SqlLogExecutorPlugin(enabled());
        Method mask = SqlLogExecutorPlugin.class.getDeclaredMethod("maskLiterals", String.class);
        mask.setAccessible(true);
        for (String[] item : cases) {
            assertEquals(item[0], item[1], mask.invoke(plugin, item[0]));
        }
    }

    /**
     * 处理器无执行作用域时直接委托，获取模板失败不影响原数据库结果。
     *
     * @throws Exception 模拟执行调用失败时抛出
     */
    @Test
    public void preservesResultsWhenActualTemplateIsUnavailable() throws Exception {
        SqlExecutionLogProperties properties = enabled();
        SqlLogExecutorPlugin plugin = new SqlLogExecutorPlugin(properties);
        StatementHandler handler = mock(StatementHandler.class);
        StatementHandler wrapped = (StatementHandler) plugin.plugin(handler);
        wrapped.prepare(null, null);
        verify(handler, never()).getBoundSql();
        Executor executor = mock(Executor.class);
        when(handler.getBoundSql()).thenThrow(new IllegalStateException("测试模板不可用"));
        when(executor.update(any(), any()))
                .thenAnswer(
                        call -> {
                            wrapped.parameterize(null);
                            return -2;
                        });
        Executor proxy = (Executor) plugin.plugin(executor);
        assertEquals(-2, proxy.update(statement(), null));

        // 空 SQL 触发日志格式化失败，数据库结果仍原样返回。
        BoundSql empty = new BoundSql(new Configuration(), null, Collections.emptyList(), null);
        doReturn(empty).when(handler).getBoundSql();
        assertEquals(-2, proxy.update(statement(), null));
    }

    /**
     * 内层执行结束后恢复外层模板，并覆盖缺省截断值及显式截断配置。
     *
     * @throws Exception 模拟执行调用失败时抛出
     */
    @Test
    public void restoresNestedExecutionsAndLengthLimits() throws Exception {
        SqlExecutionLogProperties properties = enabled();
        SqlLogExecutorPlugin plugin = new SqlLogExecutorPlugin(properties);
        Executor inner = mock(Executor.class);
        Executor nested = (Executor) plugin.plugin(inner);
        Executor outer = mock(Executor.class);
        StatementHandler handler = mock(StatementHandler.class);
        BoundSql bound =
                new BoundSql(
                        new Configuration(),
                        "select 'value' from item",
                        Collections.emptyList(),
                        null);
        when(handler.getBoundSql()).thenReturn(bound);
        StatementHandler wrapped = (StatementHandler) plugin.plugin(handler);
        when(inner.query(any(), any(), any(), any(), any(), any())).thenReturn(null);
        when(outer.update(any(), any()))
                .thenAnswer(
                        call -> {
                            nested.query(
                                    statement(),
                                    null,
                                    RowBounds.DEFAULT,
                                    null,
                                    new CacheKey(),
                                    bound);
                            wrapped.prepare(null, null);
                            return 1;
                        });
        Executor proxy = (Executor) plugin.plugin(outer);
        properties.setMaxLength(3);
        assertEquals(1, proxy.update(statement(), null));
        properties.setMaxLength(0);
        assertEquals(1, proxy.update(statement(), null));
        SoloFrameworkMtsProperties config = new SoloFrameworkMtsProperties();
        config.getSqlExecutionLog().setEnabled(true);
        config.getSqlExecutionLog().setSuppressNativeLog(false);
        com.baomidou.mybatisplus.core.MybatisConfiguration mybatis =
                new com.baomidou.mybatisplus.core.MybatisConfiguration();
        new SoloFrameworkMybatisPlusAutoConfiguration()
                .configurationCustomizer(config)
                .customize(mybatis);
        assertEquals(config.getSqlLogImpl(), mybatis.getLogImpl());
    }

    /**
     * 最外层及 UNION 尾支的所有显式分页形态均阻止自动追加。
     *
     * @throws Exception AST 处理方法访问失败时抛出
     */
    @Test
    public void respectsAllAstPaginationShapes() throws Exception {
        SqlSecurityInterceptor plugin = new SqlSecurityInterceptor(10);
        Method add = SqlSecurityInterceptor.class.getDeclaredMethod("addLimit", SelectBody.class);
        add.setAccessible(true);
        for (int shape = 0; shape < 4; shape++) {
            PlainSelect plain = new PlainSelect();
            if (shape == 0) plain.setLimit(new Limit());
            if (shape == 1) plain.setFetch(new Fetch());
            if (shape == 2) plain.setTop(new Top());
            if (shape == 3) plain.setOffset(new Offset());
            assertEquals(false, add.invoke(plugin, plain));
        }
        for (int shape = 0; shape < 3; shape++) {
            SetOperationList union = union(new PlainSelect());
            if (shape == 0) union.setLimit(new Limit());
            if (shape == 1) union.setFetch(new Fetch());
            if (shape == 2) union.setOffset(new Offset());
            assertEquals(false, add.invoke(plugin, union));
        }
        assertEquals(false, add.invoke(plugin, mock(SelectBody.class)));
        Method tail =
                SqlSecurityInterceptor.class.getDeclaredMethod(
                        "hasUnbracketedTailLimit", SetOperationList.class);
        tail.setAccessible(true);
        for (int shape = 0; shape < 4; shape++) {
            PlainSelect plain = new PlainSelect();
            SetOperationList nested = union(new PlainSelect());
            if (shape == 0) {
                plain.setLimit(new Limit());
                nested.setLimit(new Limit());
            }
            if (shape == 1) {
                plain.setFetch(new Fetch());
                nested.setFetch(new Fetch());
            }
            if (shape == 2) {
                plain.setOffset(new Offset());
                nested.setOffset(new Offset());
            }
            assertEquals(shape < 3, tail.invoke(plugin, union(plain)));
            assertEquals(shape < 3, tail.invoke(plugin, union(nested)));
        }
        assertEquals(false, tail.invoke(plugin, union(mock(SelectBody.class))));
    }

    /**
     * 非查询命令、空 SQL 和 RowBounds 的单独 limit 均保留原文。
     */
    @Test
    public void skipsUnsupportedAndEmptyStatements() {
        SqlSecurityInterceptor plugin = new SqlSecurityInterceptor(10);
        Configuration configuration = new Configuration();
        for (String sql : new String[] {null, "  ", "update item set n=1"}) {
            BoundSql bound = new BoundSql(configuration, sql, Collections.emptyList(), null);
            plugin.beforeQuery(null, statement(), null, RowBounds.DEFAULT, null, bound);
            assertEquals(sql, bound.getSql());
        }
        BoundSql bound = new BoundSql(configuration, "select 1", Collections.emptyList(), null);
        MappedStatement update =
                new MappedStatement.Builder(
                                configuration,
                                "test.update",
                                new StaticSqlSource(configuration, "update item set n=1"),
                                SqlCommandType.UPDATE)
                        .build();
        plugin.beforeQuery(null, update, null, RowBounds.DEFAULT, null, bound);
        assertEquals("select 1", bound.getSql());
        plugin.beforeQuery(null, statement(), null, new RowBounds(0, 10), null, bound);
        assertEquals("select 1", bound.getSql());
    }

    /**
     * 创建未加括号的 UNION 尾支。
     *
     * @param tail 最后一支
     * @return AST 联合查询
     */
    private SetOperationList union(SelectBody tail) {
        SetOperationList value = new SetOperationList();
        value.setSelects(Collections.singletonList(tail));
        return value;
    }

    /**
     * 创建日志启用配置。
     *
     * @return 日志配置
     */
    private SqlExecutionLogProperties enabled() {
        SqlExecutionLogProperties properties = new SqlExecutionLogProperties();
        properties.setEnabled(true);
        return properties;
    }

    /**
     * 创建合成查询映射。
     *
     * @return MyBatis 映射
     */
    private MappedStatement statement() {
        Configuration configuration = new Configuration();
        return new MappedStatement.Builder(
                        configuration,
                        "test.boundary",
                        new StaticSqlSource(configuration, "select 1"),
                        SqlCommandType.SELECT)
                .build();
    }

}
