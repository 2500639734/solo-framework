package com.solo.framework.web.util;

import static org.junit.Assert.*;

import com.alibaba.excel.annotation.ExcelProperty;
import java.io.*;
import java.util.*;
import org.junit.Test;

/**
 * 验证实际 Excel 文件读写、分页及调用方流生命周期。
 */
public class ExcelUtilsTest {

    /**
     * 分页写入后正常读取，工具保留调用方对流的关闭责任。
     */
    @Test
    public void roundTripsExcelWithoutClosingCallerStreams() {
        // 准备测试数据和依赖。
        TrackingOutput output = new TrackingOutput();
        Row first = new Row();

        // 执行当前场景。
        first.setName("first");

        // 准备测试数据和依赖。
        Row second = new Row();

        // 执行当前场景。
        second.setName("second");

        // 准备测试数据和依赖。
        List<Integer> pages = new ArrayList<>();

        // 执行当前场景。
        ExcelUtils.exportBatch(
                output,
                Row.class,
                2,
                (page, size) -> {
                    pages.add(page);
                    assertEquals(Integer.valueOf(2), size);
                    return page == 1 ? Arrays.asList(first, second) : Collections.emptyList();
                });

        // 验证返回值、状态及依赖调用。
        assertFalse(output.closed);
        assertEquals(Arrays.asList(1, 2), pages);

        // 准备测试数据和依赖。
        TrackingInput input = new TrackingInput(output.toByteArray());
        List<Row> rows = ExcelUtils.importExcel(input, Row.class);

        // 验证返回值、状态及依赖调用。
        assertEquals(2, rows.size());
        assertEquals("first", rows.get(0).getName());
        assertFalse(input.closed);
    }

    /**
     * 动态表头与模板复制使用实际 Excel 字节和调用方流。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void writesDynamicHeadAndCopiesTemplate() throws Exception {
        // 准备测试数据和依赖。
        TrackingOutput output = new TrackingOutput();

        // 执行当前场景。
        ExcelUtils.exportDynamicHead(
                output,
                Collections.singletonList(Collections.singletonList("name")),
                Collections.singletonList(Collections.singletonList("value")));

        // 验证返回值、状态及依赖调用。
        assertTrue(output.size() > 0);
        assertFalse(output.closed);

        // 准备测试数据和依赖。
        TrackingOutput copy = new TrackingOutput();

        // 执行当前场景。
        ExcelUtils.copyTemplate(new ByteArrayInputStream(output.toByteArray()), copy);

        // 验证返回值、状态及依赖调用。
        assertArrayEquals(output.toByteArray(), copy.toByteArray());
        assertFalse(copy.closed);
    }

    /**
     * 超出页大小的批次仍继续读取，回调失败时流继续由调用方管理。
     */
    @Test
    public void continuesOversizedPagesAndKeepsFailedStreamOpen() {
        // 准备测试数据和依赖。
        Row row = new Row();

        // 执行当前场景。
        row.setName("row");

        // 准备测试数据和依赖。
        TrackingOutput output = new TrackingOutput();
        List<Integer> pages = new ArrayList<>();

        // 执行当前场景。
        ExcelUtils.exportBatch(
                output,
                Row.class,
                1,
                (page, size) -> {
                    pages.add(page);
                    return page == 1 ? Arrays.asList(row, row) : Collections.emptyList();
                });

        // 验证返回值、状态及依赖调用。
        assertEquals(Arrays.asList(1, 2), pages);

        // 准备测试数据和依赖。
        TrackingOutput failed = new TrackingOutput();

        // 执行当前场景，并在结束后清理测试资源。
        try {
            ExcelUtils.exportBatch(
                    failed,
                    Row.class,
                    1,
                    (page, size) -> {
                        throw new IllegalStateException("query");
                    });
            fail("应保留查询异常");
        } catch (IllegalStateException expected) {
            assertFalse(failed.closed);
        }
    }

    /**
     * 用于文件及二进制往返的行模型。
     */
    public static class Row {

        @ExcelProperty("name")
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

    /**
     * 记录关闭状态的测试输出流。
     */
    private static class TrackingOutput extends ByteArrayOutputStream {

        boolean closed;

        /**
         * 关闭当前适配器管理的底层资源。
         */
        @Override
        public void close() {
            // 执行当前场景。
            closed = true;
        }

    }

    /**
     * 记录关闭状态的测试输入流。
     */
    private static class TrackingInput extends ByteArrayInputStream {

        boolean closed;

        /**
         * 使用调用方提供的参数创建当前适配器或数据对象。
         *
         * @param data 待处理数据
         */
        TrackingInput(byte[] data) {
            // 执行当前场景。
            super(data);
        }

        /**
         * 关闭当前适配器管理的底层资源。
         */
        @Override
        public void close() {
            // 执行当前场景。
            closed = true;
        }

    }

}
