package com.solo.framework.core.properties.web.user;

import lombok.Data;

/**
 * 框架用户信息相关配置。
 */
@Data
public class SoloFrameworkWebUserProperties {

    /**
     * 是否启用用户信息上下文管理，默认开启。
     * 应用未提供用户解析器时使用默认系统用户，提供解析器后使用业务用户。
     */
    private boolean enabled = true;

}
