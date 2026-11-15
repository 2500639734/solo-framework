package com.solo.framework.core.properties.web.fastjson;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.util.StrUtil;
import com.solo.framework.core.constant.SoloFrameworkPropertiesPrefixConstant;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JSON 编解码、字符集和媒体类型配置。
 */
@Data
@ConfigurationProperties(
        prefix = SoloFrameworkPropertiesPrefixConstant.SOLO_FRAMEWORK_WEB_FAST_JSON_PREFIX)
public class SoloFrameworkWebFastJsonProperties {

    /**
     * fast json 编码（Http） {@link java.nio.charset.StandardCharsets}
     */
    private String httpChartSet;

    /**
     * fast json 支持的媒体类型（Http） 全小写 {@link org.springframework.http.MediaType}
     */
    private Set<String> supportedMediaTypes;

    /**
     * fast json 编码（序列化 / 反序列化） {@link java.nio.charset.StandardCharsets}
     */
    private String chartSet;

    /**
     * 日期格式 {@link cn.hutool.core.date.DatePattern}
     */
    private String dateFormat;

    /**
     * fast json 反序列化配置 标准驼峰格式(首字母小写) {@link com.alibaba.fastjson2.JSONReader.Feature}
     */
    private Set<String> readerFeatures;

    /**
     * fast json 序列化配置 标准驼峰格式(首字母小写) {@link com.alibaba.fastjson2.JSONWriter.Feature}
     */
    private Set<String> writerFeatures;

    /*
     ********************************* 默认值方法 start ************************************
     *** 没有配置 || 仅配置key, value 为null或''时
     ***    - 使用默认配置
     *** 不以get作为方法前缀, 避免被错误识别为配置文件提示
     */

    /**
     * 读取 HTTP 编解码字符集，未配置时使用框架默认值。
     *
     * @return 配置或框架默认的 HTTP 字符集名称
     */
    public String httpChartSetIfNullDefault() {
        return StrUtil.blankToDefault(httpChartSet, StandardCharsets.UTF_8.name());
    }

    /**
     * 读取支持的媒体类型，未配置时使用框架默认集合。
     *
     * @return 配置或框架默认的媒体类型集合
     */
    public Set<String> supportedMediaTypesIfNullDefault() {
        return CollUtil.defaultIfEmpty(
                supportedMediaTypes, CollUtil.newHashSet("application/json"));
    }

    /**
     * 读取 JSON 字符集，未配置时使用框架默认值。
     *
     * @return 配置或框架默认的 JSON 字符集名称
     */
    public String chartSetIfNullDefault() {
        return StrUtil.blankToDefault(chartSet, StandardCharsets.UTF_8.name());
    }

    /**
     * 读取日期输出格式，未配置时使用框架默认格式。
     *
     * @return 配置或框架默认的日期格式
     */
    public String dateFormatIfNullDefault() {
        return StrUtil.blankToDefault(dateFormat, DatePattern.NORM_DATETIME_PATTERN);
    }

    /**
     * 读取 JSON 反序列化特性，未配置时使用默认集合。
     *
     * @return 配置或框架默认的 JSON 读取特性集合
     */
    public Set<String> readerFeaturesIfNullDefault() {
        return CollUtil.defaultIfEmpty(
                readerFeatures, CollUtil.newHashSet("fieldBased", "supportArrayToBean"));
    }

    /**
     * 读取 JSON 序列化特性，未配置时使用默认集合。
     *
     * @return 配置或框架默认的 JSON 写出特性集合
     */
    public Set<String> writerFeaturesIfNullDefault() {
        return CollUtil.defaultIfEmpty(writerFeatures, CollUtil.newHashSet("prettyFormat"));
    }

}
