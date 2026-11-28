package com.solo.framework.web.configuration.web;

import com.alibaba.fastjson2.support.spring.http.converter.FastJsonHttpMessageConverter;
import com.solo.framework.core.constant.SoloFrameworkPropertiesPrefixConstant;
import com.solo.framework.core.properties.web.SoloFrameworkWebProperties;
import com.solo.framework.core.user.ISoloFrameworkUser;
import com.solo.framework.web.filter.SoloFrameworkTraceIdFilter;
import com.solo.framework.web.filter.SoloFrameworkUserFilter;
import com.solo.framework.web.trace.DefaultSoloFrameworkTraceId;
import com.solo.framework.web.trace.ISoloFrameworkTraceId;
import com.solo.framework.web.user.DefaultSoloFrameworkUser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import javax.servlet.Filter;
import javax.servlet.http.HttpServletResponse;
import lombok.Setter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.filter.CharacterEncodingFilter;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 字符编码、用户及链路过滤器自动配置。
 */
@Configuration
@EnableConfigurationProperties({SoloFrameworkWebProperties.class})
public class SoloFrameworkWebAutoConfiguration implements WebMvcConfigurer {

    @Setter(onMethod_ = {@Autowired})
    private FastJsonHttpMessageConverter fastJsonHttpMessageConverter;

    /**
     * 关闭接口文档时屏蔽文档入口，覆盖由静态资源直接提供的 Knife4j 页面。
     *
     * @return 文档入口过滤器注册信息
     */
    @Bean
    @ConditionalOnProperty(
            name =
                    SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_WEB_SWAGGER_PREFIX
                            + ".enabled",
            havingValue = "false")
    public FilterRegistrationBean<Filter> disabledSwaggerFilterRegistration() {
        // 在静态资源处理前返回 404，避免关闭文档后仍能加载入口页面。
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>();
        registration.setFilter(
                (request, response, chain) ->
                        ((HttpServletResponse) response)
                                .sendError(HttpServletResponse.SC_NOT_FOUND));
        registration.setName("soloDisabledSwagger");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns(
                "/doc.html", "/doc.html/*",
                "/swagger-ui.html", "/swagger-ui/*",
                "/swagger-resources", "/swagger-resources/*",
                "/v2/api-docs", "/v2/api-docs/*",
                "/v3/api-docs", "/v3/api-docs/*");
        return registration;
    }

    /**
     * 创建使用 UTF-8 的请求字符编码过滤器。
     *
     * @return 使用 UTF-8 的字符编码过滤器
     */
    @Bean
    @ConditionalOnMissingBean(CharacterEncodingFilter.class)
    public CharacterEncodingFilter characterEncodingFilter() {
        // 统一请求字符编码后交由容器管理过滤器。
        CharacterEncodingFilter encodingFilter = new CharacterEncodingFilter();
        encodingFilter.setEncoding(StandardCharsets.UTF_8.name());
        encodingFilter.setForceEncoding(true);
        return encodingFilter;
    }

    /**
     * 提供未配置业务用户解析器时使用的默认系统用户实现。
     *
     * @return 返回系统用户的默认解析器
     */
    @Bean
    @ConditionalOnMissingBean(ISoloFrameworkUser.class)
    @ConditionalOnProperty(
            name =
                    SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_WEB_USER_PREFIX
                            + ".enabled",
            havingValue = "true",
            matchIfMissing = true)
    public ISoloFrameworkUser defaultSoloFrameworkUser() {
        return new DefaultSoloFrameworkUser();
    }

    /**
     * 用户信息过滤器注册, 优先级高于 TraceId 过滤器, 确保用户信息先被设置
     *
     * @param soloFrameworkUserProvider 当前方法使用的 soloFrameworkUserProvider
     * @return 包含用户解析器和顺序信息的过滤器注册信息
     */
    @Bean
    @ConditionalOnProperty(
            name =
                    SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_WEB_USER_PREFIX
                            + ".enabled",
            havingValue = "true",
            matchIfMissing = true)
    public FilterRegistrationBean<SoloFrameworkUserFilter> userFilterRegistrationBean(
            ObjectProvider<ISoloFrameworkUser> soloFrameworkUserProvider) {
        // 仅在用户解析器可用时配置过滤器及其请求顺序。
        FilterRegistrationBean<SoloFrameworkUserFilter> registrationBean =
                new FilterRegistrationBean<>();
        ISoloFrameworkUser soloFrameworkUser = soloFrameworkUserProvider.getIfAvailable();

        if (Objects.nonNull(soloFrameworkUser)) {
            registrationBean.setFilter(new SoloFrameworkUserFilter(soloFrameworkUser));
            registrationBean.addUrlPatterns("/*");
            registrationBean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        }

        return registrationBean;
    }

    /**
     * 默认TraceId实现
     *
     * @return 默认链路标识解析器
     */
    @Bean
    @ConditionalOnMissingBean(ISoloFrameworkTraceId.class)
    @ConditionalOnProperty(
            name =
                    SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_WEB_TRACE_PREFIX
                            + ".enabled",
            havingValue = "true",
            matchIfMissing = true)
    public ISoloFrameworkTraceId defaultSoloFrameworkTraceId() {
        return new DefaultSoloFrameworkTraceId();
    }

    /**
     * TraceId过滤器注册
     *
     * @param soloFrameworkTraceIdProvider 当前方法使用的 soloFrameworkTraceIdProvider
     * @return 包含链路解析器和顺序信息的过滤器注册信息
     */
    @Bean
    @ConditionalOnProperty(
            name =
                    SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_WEB_TRACE_PREFIX
                            + ".enabled",
            havingValue = "true",
            matchIfMissing = true)
    public FilterRegistrationBean<SoloFrameworkTraceIdFilter> traceIdFilterRegistrationBean(
            ObjectProvider<ISoloFrameworkTraceId> soloFrameworkTraceIdProvider) {
        // 按当前链路解析器创建过滤器，并设置上下文清理作用域。
        FilterRegistrationBean<SoloFrameworkTraceIdFilter> registrationBean =
                new FilterRegistrationBean<>();
        ISoloFrameworkTraceId soloFrameworkTraceId = soloFrameworkTraceIdProvider.getIfAvailable();

        if (Objects.nonNull(soloFrameworkTraceId)) {
            registrationBean.setFilter(new SoloFrameworkTraceIdFilter(soloFrameworkTraceId));
            registrationBean.addUrlPatterns("/*");
            registrationBean.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        }

        return registrationBean;
    }

    /**
     * 将当前配置的消息转换器加入 MVC 转换器链。
     *
     * @param converters 当前方法使用的 converters
     */
    @Override
    public void configureMessageConverters(List<HttpMessageConverter<?>> converters) {
        converters.add(0, fastJsonHttpMessageConverter);
    }

}
