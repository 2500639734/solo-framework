package com.solo.framework.mts.util;

import com.solo.framework.common.util.BeanCopyUtils;
import com.solo.framework.mts.entity.BaseEntity;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

/**
 * 按框架基础实体约定排除审计、删除、版本及备注字段的复制工具。
 */
public final class EntityCopyUtils {

    private static final String[] BASE_FIELDS =
            Arrays.stream(BaseEntity.class.getDeclaredFields())
                    .filter(field -> ! Modifier.isStatic(field.getModifiers()))
                    .map(Field::getName)
                    .toArray(String[]::new);

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private EntityCopyUtils() {}

    /**
     * 创建新对象并忽略框架 BaseEntity 声明的字段。
     *
     * @param <S> 数据类型
     * @param <T> 数据类型
     * @param source 源对象
     * @param targetType 目标对象类型
     * @return 忽略基础字段后创建的新对象
     */
    public static <S, T> T copyObjectIgnoreBase(S source, Class<T> targetType) {
        return BeanCopyUtils.copyObject(source, targetType, BASE_FIELDS);
    }

    /**
     * 按原顺序复制列表并忽略框架 BaseEntity 声明的字段。
     *
     * @param <S> 数据类型
     * @param <T> 数据类型
     * @param source 源对象
     * @param targetType 目标对象类型
     * @return 保持源顺序的新对象列表
     */
    public static <S, T> List<T> copyListIgnoreBase(List<S> source, Class<T> targetType) {
        return BeanCopyUtils.copyList(source, targetType, BASE_FIELDS);
    }

}
