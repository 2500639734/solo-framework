package com.solo.framework.mts.properties;

import com.solo.framework.core.constant.SoloFrameworkPropertiesPrefixConstant;
import lombok.Data;
import org.apache.ibatis.logging.Log;
import org.apache.ibatis.logging.slf4j.Slf4jImpl;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * MyBatis Plus 相关配置。
 */
@Data
@ConfigurationProperties(prefix = SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_MTS_PREFIX)
public class SoloFrameworkMtsProperties {

    /**
     * 默认插件链的 SQL 行数兜底配置。
     */
    @NestedConfigurationProperty
    private SqlSecurityProperties sqlSecurity = new SqlSecurityProperties();
    /**
     * 可选的 SQL 执行日志配置。
     */
    @NestedConfigurationProperty
    private SqlExecutionLogProperties sqlExecutionLog = new SqlExecutionLogProperties();

    /**
     * SQL 日志实现，默认由 SLF4J 日志级别控制。
     */
    private Class<? extends Log> sqlLogImpl = Slf4jImpl.class;

    /**
     * 数据源连接池配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkMtsDataSourceProperties datasource =
            new SoloFrameworkMtsDataSourceProperties();

    /**
     * 全局配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkMtsGlobalConfigProperties globalConfig =
            new SoloFrameworkMtsGlobalConfigProperties();

    /**
     * 是否启用默认元数据处理器（自动填充创建时间、更新时间、逻辑删除字段）
     */
    private Boolean enableMetaObjectHandler = true;

}
