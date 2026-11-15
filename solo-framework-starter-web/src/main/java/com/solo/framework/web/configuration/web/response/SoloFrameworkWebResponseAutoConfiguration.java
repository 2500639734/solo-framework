package com.solo.framework.web.configuration.web.response;

import com.solo.framework.core.properties.web.response.SoloFrameworkWebResponseProperties;
import com.solo.framework.web.handle.ApiResponseAdvice;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 统一响应处理器自动配置。
 */
@Configuration
@EnableConfigurationProperties(SoloFrameworkWebResponseProperties.class)
public class SoloFrameworkWebResponseAutoConfiguration {

    /**
     * 创建统一响应与异常处理器。
     *
     * @return 统一响应与异常处理器
     */
    @Bean
    @ConditionalOnMissingBean(ApiResponseAdvice.class)
    public ApiResponseAdvice apiResponseAdvice() {
        return new ApiResponseAdvice();
    }

}
