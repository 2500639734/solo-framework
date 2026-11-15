package com.solo.framework.common.util;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.BeanUtils;

/**
 * 对象属性的浅复制工具。
 */
public final class BeanCopyUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private BeanCopyUtils() {}

    /**
     * 创建目标对象并复制同名属性；源对象为空时仍创建目标对象。
     *
     * @param <S> 源类型
     * @param <T> 目标类型
     * @param source 源对象
     * @param targetClazz 目标类型，须有可访问的无参构造器
     * @param ignoreProperties 不复制的属性名
     * @return 新目标对象
     */
    public static <S, T> T copyObject(S source, Class<T> targetClazz, String... ignoreProperties) {
        // 先创建独立目标对象，实例化失败按工具契约报告。
        T target;

        try {
            target = targetClazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new RuntimeException("创建目标对象实例失败", e);
        }

        // 源对象存在时复制属性，空源保留新对象默认值。
        if (source != null) {
            BeanUtils.copyProperties(source, target, ignoreProperties);
        }

        return target;
    }

    /**
     * 按原顺序创建并复制列表元素；空列表返回新的可变列表。
     *
     * @param <S> 源类型
     * @param <T> 目标类型
     * @param sourceList 源列表
     * @param targetClazz 目标类型
     * @param ignoreProperties 不复制的属性名
     * @return 新的目标列表
     */
    public static <S, T> List<T> copyList(
            List<S> sourceList, Class<T> targetClazz, String... ignoreProperties) {
        // 空输入返回新的可变列表，调用方可以继续追加数据。
        if (sourceList == null || sourceList.isEmpty()) {
            return new ArrayList<>();
        }

        // 按原有顺序为每个元素创建独立目标对象。
        List<T> result = new ArrayList<>(sourceList.size());

        for (S source : sourceList) {
            result.add(copyObject(source, targetClazz, ignoreProperties));
        }

        return result;
    }

}
