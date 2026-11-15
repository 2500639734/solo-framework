package com.solo.framework.web.util;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.List;
import java.util.function.BiFunction;

/**
 * 基于调用方流的可选 Excel 基础读写。
 */
public final class ExcelUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private ExcelUtils() {}

    /**
     * 读取第一个工作表，输入流由调用方关闭。
     *
     * @param <T> 数据类型
     * @param input 输入流
     * @param type 目标类型
     * @return 第一个工作表解析得到的模型列表
     */
    public static <T> List<T> importExcel(InputStream input, Class<T> type) {
        return EasyExcel.read(input).head(type).autoCloseStream(false).sheet().doReadSync();
    }

    /**
     * 写入模型表头及数据，输出流由调用方关闭。
     *
     * @param <T> 数据类型
     * @param output 输出流
     * @param type 目标类型
     * @param values 待处理的数据集合
     */
    public static <T> void export(OutputStream output, Class<T> type, List<T> values) {
        EasyExcel.write(output, type).autoCloseStream(false).sheet().doWrite(values);
    }

    /**
     * 逐页写入模型数据，页码从一开始，空页或不足一页结束。
     *
     * @param <T> 行类型
     * @param output 输出流，由调用方关闭
     * @param type 行模型
     * @param pageSize 固定页大小
     * @param query 页码及页大小回调
     */
    public static <T> void exportBatch(
            OutputStream output,
            Class<T> type,
            int pageSize,
            BiFunction<Integer, Integer, List<T>> query) {
        // 分页大小必须为正，查询按固定页大小推进。
        if (pageSize <= 0) {
            throw new IllegalArgumentException("每页数量必须大于零");
        }

        // 在写入作用域内完成各批次，调用方继续管理输出流。
        try (ExcelWriter writer = EasyExcel.write(output, type).autoCloseStream(false).build()) {
            WriteSheet sheet = EasyExcel.writerSheet().build();
            int page = 1;
            List<T> values;
            do {
                values = query.apply(page++, pageSize);
                writer.write(values == null ? Collections.emptyList() : values, sheet);
            } while (values != null && values.size() >= pageSize);
        }
    }

    /**
     * 写入动态多级表头和行数据。
     *
     * @param output 输出流
     * @param head 动态表头
     * @param values 待处理的数据集合
     */
    public static void exportDynamicHead(
            OutputStream output, List<List<String>> head, List<List<Object>> values) {
        EasyExcel.write(output).head(head).autoCloseStream(false).sheet().doWrite(values);
    }

    /**
     * 从调用方提供的模板流复制内容，两个流均由调用方关闭。
     *
     * @param input 输入流
     * @param output 输出流
     * @throws IOException 当前操作无法完成时抛出
     */
    public static void copyTemplate(InputStream input, OutputStream output) throws IOException {
        // 按固定缓冲区复制模板内容，保留调用方对流的关闭责任。
        byte[] buffer = new byte[8192];
        int size;

        while ((size = input.read(buffer)) != -1) {
            output.write(buffer, 0, size);
        }
    }

}
