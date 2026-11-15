package com.solo.framework.core.properties.web;

import com.solo.framework.core.constant.SoloFrameworkPropertiesPrefixConstant;
import com.solo.framework.core.properties.web.fastjson.SoloFrameworkWebFastJsonProperties;
import com.solo.framework.core.properties.web.internation.SoloFrameworkWebInternationProperties;
import com.solo.framework.core.properties.web.remote.SoloFrameworkWebRemoteProperties;
import com.solo.framework.core.properties.web.request.SoloFrameworkWebRequestLoggingProperties;
import com.solo.framework.core.properties.web.response.SoloFrameworkWebResponseProperties;
import com.solo.framework.core.properties.web.swagger.SoloFrameworkWebSwaggerProperties;
import com.solo.framework.core.properties.web.trace.SoloFrameworkWebTraceProperties;
import com.solo.framework.core.properties.web.user.SoloFrameworkWebUserProperties;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Web 各项基础能力的组合配置。
 */
@Data
@ConfigurationProperties(prefix = SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_WEB_PREFIX)
public class SoloFrameworkWebProperties {

    /**
     * 框架swagger相关配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebSwaggerProperties swagger = new SoloFrameworkWebSwaggerProperties();

    /**
     * 框架fast json相关配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebFastJsonProperties fastjson = new SoloFrameworkWebFastJsonProperties();

    /**
     * 框架response相关配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebResponseProperties response = new SoloFrameworkWebResponseProperties();

    /**
     * 框架internation相关配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebInternationProperties internation =
            new SoloFrameworkWebInternationProperties();

    /**
     * 框架HTTP请求日志相关配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebRequestLoggingProperties requestLogging =
            new SoloFrameworkWebRequestLoggingProperties();

    /**
     * 框架远程调用相关配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebRemoteProperties remote = new SoloFrameworkWebRemoteProperties();

    /**
     * 框架用户信息相关配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebUserProperties user = new SoloFrameworkWebUserProperties();

    /**
     * 框架TraceId相关配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebTraceProperties trace = new SoloFrameworkWebTraceProperties();

}
