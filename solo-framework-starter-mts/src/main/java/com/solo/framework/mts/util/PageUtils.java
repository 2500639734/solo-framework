package com.solo.framework.mts.util;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 分页遍历工具。
 */
public final class PageUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private PageUtils() {}

    /**
     * 逐页读取全部数据，直到结果为空或不足一页。
     *
     * @param <T> 数据类型
     * @param pageQueryFunction 根据页码与页大小查询数据的函数
     * @param pageSize 每页数量，必须大于零
     * @return 按查询顺序排列的数据
     */
    public static <T> List<T> abstractQueryPage(
            Function<Page<T>, Page<T>> pageQueryFunction, int pageSize) {
        // 分页大小必须为正，保证遍历可以向后推进。
        return abstractQueryPage(pageQueryFunction, Integer.MAX_VALUE, pageSize);
    }

    /**
     * 逐页读取数据，最多返回指定条数，始终使用固定页大小计算偏移。
     *
     * @param <T> 数据类型
     * @param pageQueryFunction 根据页码与页大小查询数据的函数
     * @param maxSize 返回条数上限，不大于零时返回空列表
     * @param pageSize 每页数量，必须大于零
     * @return 按查询顺序排列的数据
     */
    public static <T> List<T> abstractQueryPage(
            Function<Page<T>, Page<T>> pageQueryFunction, int maxSize, int pageSize) {
        // 分页大小必须为正，保证遍历可以向后推进。
        if (pageSize <= 0) {
            throw new IllegalArgumentException("每页数量必须大于零");
        }

        // 每次使用固定页大小，最后一批按总条数上限截断。
        List<T> result = new ArrayList<>();
        int pageNum = 1;

        while (result.size() < maxSize) {
            Page<T> page = pageQueryFunction.apply(new Page<>(pageNum, pageSize));
            List<T> records = page.getRecords();
            if (records == null || records.isEmpty()) {
                break;
            }
            result.addAll(records.subList(0, Math.min(records.size(), maxSize - result.size())));
            if (records.size() < pageSize) {
                break;
            }
            pageNum++;
        }

        return result;
    }

}
