package com.solo.framework.web.configuration;

import com.solo.framework.core.properties.SoloFrameworkProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 框架根属性的自动绑定入口。
 */
@EnableConfigurationProperties(SoloFrameworkProperties.class)
public class SoloFrameworkAutoConfiguration {

}
