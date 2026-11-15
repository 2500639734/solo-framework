package com.solo.framework.core.properties.web.swagger;

import com.solo.framework.core.constant.SoloFrameworkPropertiesPrefixConstant;
import com.solo.framework.core.properties.web.swagger.concat.SoloFrameworkWebSwaggerConcatProperties;
import java.util.Set;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Swagger 和 Knife4j 文档元信息配置。
 */
@Data
@ConfigurationProperties(
        prefix = SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_WEB_SWAGGER_PREFIX)
public class SoloFrameworkWebSwaggerProperties {

    /**
     * 是否启用swagger
     */
    private boolean enabled = true;

    /**
     * swagger扫描的包名
     */
    private Set<String> basePackages;

    /**
     * swagger文档标题
     */
    private String title = "API Documentation";

    /**
     * swagger文档描述
     */
    private String description;

    /**
     * 条款跳转地址
     */
    private String termsOfServiceUrl;

    /**
     * 文档版本
     */
    private String version = "v1.0.0";

    /**
     * swagger文档联系人配置
     */
    @NestedConfigurationProperty
    private SoloFrameworkWebSwaggerConcatProperties concat =
            new SoloFrameworkWebSwaggerConcatProperties();

}
