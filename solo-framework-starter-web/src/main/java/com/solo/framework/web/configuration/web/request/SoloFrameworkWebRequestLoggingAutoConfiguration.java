package com.solo.framework.web.configuration.web.request;

import com.solo.framework.core.properties.web.SoloFrameworkWebProperties;
import com.solo.framework.web.filter.HttpRequestLoggingFilter;
import com.solo.framework.web.handle.HttpBodyLoggingAdvice;
import javax.servlet.DispatcherType;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import lombok.Setter;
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
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.handler.MappedInterceptor;

/**
 * HTTP请求日志自动配置。
 */
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(
        prefix = "solo.framework.web.request-logging",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
@EnableConfigurationProperties(SoloFrameworkWebProperties.class)
public class SoloFrameworkWebRequestLoggingAutoConfiguration {

    /**
     * 注册请求体日志副本的转换入口。
     *
     * @return 请求正文日志处理器
     */
    @Bean
    @ConditionalOnMissingBean(HttpBodyLoggingAdvice.class)
    public HttpBodyLoggingAdvice httpBodyLoggingAdvice() {
        return new HttpBodyLoggingAdvice(webProperties.getRequestLogging());
    }

    /**
     * 在 MVC 识别目标接口后记录开始日志，以便应用接口排除规则。
     *
     * @return MVC 请求日志拦截器
     */
    @Bean
    public MappedInterceptor httpRequestLoggingStartInterceptor() {
        return new MappedInterceptor(null, new HandlerInterceptor() {

            /**
             * 在 Controller 执行前记录开始日志，继续原请求处理流程。
             *
             * @param request 当前请求
             * @param response 当前响应
             * @param handler 已匹配的处理器
             * @return 始终继续处理请求
             */
            @Override
            public boolean preHandle(
                    HttpServletRequest request, HttpServletResponse response, Object handler) {
                HttpRequestLoggingFilter.recordRequestStart(request);
                return true;
            }

        });
    }

    @Setter(onMethod_ = {@Autowired})
    private SoloFrameworkWebProperties webProperties;

    /**
     * 在用户和链路过滤器之后注册可替换的 Filter 日志入口。
     *
     * @param customFilters 应用自定义 Filter 提供者
     * @return 请求日志过滤器注册信息
     */
    @Bean
    @ConditionalOnMissingBean(name = "httpRequestLoggingFilterRegistration")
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
