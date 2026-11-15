package com.solo.framework.web.configuration.web.request;

import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import com.solo.framework.common.util.LogUtil;
import com.solo.framework.core.properties.web.SoloFrameworkWebProperties;
import com.solo.framework.web.filter.HttpRequestLoggingFilter;
import com.solo.framework.web.handle.HttpBodyLoggingAdvice;
import com.solo.framework.web.interceptor.HttpRequestLoggingInterceptor;
import javax.servlet.DispatcherType;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * HTTP请求日志自动配置。
 */
@Slf4j
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(
        prefix = "solo.framework.web.request-logging",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
@EnableConfigurationProperties(SoloFrameworkWebProperties.class)
public class SoloFrameworkWebRequestLoggingAutoConfiguration implements WebMvcConfigurer {

    /**
     * 注册可配置的请求体与响应体日志入口。
     *
     * @return 请求与响应正文日志处理器
     */
    @Bean
    @ConditionalOnMissingBean(HttpBodyLoggingAdvice.class)
    public HttpBodyLoggingAdvice httpBodyLoggingAdvice() {
        return new HttpBodyLoggingAdvice(webProperties.getRequestLogging());
    }

    @Setter(onMethod_ = {@Autowired})
    private SoloFrameworkWebProperties webProperties;

    /**
     * 注册HTTP请求日志拦截器 设置为最高优先级，确保前置处理第一个执行，后置处理最后一个执行
     *
     * @param registry MVC 拦截器注册表
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 只在拦截器模式下注册 MVC 日志入口。
        if (webProperties.getRequestLogging().getMode()
                != com.solo.framework.core.properties.web.request
                        .SoloFrameworkWebRequestLoggingProperties.Mode.INTERCEPTOR) {
            return;
        }

        registry.addInterceptor(
                        new HttpRequestLoggingInterceptor(webProperties.getRequestLogging()))
                .addPathPatterns("/**")
                .order(Ordered.HIGHEST_PRECEDENCE);
        LogUtil.log("HTTP请求日志拦截器已启用", SoloFrameworkLoggingEnum.INFO);
    }
    /**
     * 在用户和链路过滤器之后注册可替换的 Filter 日志入口。
     *
     * @param customFilters 应用自定义 Filter 提供者
     * @return 请求日志过滤器注册信息
     */
    @Bean
    @ConditionalOnMissingBean(name = "httpRequestLoggingFilterRegistration")
    @ConditionalOnProperty(
            prefix = "solo.framework.web.request-logging",
            name = "mode",
            havingValue = "filter")
    public FilterRegistrationBean<HttpRequestLoggingFilter> httpRequestLoggingFilterRegistration(
            ObjectProvider<HttpRequestLoggingFilter> customFilters) {
        // 优先复用应用 Filter，并按请求生命周期设置容器注册信息。
        FilterRegistrationBean<HttpRequestLoggingFilter> registration =
                new FilterRegistrationBean<>();
        registration.setFilter(
                customFilters.getIfAvailable(
                        () -> new HttpRequestLoggingFilter(webProperties.getRequestLogging())));
        registration.setName("soloHttpRequestLogging");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
        registration.setAsyncSupported(true);
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        registration.addUrlPatterns("/*");
        return registration;
    }

}
