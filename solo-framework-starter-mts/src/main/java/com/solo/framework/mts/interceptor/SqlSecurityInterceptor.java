package com.solo.framework.mts.interceptor;

import com.baomidou.mybatisplus.core.toolkit.ParameterUtils;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.*;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

/**
 * 可选的 MySQL 查询结果行数兜底插件。默认链可通过配置启用，应用也可显式注册，解析失败时保留原查询。
 */
@Slf4j
public class SqlSecurityInterceptor implements InnerInterceptor {

    private final int maxLimit;

    /**
     * 创建查询结果行数限制插件。
     *
     * @param maxLimit 未指定 LIMIT 的查询最多返回的行数，必须大于零
     */
    public SqlSecurityInterceptor(int maxLimit) {
        if (maxLimit <= 0) {
            throw new IllegalArgumentException("查询行数上限必须大于零");
        }

        this.maxLimit = maxLimit;
    }

    /**
     * 在查询执行前为最外层结果补充 LIMIT。
     *
     * @param executor MyBatis 执行器
     * @param ms 映射语句
     * @param parameter 查询参数
     * @param rowBounds 内存分页参数
     * @param resultHandler 结果处理器
     * @param boundSql 实际执行的 SQL 及绑定参数
     */
    @Override
    public void beforeQuery(
            Executor executor,
            MappedStatement ms,
            Object parameter,
            RowBounds rowBounds,
            ResultHandler resultHandler,
            BoundSql boundSql) {
        if (ms.getSqlCommandType() != SqlCommandType.SELECT
                || ParameterUtils.findPage(parameter).isPresent()) {
            return;
        }

        if (rowBounds.getOffset() != RowBounds.NO_ROW_OFFSET
                || rowBounds.getLimit() != RowBounds.NO_ROW_LIMIT) {
            return;
        }

        String originalSql = boundSql.getSql();

        if (originalSql == null || originalSql.trim().isEmpty()) {
            return;
        }

        // MySQL 可执行注释包含查询语义，JSQLParser 重建 SQL 时会丢弃其内容。
        if (originalSql.contains("/*!")) {
            return;
        }

        try {
            Statement statement = CCJSqlParserUtil.parse(originalSql);
            if (statement instanceof Select && addLimit(((Select) statement).getSelectBody())) {
                PluginUtils.mpBoundSql(boundSql).sql(statement.toString());
                log.debug("已补充查询行数上限, statementId={}, maxLimit={}", ms.getId(), maxLimit);
            }
        } catch (Exception e) {
            // 解析异常可能携带 SQL 内容，日志仅记录语句标识。
            log.warn("查询行数限制解析失败，保留原查询, statementId={}", ms.getId());
        }
    }

    /**
     * 仅在最外层没有显式限制时补充 LIMIT，保持子查询及联合查询分支的语义。
     *
     * @param body 最外层查询体
     * @return 是否补充了 LIMIT
     */
    private boolean addLimit(SelectBody body) {
        // 只为最外层结果准备限制，保留已有显式分页语义。
        Limit limit = new Limit();
        limit.setRowCount(new LongValue(maxLimit));

        if (body instanceof PlainSelect) {
            PlainSelect select = (PlainSelect) body;
            if (select.getLimit() != null
                    || select.getFetch() != null
                    || select.getTop() != null
                    || select.getOffset() != null) {
                return false;
            }
            select.setLimit(limit);
            return true;
        }

        if (body instanceof SetOperationList) {
            SetOperationList select = (SetOperationList) body;
            if (select.getLimit() != null
                    || select.getFetch() != null
                    || select.getOffset() != null
                    || hasUnbracketedTailLimit(select)) {
                return false;
            }
            select.setLimit(limit);
            return true;
        }

        return false;
    }

    /**
     * 识别 JSQLParser 4.4 将 UNION 全局 LIMIT 放在最后一个无括号分支的情况。
     *
     * @param select 联合查询
     * @return 尾部是否已经带有作用于整体结果的限制
     */
    private boolean hasUnbracketedTailLimit(SetOperationList select) {
        // 检查联合查询最后一支及其括号状态。
        List<SelectBody> branches = select.getSelects();
        int last = branches.size() - 1;
        List<Boolean> brackets = select.getBrackets();

        if (brackets != null && Boolean.TRUE.equals(brackets.get(last))) {
            return false;
        }

        // 尾支未加括号时，其 LIMIT 可能代表整体查询限制。
        SelectBody tail = branches.get(last);

        if (tail instanceof PlainSelect) {
            PlainSelect plain = (PlainSelect) tail;
            return plain.getLimit() != null
                    || plain.getFetch() != null
                    || plain.getOffset() != null;
        }

        if (tail instanceof SetOperationList) {
            SetOperationList nested = (SetOperationList) tail;
            return nested.getLimit() != null
                    || nested.getFetch() != null
                    || nested.getOffset() != null;
        }

        return false;
    }

}
