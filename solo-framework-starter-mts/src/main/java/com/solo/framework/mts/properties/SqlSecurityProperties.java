package com.solo.framework.mts.properties;

import lombok.Data;

/**
 * 默认 MyBatis-Plus 链的查询行数兜底配置。
 */
@Data
public class SqlSecurityProperties {

    /**
     * 是否启用最外层结果行数兜底。
     */
    private boolean enabled = false;
    /**
     * 缺少显式 LIMIT 时的最大返回行数，启用后必须为正数。
     */
    private int maxLimit = 1000;

}
