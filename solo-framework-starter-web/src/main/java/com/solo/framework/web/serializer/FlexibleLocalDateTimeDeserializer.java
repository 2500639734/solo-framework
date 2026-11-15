package com.solo.framework.web.serializer;

import com.alibaba.fastjson2.JSONReader;
import com.alibaba.fastjson2.reader.ObjectReader;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import java.io.IOException;
import java.lang.reflect.Type;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;

/**
 * 通过字段注解显式启用的多格式日期时间读取器。
 */
public class FlexibleLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime>
        implements ObjectReader<LocalDateTime> {

    private static final List<DateTimeFormatter> FORMATS =
            Arrays.asList(
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss:SSS"),
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"),
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

    /**
     * 读取字段文本并按声明格式转换为日期时间。
     *
     * @param parser Jackson 输入解析器
     * @param context 当前执行上下文
     * @return 按显式目标类型读取的单个对象
     * @throws IOException 当前操作无法完成时抛出
     */
    @Override
    public LocalDateTime deserialize(JsonParser parser, DeserializationContext context)
            throws IOException {
        try {
            return parse(parser.getValueAsString());
        } catch (IllegalArgumentException e) {
            throw JsonMappingException.from(parser, "时间格式不正确");
        }
    }

    /**
     * 从 FastJSON 输入中读取并转换日期时间。
     *
     * @param reader FastJSON 输入读取器
     * @param type 目标类型
     * @param name 目标名称
     * @param features FastJSON 读取特性
     * @return 按支持格式解析的本地日期时间
     */
    @Override
    public LocalDateTime readObject(JSONReader reader, Type type, Object name, long features) {
        String value = reader.readString();
        return value == null ? null : parse(value);
    }

    /**
     * 按支持的三种文本格式依次解析。
     *
     * @param value 待处理的值
     * @return 按支持格式解析的本地日期时间
     */
    private static LocalDateTime parse(String value) {
        if (value != null) {
            for (DateTimeFormatter format : FORMATS) {
                try {
                    return LocalDateTime.parse(value, format);
                } catch (DateTimeParseException ignored) {
                    // 当前格式未命中时继续尝试下一种已声明格式。
                }
            }
        }

        throw new IllegalArgumentException("时间格式不正确");
    }

}
