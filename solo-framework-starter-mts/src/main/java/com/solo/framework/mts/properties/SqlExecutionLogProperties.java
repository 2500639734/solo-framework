package com.solo.framework.mts.properties;

import lombok.Data;

/**
 * SQL 执行日志配置，模板中的字面量及绑定参数均不输出原值。
 */
@Data
public class SqlExecutionLogProperties {

    /**
     * 是否启用执行日志。
     */
    private boolean enabled = false;
    /**
     * 是否输出经过字面量遮盖的 SQL 模板。
     */
    private boolean logSql = true;
    /**
     * 启用执行日志时关闭 MyBatis 原生日志，避免重复输出绑定值。
     */
    private boolean suppressNativeLog = true;
    /**
     * SQL 模板输出长度上限。
     */
    private int maxLength = 4000;

}
