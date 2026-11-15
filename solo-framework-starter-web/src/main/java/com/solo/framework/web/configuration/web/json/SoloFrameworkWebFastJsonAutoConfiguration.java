package com.solo.framework.web.configuration.web.json;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONReader;
import com.alibaba.fastjson2.JSONWriter;
import com.alibaba.fastjson2.filter.ContextValueFilter;
import com.alibaba.fastjson2.filter.Filter;
import com.alibaba.fastjson2.support.config.FastJsonConfig;
import com.alibaba.fastjson2.support.spring.http.converter.FastJsonHttpMessageConverter;
import com.solo.framework.core.properties.web.fastjson.SoloFrameworkWebFastJsonProperties;
import com.solo.framework.web.serializer.SensitiveFormatFilter;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

/**
 * FastJSON 消息转换与字段脱敏自动配置。
 */
@Configuration
@EnableConfigurationProperties(SoloFrameworkWebFastJsonProperties.class)
public class SoloFrameworkWebFastJsonAutoConfiguration {

    @Setter(onMethod_ = {@Autowired})
    private SoloFrameworkWebFastJsonProperties soloFrameworkWebFastJsonProperties;

    /**
     * 使用应用提供的 JSON 配置构建转换器，并合并字段脱敏过滤器。
     *
     * @param config 应用配置
     * @return 合并应用配置和脱敏规则的 HTTP 消息转换器
     */
    @Bean
    @ConditionalOnMissingBean(FastJsonHttpMessageConverter.class)
    public FastJsonHttpMessageConverter fastJsonHttpMessageConverter(FastJsonConfig config) {
        FastJsonHttpMessageConverter fastJsonHttpMessageConverter =
                new FastJsonHttpMessageConverter();
        Filter[] filters = config.getWriterFilters();
        List<Filter> combined = new ArrayList<>();
        ContextValueFilter effective = null;

        if (filters != null) {
            for (Filter filter : filters) {
                if (filter instanceof ContextValueFilter) {
                    // FastJSON 2.0.52 同类上下文过滤器以最后一个为准。
                    effective = (ContextValueFilter) filter;
                } else {
                    combined.add(filter);
                }
            }
        }

        combined.add(
                effective instanceof SensitiveFormatFilter
                        ? effective
                        : new SensitiveFormatFilter(effective));
        config.setWriterFilters(combined.toArray(new Filter[0]));
        fastJsonHttpMessageConverter.setFastJsonConfig(config);
        fastJsonHttpMessageConverter.setDefaultCharset(
                Charset.forName(soloFrameworkWebFastJsonProperties.httpChartSetIfNullDefault()));
        fastJsonHttpMessageConverter.setSupportedMediaTypes(
                soloFrameworkWebFastJsonProperties
                        .supportedMediaTypesIfNullDefault()
                        .stream()
                        .map(MediaType::parseMediaType)
                        .collect(Collectors.toList()));
        return fastJsonHttpMessageConverter;
    }

    /**
     * 根据框架属性创建默认 JSON 读写配置。
     *
     * @return 默认 JSON 读写配置
     */
    @Bean
    @ConditionalOnMissingBean(FastJsonConfig.class)
    public FastJsonConfig fastJsonConfig() {
        // 为默认 JSON 配置安装字段脱敏规则。
        FastJsonConfig fastJsonConfig = new FastJsonConfig();
        fastJsonConfig.setWriterFilters(new SensitiveFormatFilter());

        // 按配置映射字符集、日期格式及读写特性。
        fastJsonConfig.setCharset(
                Charset.forName(soloFrameworkWebFastJsonProperties.chartSetIfNullDefault()));
        fastJsonConfig.setDateFormat(soloFrameworkWebFastJsonProperties.dateFormatIfNullDefault());
        fastJsonConfig.setReaderFeatures(
                soloFrameworkWebFastJsonProperties
                        .readerFeaturesIfNullDefault()
                        .stream()
                        .map(r -> JSONReader.Feature.valueOf(StrUtil.upperFirst(r)))
                        .toArray(JSONReader.Feature[]::new));
        fastJsonConfig.setWriterFeatures(
                soloFrameworkWebFastJsonProperties
                        .writerFeaturesIfNullDefault()
                        .stream()
                        .map(w -> JSONWriter.Feature.valueOf(StrUtil.upperFirst(w)))
                        .toArray(JSONWriter.Feature[]::new));
        return fastJsonConfig;
    }

}
