package com.solo.framework.mts.interceptor;

import static org.junit.Assert.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.Collections;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.select.*;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.mapping.*;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.RowBounds;
import org.junit.Test;
import org.slf4j.LoggerFactory;

/**
 * 验证最外层限行、联合查询、分页及解析失败的行为。
 */
public class SqlSecurityInterceptorTest {

    /**
     * 普通查询、注释、CTE、分组及窗口函数均在最外层限行。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void capsOutermostSelect() throws Exception {
        // 执行当前场景。
        for (String sql :
                new String[] {
                    "select id from sample",
                    "/* comment */ select id from sample",
                    "with items as (select id from sample) select id from items",
                    "select count(*) from sample",
                    "select count(*) from sample group by kind",
                    "select count(*) over() from sample"
                }) {
            PlainSelect body =
                    (PlainSelect)
                            ((Select)
                                            CCJSqlParserUtil.parse(
                                                    rewrite(sql, null, RowBounds.DEFAULT).getSql()))
                                    .getSelectBody();
            assertEquals("10", body.getLimit().getRowCount().toString());
        }
    }

    /**
     * 联合查询只限制整体结果，分支内已有的限制保留。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void keepsUnionBranchesIntact() throws Exception {
        // 准备测试数据和依赖。
        String sql = "select id from a union all select id from b order by id desc";
        SetOperationList body =
                (SetOperationList)
                        ((Select)
                                        CCJSqlParserUtil.parse(
                                                rewrite(sql, null, RowBounds.DEFAULT).getSql()))
                                .getSelectBody();

        // 验证返回值、状态及依赖调用。
        assertEquals("10", body.getLimit().getRowCount().toString());

        // 执行当前场景。
        for (SelectBody branch : body.getSelects()) {
            assertNull(((PlainSelect) branch).getLimit());
        }

        // 准备测试数据和依赖。
        String bracketed =
                "(select id from a limit 2) union all (select id from b limit 3) order by id";
        SetOperationList result =
                (SetOperationList)
                        ((Select)
                                        CCJSqlParserUtil.parse(
                                                rewrite(bracketed, null, RowBounds.DEFAULT)
                                                        .getSql()))
                                .getSelectBody();

        // 验证返回值、状态及依赖调用。
        assertEquals("10", result.getLimit().getRowCount().toString());
        assertEquals(
                "2",
                ((PlainSelect) result.getSelects().get(0)).getLimit().getRowCount().toString());
        assertEquals(
                "3",
                ((PlainSelect) result.getSelects().get(1)).getLimit().getRowCount().toString());
    }

    /**
     * 已有数字或绑定参数 LIMIT 的 SQL 保持原文与参数映射。
     */
    @Test
    public void preservesExplicitLimitsAndBindings() {
        // 执行当前场景。
        for (String sql :
                new String[] {
                    "select id from sample limit 100",
                    "select id from sample limit ?, ?",
                    "select id from a union all select id from b limit ?",
                    "select id from a union all select id from b order by id limit 100"
                }) {
            assertEquals(sql, rewrite(sql, null, RowBounds.DEFAULT).getSql());
        }

        // 准备测试数据和依赖。
        Configuration configuration = new Configuration();
        ParameterMapping mapping =
                new ParameterMapping.Builder(configuration, "id", Long.class).build();
        BoundSql bound =
                new BoundSql(
                        configuration,
                        "select id from sample where id = ?",
                        Collections.singletonList(mapping),
                        null);

        // 执行当前场景。
        bound.setAdditionalParameter("id", 3L);

        // 准备测试数据和依赖。
        MappedStatement ms = statement(configuration);

        // 执行当前场景。
        new SqlSecurityInterceptor(10).beforeQuery(null, ms, null, RowBounds.DEFAULT, null, bound);

        // 验证返回值、状态及依赖调用。
        assertSame(mapping, bound.getParameterMappings().get(0));
        assertEquals(3L, bound.getAdditionalParameter("id"));
        assertTrue(bound.getSql().endsWith("LIMIT 10"));
    }

    /**
     * 已经由分页机制处理的查询交给原有分页逻辑。
     */
    @Test
    public void respectsPagination() {
        // 准备测试数据和依赖。
        String sql = "select id from sample";

        // 验证返回值、状态及依赖调用。
        assertEquals(sql, rewrite(sql, new Page<>(2, 20), RowBounds.DEFAULT).getSql());
        assertEquals(
                sql,
                rewrite(sql, Collections.singletonMap("page", new Page<>(2, 20)), RowBounds.DEFAULT)
                        .getSql());
        assertEquals(sql, rewrite(sql, null, new RowBounds(20, 10)).getSql());
    }

    /**
     * MySQL 可执行注释中的去重或版本语义由数据库原样处理。
     */
    @Test
    public void preservesExecutableComments() {
        // 执行当前场景。
        for (String sql :
                new String[] {
                    "select /*! DISTINCT */ id from sample",
                    "select /*!50000 SQL_CALC_FOUND_ROWS */ id from sample"
                }) {
            assertEquals(sql, rewrite(sql, null, RowBounds.DEFAULT).getSql());
        }
    }

    /**
     * 失败日志仅包含映射标识，构造器拒绝非正上限。
     */
    @Test
    public void preservesFailedQueriesWithoutLoggingSql() {
        // 准备测试数据和依赖。
        Logger logger = (Logger) LoggerFactory.getLogger(SqlSecurityInterceptor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();

        // 执行当前场景。
        appender.start();
        logger.addAppender(appender);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            String invalid = "select 'private-marker' from";
            assertEquals(invalid, rewrite(invalid, null, RowBounds.DEFAULT).getSql());
            assertFalse(appender.list.isEmpty());
            for (ILoggingEvent event : appender.list) {
                assertFalse(event.getFormattedMessage().contains("private-marker"));
                assertNull(event.getThrowableProxy());
            }
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }

        try {
            new SqlSecurityInterceptor(0);
            fail("应拒绝非正上限");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    /**
     * 创建真实 BoundSql 并从插件入口触发改写。
     *
     * @param sql 待验证的合成查询
     * @param parameter 调用参数
     * @param rowBounds 行分页参数
     * @return 插件处理后的 BoundSql 及其原参数映射
     */
    private BoundSql rewrite(String sql, Object parameter, RowBounds rowBounds) {
        // 准备测试数据和依赖。
        Configuration configuration = new Configuration();
        BoundSql bound = new BoundSql(configuration, sql, Collections.emptyList(), parameter);

        // 执行当前场景。
        new SqlSecurityInterceptor(10)
                .beforeQuery(null, statement(configuration), parameter, rowBounds, null, bound);
        return bound;
    }

    /**
     * 构建 SELECT 映射用于入口验证。
     *
     * @param configuration MyBatis 配置
     * @return 用于当前测试的映射语句
     */
    private MappedStatement statement(Configuration configuration) {
        // 执行当前场景。
        return new MappedStatement.Builder(
                        configuration,
                        "test.select",
                        new StaticSqlSource(configuration, "select 1"),
                        SqlCommandType.SELECT)
                .build();
    }

}
