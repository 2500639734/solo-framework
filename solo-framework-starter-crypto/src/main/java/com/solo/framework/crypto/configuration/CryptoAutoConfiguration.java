package com.solo.framework.crypto.configuration;

import com.solo.framework.crypto.spi.HttpCryptoProvider;
import com.solo.framework.crypto.web.CryptoEndpointInterceptor;
import com.solo.framework.crypto.web.HttpCryptoAdvice;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 应用提供协议处理器时装配 HTTP 自动加解密。
 */
@Configuration
@EnableConfigurationProperties(CryptoProperties.class)
@ConditionalOnProperty(
        prefix = "solo.framework.crypto",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class CryptoAutoConfiguration implements WebMvcConfigurer {

    private final org.springframework.beans.factory.ObjectProvider<HttpCryptoProvider> providers;

    /**
     * 接收应用处理器的延迟提供者。
     *
     * @param providers 应用处理器提供者
     */
    public CryptoAutoConfiguration(
            org.springframework.beans.factory.ObjectProvider<HttpCryptoProvider> providers) {
        this.providers = providers;
    }

    /**
     * 将当前模块的接口拦截规则注册到 MVC 调用链。
     *
     * @param registry 当前方法使用的 registry
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(
                new CryptoEndpointInterceptor(() -> providers.getIfAvailable() != null));
    }

    /**
     * 复用应用的加解密处理器创建消息入口。
     *
     * @param provider 应用协议处理器
     * @param properties 模块配置
     * @return HTTP 自动加解密适配器
     */
    @Bean
    @ConditionalOnMissingBean(HttpCryptoAdvice.class)
    @ConditionalOnBean(HttpCryptoProvider.class)
    public HttpCryptoAdvice httpCryptoAdvice(
            HttpCryptoProvider provider, CryptoProperties properties) {
        return new HttpCryptoAdvice(provider, properties.getMaxRequestBytes());
    }

}
