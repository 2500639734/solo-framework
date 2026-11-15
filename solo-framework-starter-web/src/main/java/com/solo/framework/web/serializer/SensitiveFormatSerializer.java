package com.solo.framework.web.serializer;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.ser.ContextualSerializer;
import com.solo.framework.web.annotation.SensitiveFormat;
import java.io.IOException;

/**
 * Jackson 字符串脱敏序列化器，同时提供 FastJSON 共用的格式化方法。
 */
public class SensitiveFormatSerializer extends JsonSerializer<String>
        implements ContextualSerializer {

    private final int prefix;
    private final int suffix;
    private final char mask;

    /**
     * 创建当前数据模型的无参实例。
     */
    public SensitiveFormatSerializer() {
        this(4, 4, '*');
    }

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param prefix 前部保留字符数
     * @param suffix 尾部保留字符数
     * @param mask 遮盖字符
     */
    public SensitiveFormatSerializer(int prefix, int suffix, char mask) {
        // 负保留长度无法形成有效区间，在创建字段规则时及时拒绝。
        if (prefix < 0 || suffix < 0) {
            throw new IllegalArgumentException("脱敏保留长度必须大于等于零");
        }

        // 字段上下文独立保存规则，避免序列化缓存串用其他字段配置。
        this.prefix = prefix;
        this.suffix = suffix;
        this.mask = mask;
    }

    /**
     * 按前后保留规则遮盖文本，短文本全部遮盖。
     *
     * @param value 原文本
     * @return 遮盖结果，空值仍为空
     */
    public String format(String value) {
        // 空值保持字段原有空值语义。
        if (value == null) {
            return null;
        }

        // 按 Unicode 码点确定保留区间，避免截断代理字符。
        int length = value.codePointCount(0, value.length());
        boolean hideAll = (long) prefix + suffix >= length;
        int start = hideAll ? 0 : prefix;
        int end = hideAll ? length : length - suffix;

        // 组装保留前缀、遮盖区间和保留后缀。
        StringBuilder result = new StringBuilder();
        result.append(value, 0, value.offsetByCodePoints(0, start));

        for (int i = start; i < end; i++) {
            result.append(mask);
        }

        result.append(value.substring(value.offsetByCodePoints(0, end)));
        return result.toString();
    }

    /**
     * 按当前字段规则将值写入 JSON 输出。
     *
     * @param value 待处理的值
     * @param generator JSON 输出器
     * @param provider 当前序列化上下文
     * @throws IOException 当前操作无法完成时抛出
     */
    @Override
    public void serialize(String value, JsonGenerator generator, SerializerProvider provider)
            throws IOException {
        generator.writeString(format(value));
    }

    /**
     * 根据当前属性上的脱敏注解创建对应序列化器。
     *
     * @param provider 当前序列化上下文
     * @param property 序列化属性描述
     * @return 符合当前属性规则的序列化器
     */
    @Override
    public JsonSerializer<?> createContextual(SerializerProvider provider, BeanProperty property) {
        SensitiveFormat annotation =
                property == null ? null : property.getAnnotation(SensitiveFormat.class);
        return annotation == null
                ? this
                : new SensitiveFormatSerializer(
                        annotation.prefixKeep(), annotation.suffixKeep(), annotation.maskChar());
    }

}
