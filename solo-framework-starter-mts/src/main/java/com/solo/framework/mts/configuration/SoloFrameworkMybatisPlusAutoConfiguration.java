package com.solo.framework.mts.configuration;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.autoconfigure.ConfigurationCustomizer;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusProperties;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.solo.framework.core.constant.SoloFrameworkPropertiesPrefixConstant;
import com.solo.framework.mts.handler.DefaultMetaObjectHandler;
import com.solo.framework.mts.interceptor.SqlLogExecutorPlugin;
import com.solo.framework.mts.interceptor.SqlSecurityInterceptor;
import com.solo.framework.mts.properties.SoloFrameworkMtsDataSourceProperties;
import com.solo.framework.mts.properties.SoloFrameworkMtsGlobalConfigProperties;
import com.solo.framework.mts.properties.SoloFrameworkMtsProperties;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.LocalCacheScope;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * MyBatis-Plus 数据源、插件、日志和基础填充自动配置。
 */
@Configuration
@ConditionalOnClass(MybatisPlusInterceptor.class)
@AutoConfigureBefore(MybatisPlusAutoConfiguration.class)
@EnableConfigurationProperties({MybatisPlusProperties.class, SoloFrameworkMtsProperties.class})
public class SoloFrameworkMybatisPlusAutoConfiguration {

    /**
     * 默认数据源配置（HikariCP）
     *
     * @param properties 模块配置
     * @param mtsProperties MyBatis-Plus 模块配置
     * @return 按当前参数创建的数据源
     */
    @Bean
    @ConditionalOnMissingBean(DataSource.class)
    public DataSource dataSource(
            DataSourceProperties properties, SoloFrameworkMtsProperties mtsProperties) {
        SoloFrameworkMtsDataSourceProperties dsProps = mtsProperties.getDatasource();

        HikariDataSource dataSource =
                properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();

        // 使用配置的连接池参数
        dataSource.setMaximumPoolSize(dsProps.getMaximumPoolSize());
        dataSource.setMinimumIdle(dsProps.getMinimumIdle());
        dataSource.setIdleTimeout(dsProps.getIdleTimeout());
        dataSource.setConnectionTimeout(dsProps.getConnectionTimeout());
        dataSource.setMaxLifetime(dsProps.getMaxLifetime());
        return dataSource;
    }

    /**
     * 默认插件配置
     *
     * @param properties MyBatis 模块配置
     * @return 完成插件顺序配置的 MyBatis-Plus 拦截器
     */
    @Bean
    @ConditionalOnMissingBean
    @Order(Ordered.LOWEST_PRECEDENCE)
    public MybatisPlusInterceptor mybatisPlusInterceptor(SoloFrameworkMtsProperties properties) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        // 乐观锁插件
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());

        // 分页插件
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));

        // 兜底插件位于分页之后，分页参数及显式 LIMIT 仍由调用方控制。
        if (properties.getSqlSecurity().isEnabled()) {
            interceptor.addInnerInterceptor(
                    new SqlSecurityInterceptor(properties.getSqlSecurity().getMaxLimit()));
        }

        return interceptor;
    }

    /**
     * 默认全局配置（包含逻辑删除配置）
     *
     * @param mtsProperties MyBatis-Plus 模块配置
     * @return 当前数据模型使用的全局配置
     */
    @Bean
    @ConditionalOnMissingBean
    public GlobalConfig globalConfig(SoloFrameworkMtsProperties mtsProperties) {
        SoloFrameworkMtsGlobalConfigProperties gcProps = mtsProperties.getGlobalConfig();

        GlobalConfig.DbConfig dbConfig = new GlobalConfig.DbConfig();

        // 使用配置的全局参数
        dbConfig.setIdType(gcProps.getIdType());
        dbConfig.setLogicDeleteField(gcProps.getLogicDeleteField());
        dbConfig.setLogicDeleteValue(gcProps.getLogicDeleteValue());
        dbConfig.setLogicNotDeleteValue(gcProps.getLogicNotDeleteValue());
        dbConfig.setTableUnderline(gcProps.getTableUnderline());

        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.setDbConfig(dbConfig);
        globalConfig.setBanner(gcProps.getBanner());
        return globalConfig;
    }

    /**
     * MyBatis 配置自定义器（配置SQL日志、驼峰命名、懒加载等）
     *
     * @param properties 模块配置
     * @return 应用日志及映射规则的 MyBatis 配置回调
     */
    @Bean
    @ConditionalOnMissingBean
    public ConfigurationCustomizer configurationCustomizer(SoloFrameworkMtsProperties properties) {
        return configuration -> {
            configuration.setMapUnderscoreToCamelCase(true);
            configuration.setCacheEnabled(false);
            configuration.setDefaultExecutorType(ExecutorType.SIMPLE);
            configuration.setLocalCacheScope(LocalCacheScope.STATEMENT);
            configuration.setLogImpl(
                    properties.getSqlExecutionLog().isEnabled()
                                    && properties.getSqlExecutionLog().isSuppressNativeLog()
                            ? org.apache.ibatis.logging.nologging.NoLoggingImpl.class
                            : properties.getSqlLogImpl());
            configuration.setLazyLoadingEnabled(true);
            configuration.setAggressiveLazyLoading(false);
            configuration.setJdbcTypeForNull(null);
        };
    }

    /**
     * 默认元数据处理器（自动填充创建时间、更新时间、逻辑删除字段）
     *
     * @return 默认基础字段填充器
     */
    @Bean
    @ConditionalOnMissingBean(MetaObjectHandler.class)
    @ConditionalOnProperty(
            name =
                    SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_MTS_PREFIX
                            + ".enableMetaObjectHandler",
            havingValue = "true",
            matchIfMissing = true)
    public MetaObjectHandler defaultMetaObjectHandler() {
        return new DefaultMetaObjectHandler();
    }

    /**
     * 在 MyBatis-Plus 内层记录改写后的 SQL。
     *
     * @param properties MyBatis 模块配置
     * @return SQL 执行日志插件
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnMissingBean(SqlLogExecutorPlugin.class)
    @ConditionalOnProperty(
            prefix = "solo.framework.mts.sql-execution-log",
            name = "enabled",
            havingValue = "true")
    public SqlLogExecutorPlugin sqlLogExecutorPlugin(SoloFrameworkMtsProperties properties) {
        return new SqlLogExecutorPlugin(properties.getSqlExecutionLog());
    }

}
