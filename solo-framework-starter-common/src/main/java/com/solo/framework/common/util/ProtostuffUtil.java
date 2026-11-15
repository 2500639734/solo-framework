package com.solo.framework.common.util;

import io.protostuff.LinkedBuffer;
import io.protostuff.ProtostuffIOUtil;
import io.protostuff.Schema;
import io.protostuff.runtime.RuntimeSchema;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 可选 Protostuff 编解码，单对象沿用单元素列表的二进制格式。
 */
public final class ProtostuffUtil {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private ProtostuffUtil() {}

    /**
     * 将对象编码为 Base64。
     *
     * @param <T> 数据类型
     * @param value 待处理的值
     * @return 按兼容格式编码后的 Base64 文本
     */
    public static <T> String serializeToBase64(T value) {
        return Base64.getEncoder().encodeToString(serialize(value));
    }

    /**
     * 根据显式目标类型读取 Base64 内容。
     *
     * @param <T> 数据类型
     * @param value 待处理的值
     * @param type 目标类型
     * @return 按显式目标类型读取的单个对象
     */
    public static <T> T deserializeFromBase64(String value, Class<T> type) {
        return deserialize(Base64.getDecoder().decode(value), type);
    }

    /**
     * 按单元素列表格式编码对象。
     *
     * @param <T> 数据类型
     * @param value 待处理的值
     * @return 按单元素列表格式编码的二进制内容
     */
    public static <T> byte[] serialize(T value) {
        return serializeList(Collections.singletonList(Objects.requireNonNull(value, "value")));
    }

    /**
     * 读取单元素列表格式，元素数量必须为一。
     *
     * @param <T> 数据类型
     * @param data 待处理数据
     * @param type 目标类型
     * @return 按显式目标类型读取的单个对象
     */
    public static <T> T deserialize(byte[] data, Class<T> type) {
        // 先按兼容的列表格式读取，再检查单对象元素数量。
        List<T> values = deserializeList(data, type);

        if (values.size() != 1) {
            throw new IllegalArgumentException("单对象数据必须包含一个元素");
        }

        return values.get(0);
    }

    /**
     * 编码非空且类型一致的对象列表。
     *
     * @param <T> 数据类型
     * @param values 待处理的数据集合
     * @return 按同一 schema 编码的列表二进制内容
     */
    @SuppressWarnings("unchecked")
    public static <T> byte[] serializeList(List<T> values) {
        // 拒绝空集合及异构元素，避免同一 schema 误读数据。
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("序列化列表不能为空");
        }

        Class<?> type = Objects.requireNonNull(values.get(0), "element").getClass();

        for (T value : values) {
            if (value == null || value.getClass() != type) {
                throw new IllegalArgumentException("序列化元素必须具有相同类型且非空");
            }
        }

        // 使用首项类型创建 schema，并为本次写入分配缓冲区。
        Schema<T> schema = (Schema<T>) RuntimeSchema.getSchema(type);
        LinkedBuffer buffer = LinkedBuffer.allocate();

        // 写入结束后释放缓冲区，失败消息不携带对象内容。
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ProtostuffIOUtil.writeListTo(output, values, schema, buffer);
            return output.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("序列化对象列表失败");
        } finally {
            buffer.clear();
        }
    }

    /**
     * 使用调用方指定的目标类型读取对象列表。
     *
     * @param <T> 数据类型
     * @param data 待处理数据
     * @param type 目标类型
     * @return 按显式目标类型读取的对象列表
     */
    public static <T> List<T> deserializeList(byte[] data, Class<T> type) {
        // 目标类型由调用方明确提供，读取前检查必要输入。
        Objects.requireNonNull(data, "data");
        Objects.requireNonNull(type, "type");

        try {
            return ProtostuffIOUtil.parseListFrom(
                    new ByteArrayInputStream(data), RuntimeSchema.getSchema(type));
        } catch (Exception e) {
            throw new IllegalStateException("反序列化对象列表失败");
        }
    }

}
