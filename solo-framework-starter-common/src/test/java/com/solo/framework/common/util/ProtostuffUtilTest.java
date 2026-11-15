package com.solo.framework.common.util;

import static org.junit.Assert.*;

import io.protostuff.*;
import io.protostuff.runtime.RuntimeSchema;
import java.io.*;
import java.util.*;
import org.junit.Test;

/**
 * 验证来源二进制格式兼容和非法输入边界。
 */
public class ProtostuffUtilTest {

    /**
     * 空输入、空首项及遍历期间失效的列表均有明确失败，异常不包含对象内容。
     */
    @Test
    public void rejectsNullsAndSerializationFailures() {
        assertThrows(IllegalArgumentException.class, () -> ProtostuffUtil.serializeList(null));
        assertThrows(NullPointerException.class, () -> ProtostuffUtil.serialize(null));
        assertThrows(
                NullPointerException.class,
                () -> ProtostuffUtil.serializeList(Collections.singletonList(null)));
        assertThrows(
                NullPointerException.class, () -> ProtostuffUtil.deserializeList(null, Row.class));
        assertThrows(
                NullPointerException.class,
                () -> ProtostuffUtil.deserializeList(new byte[0], null));
        List<Row> failing =
                new ArrayList<Row>() {

                    private int reads;

                    /**
                     * 输入校验完成后模拟集合被并发修改。
                     *
                     * @return 首次校验迭代器
                     */
                    @Override
                    public Iterator<Row> iterator() {
                        if (reads++ > 0) {
                            throw new ConcurrentModificationException("仅供测试");
                        }
                        return super.iterator();
                    }

                };
        failing.add(new Row());
        assertEquals(
                "序列化对象列表失败",
                assertThrows(
                                IllegalStateException.class,
                                () -> ProtostuffUtil.serializeList(failing))
                        .getMessage());
    }

    /**
     * 读取既有单元素列表编码并验证列表往返。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void readsLegacyListEncoding() throws Exception {
        // 准备测试数据和依赖。
        Row row = new Row();

        // 执行当前场景。
        row.setName("example");

        // 准备测试数据和依赖。
        Schema<Row> schema = RuntimeSchema.getSchema(Row.class);
        LinkedBuffer buffer = LinkedBuffer.allocate();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        // 执行当前场景，并在结束后清理测试资源。
        try {
            ProtostuffIOUtil.writeListTo(bytes, Collections.singletonList(row), schema, buffer);
        } finally {
            buffer.clear();
        }

        // 验证返回值、状态及依赖调用。
        assertEquals(
                "example", ProtostuffUtil.deserialize(bytes.toByteArray(), Row.class).getName());
        assertEquals(
                2,
                ProtostuffUtil.deserializeList(
                                ProtostuffUtil.serializeList(Arrays.asList(row, row)), Row.class)
                        .size());
        assertEquals(
                "example",
                ProtostuffUtil.deserializeFromBase64(
                                ProtostuffUtil.serializeToBase64(row), Row.class)
                        .getName());

        // 执行当前场景，并在结束后清理测试资源。
        try {
            ProtostuffUtil.serializeList(Collections.emptyList());
            fail("应拒绝空编码列表");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    /**
     * 对象列表类型和单对象数量错误在读取或写入时明确报告。
     */
    @Test
    public void rejectsInvalidCodecShapes() {
        // 准备测试数据和依赖。
        Row row = new Row();

        // 执行当前场景。
        row.setName("row");

        // 执行当前场景，并在结束后清理测试资源。
        try {
            ProtostuffUtil.serializeList(Arrays.asList(row, "other"));
            fail("应拒绝异构元素");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }

        try {
            ProtostuffUtil.serializeList(Arrays.asList(row, null));
            fail("应拒绝空元素");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }

        try {
            ProtostuffUtil.deserialize(
                    ProtostuffUtil.serializeList(Arrays.asList(row, row)), Row.class);
            fail("单对象接口应拒绝多个元素");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }

        try {
            ProtostuffUtil.deserializeList(new byte[] {(byte) 0xff}, Row.class);
            fail("应拒绝损坏编码");
        } catch (IllegalStateException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    /**
     * 用于文件及二进制往返的行模型。
     */
    public static class Row {

        private String name;

        /**
         * 创建当前数据模型的无参实例。
         */
        public Row() {}

        /**
         * 获取名称。
         *
         * @return 当前模型的名称
         */
        public String getName() {
            // 执行当前场景。
            return name;
        }

        /**
         * 设置名称。
         *
         * @param name 目标名称
         */
        public void setName(String name) {
            // 执行当前场景。
            this.name = name;
        }

    }

}
