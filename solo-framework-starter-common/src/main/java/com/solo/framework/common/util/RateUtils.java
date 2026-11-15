package com.solo.framework.common.util;

import cn.hutool.core.util.NumberUtil;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * 比率计算工具类。
 */
public class RateUtils {

    /**
     * 计算百分数值。 <p>返回值口径为 numerator / denominator * 100，常用于后端直接返回百分数值的统计报表字段。
     *
     * @param numerator 分子
     * @param denominator 分母
     * @param scale 保留小数位数，使用四舍五入
     * @return 百分数值，分母为空或小于等于0时返回0
     */
    public static BigDecimal calculatePercent(Number numerator, Number denominator, int scale) {
        // 分母无效时直接返回0，避免报表比例计算出现除零异常。
        if (Objects.isNull(denominator)) {
            return BigDecimal.ZERO;
        }

        BigDecimal denominatorValue = NumberUtil.toBigDecimal(denominator);

        if (denominatorValue.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }

        // 分子为空时按0处理，统一输出保留指定小数位的百分数值。
        BigDecimal numeratorValue =
                Objects.isNull(numerator) ? BigDecimal.ZERO : NumberUtil.toBigDecimal(numerator);
        return NumberUtil.div(
                numeratorValue.multiply(BigDecimal.valueOf(100)), denominatorValue, scale);
    }

}
