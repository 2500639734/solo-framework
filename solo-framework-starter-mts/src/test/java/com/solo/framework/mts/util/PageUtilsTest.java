package com.solo.framework.mts.util;

import static org.junit.Assert.*;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/**
 * 验证分页遍历的停止条件、偏移和条数限制。
 */
public class PageUtilsTest {

    /**
     * 限制条数时保持每页大小不变，末页只保留所需记录。
     */
    @Test
    public void retainsPageSizeAndTruncates() {
        // 准备测试数据和依赖。
        List<Long> sizes = new ArrayList<>();
        List<Integer> values =
                PageUtils.abstractQueryPage(
                        page -> {
                            sizes.add(page.getSize());
                            page.setRecords(
                                    page.getCurrent() == 1
                                            ? Arrays.asList(1, 2)
                                            : Arrays.asList(3, 4));
                            return page;
                        },
                        3,
                        2);

        // 验证返回值、状态及依赖调用。
        assertEquals(Arrays.asList(1, 2, 3), values);
        assertEquals(Arrays.asList(2L, 2L), sizes);
    }

    /**
     * 不足一页停止，非正的上限不触发查询，非法页大小报错。
     */
    @Test
    public void stopsAndRejectsInvalidPageSize() {
        // 准备测试数据和依赖。
        List<Integer> result =
                PageUtils.abstractQueryPage(
                        page -> {
                            page.setRecords(Collections.singletonList(1));
                            return page;
                        },
                        2);

        // 验证返回值、状态及依赖调用。
        assertEquals(Collections.singletonList(1), result);
        assertTrue(
                PageUtils.<Integer>abstractQueryPage(
                                page -> {
                                    throw new AssertionError();
                                },
                                0,
                                2)
                        .isEmpty());

        // 执行当前场景，并在结束后清理测试资源。
        try {
            PageUtils.<Integer>abstractQueryPage(page -> new Page<>(), 0);
            fail("应拒绝非正页大小");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

}
