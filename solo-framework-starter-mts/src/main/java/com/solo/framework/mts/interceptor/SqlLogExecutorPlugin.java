package com.solo.framework.mts.interceptor;

import com.solo.framework.mts.properties.SqlExecutionLogProperties;
import java.sql.Connection;
import java.util.Collection;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.cache.CacheKey;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.*;
import org.apache.ibatis.plugin.*;
import org.apache.ibatis.session.*;

/**
 * 记录 MyBatis 最终执行模板、耗时、行数及成功状态的可选插件。
 */
@Slf4j
@Intercepts({
    @Signature(
            type = StatementHandler.class,
            method = "prepare",
            args = {Connection.class, Integer.class}),
    @Signature(
            type = StatementHandler.class,
            method = "parameterize",
            args = {java.sql.Statement.class}),
    @Signature(
            type = Executor.class,
            method = "query",
            args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}),
    @Signature(
            type = Executor.class,
            method = "query",
            args = {
                MappedStatement.class,
                Object.class,
                RowBounds.class,
                ResultHandler.class,
                CacheKey.class,
                BoundSql.class
            }),
    @Signature(
            type = Executor.class,
            method = "update",
            args = {MappedStatement.class, Object.class})
})
public class SqlLogExecutorPlugin implements Interceptor {

    private static final Pattern NUMBER =
            Pattern.compile(
                    "(?i)(?:0x[0-9a-f]+|(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:e[+-]?[0-9]+)?)");
    private final SqlExecutionLogProperties properties;
    private final ThreadLocal<Execution> executions = new ThreadLocal<>();

    /**
     * 保存当前执行实际使用的 SQL，嵌套调用在 finally 中恢复。
     */
    private static class Execution {

        private BoundSql bound;

    }

    /**
     * 创建 SQL 执行日志插件。
     *
     * @param properties 日志配置
     */
    public SqlLogExecutorPlugin(SqlExecutionLogProperties properties) {
        this.properties = properties;
    }

    /**
     * 在委托实际调用前后执行当前拦截器的日志处理。
     *
     * @param invocation 当前方法使用的 invocation
     * @return 原数据库执行结果
     * @throws Throwable 处理失败时继续向调用方传递
     */
    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        if (! properties.isEnabled()) {
            return invocation.proceed();
        }

        if (invocation.getTarget() instanceof StatementHandler) {
            Execution execution = executions.get();
            if (execution != null) {
                try {
                    execution.bound = ((StatementHandler) invocation.getTarget()).getBoundSql();
                } catch (RuntimeException e) {
                    // 无法获取实际模板时保留数据库原执行流程。
                    execution.bound = null;
                }
            }
            return invocation.proceed();
        }

        Object[] args = invocation.getArgs();
        MappedStatement statement = (MappedStatement) args[0];
        Execution previous = executions.get();
        Execution execution = new Execution();

        if (args.length == 6) {
            execution.bound = (BoundSql) args[5];
        }

        executions.set(execution);
        long started = System.nanoTime();
        Object result = null;
        boolean success = false;

        try {
            result = invocation.proceed();
            success = true;
            return result;
        } finally {
            // 日志失败不得改变数据库调用的结果或异常。
            try {
                long cost = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                long rows =
                        result instanceof Collection
                                ? ((Collection<?>) result).size()
                                : result instanceof Number && ((Number) result).longValue() >= 0
                                        ? ((Number) result).longValue()
                                        : -1;
                String sql = properties.isLogSql() ? "[实际模板不可用]" : "[模板关闭]";
                if (properties.isLogSql() && execution.bound != null) {
                    BoundSql bound = execution.bound;
                    sql = maskLiterals(bound.getSql());
                    int limit = properties.getMaxLength() > 0 ? properties.getMaxLength() : 4000;
                    if (sql.length() > limit) {
                        sql = sql.substring(0, limit) + "...[已截断]";
                    }
                }
                log.info(
                        "SQL执行, mapperId={}, SQL={}, COST={}ms, ROWS={}, success={}",
                        statement.getId(),
                        sql,
                        cost,
                        rows,
                        success);
            } catch (RuntimeException e) {
                log.warn("SQL执行日志格式化失败, mapperId={}", statement.getId());
            } finally {
                if (previous == null) {
                    executions.remove();
                } else {
                    executions.set(previous);
                }
            }
        }
    }

    /**
     * 按 SQL 词法边界遮盖字符串和数字，删除注释并保留绑定占位符。
     *
     * @param sql 原始 SQL
     * @return 可记录的参数化模板
     */
    private String maskLiterals(String sql) {
        StringBuilder output = new StringBuilder();

        for (int i = 0; i < sql.length(); ) {
            char current = sql.charAt(i);

            // 跳过整段注释，避免备注携带业务数据。
            if (sql.startsWith("/*", i)) {
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? sql.length() : end + 2;
                output.append(' ');
            } else if (sql.startsWith("--", i) || current == '#') {
                int end = sql.indexOf('\n', i);
                i = end < 0 ? sql.length() : end;
                output.append(' ');
            } else if (current == '\'' || current == '"') {
                char quote = current;
                i++;
                boolean closed = false;
                while (i < sql.length()) {
                    char c = sql.charAt(i++);
                    if (c == '\\' && i < sql.length()) {
                        i++;
                    } else if (c == quote) {
                        if (i < sql.length() && sql.charAt(i) == quote) {
                            i++;
                        } else {
                            closed = true;
                            break;
                        }
                    }
                }
                if (! closed) {
                    return "[模板无法记录]";
                }
                output.append('?');
            } else if ((Character.isDigit(current) || current == '.')
                    && (i == 0 || ! Character.isJavaIdentifierPart(sql.charAt(i - 1)))) {
                Matcher matcher = NUMBER.matcher(sql).region(i, sql.length());
                if (matcher.lookingAt()) {
                    output.append('?');
                    i = matcher.end();
                } else {
                    output.append(current);
                    i++;
                }
            } else {
                output.append(current);
                i++;
            }
        }

        return output.toString().replaceAll("\\s+", " ").trim();
    }

}
