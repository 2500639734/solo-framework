package com.solo.framework.common.util;

import cn.hutool.core.date.LocalDateTimeUtil;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 日期时间格式与秒级时间差工具。
 */
public class TimeUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private TimeUtils() {}

    /**
     * 将本地日期时间格式化为标准日期时间字符串。
     *
     * @param dateTime 本地日期时间
     * @return 格式化后的日期时间，空值返回空字符串
     */
    public static String formatDateTime(LocalDateTime dateTime) {
        return Objects.nonNull(dateTime) ? LocalDateTimeUtil.formatNormal(dateTime) : "";
    }

    /**
     * 计算给定时间戳（秒）与当前时间之间的间隔秒数
     *
     * @param timestampSeconds 给定的时间戳（单位：秒，Unix 时间戳）
     * @return 与当前时间相差的秒数（绝对值）
     */
    public static long diffCurrentTimeSeconds(long timestampSeconds) {
        long currentTsSec = System.currentTimeMillis() / 1000;
        return Math.abs(currentTsSec - timestampSeconds);
    }

    // 可选：返回带符号的差值（正数表示过去，负数表示未来）
    /**
     * 计算当前时间与给定秒级时间戳之差，过去为正、未来为负。
     *
     * @param timestampSeconds Unix 秒级时间戳
     * @return 当前操作返回的数值结果
     */
    public static long diffCurrentTimeSecondsSigned(long timestampSeconds) {
        long currentTsSec = System.currentTimeMillis() / 1000;
        return currentTsSec - timestampSeconds; // 正：已过期；负：还未到
    }

}
