package com.solo.framework.common.util;

import static org.junit.Assert.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.Test;

/**
 * 验证通用比例和日期时间工具的边界语义。
 */
public class RateAndTimeUtilsTest {

    /**
     * 无效分母返回零，正常比例按指定精度舍入。
     */
    @Test
    public void calculatesPercent() {
        // 验证返回值、状态及依赖调用。
        assertEquals(BigDecimal.ZERO, RateUtils.calculatePercent(1, null, 2));
        assertEquals(BigDecimal.ZERO, RateUtils.calculatePercent(1, -1, 2));
        assertEquals(new BigDecimal("0.00"), RateUtils.calculatePercent(null, 2, 2));
        assertEquals(new BigDecimal("33.33"), RateUtils.calculatePercent(1, 3, 2));
    }

    /**
     * 空日期返回空串，秒级时间差的符号反映过去与未来。
     */
    @Test
    public void formatsTimeAndComputesDirection() {
        // 验证返回值、状态及依赖调用。
        assertEquals("", TimeUtils.formatDateTime(null));
        assertEquals(
                "2026-01-02 03:04:05",
                TimeUtils.formatDateTime(LocalDateTime.of(2026, 1, 2, 3, 4, 5)));

        // 准备测试数据和依赖。
        long now = System.currentTimeMillis() / 1000;

        // 验证返回值、状态及依赖调用。
        assertTrue(TimeUtils.diffCurrentTimeSecondsSigned(now - 60) > 0);
        assertTrue(TimeUtils.diffCurrentTimeSecondsSigned(now + 60) < 0);
        assertTrue(TimeUtils.diffCurrentTimeSeconds(now + 60) > 0);
    }

}
