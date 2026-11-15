package com.solo.framework.core.util;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;

/**
 * 支持接口代理、实现方法及组合注解的基础解析。
 */
public final class MethodAnnotationUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private MethodAnnotationUtils() {}

    /**
     * 按实现方法、接口方法、目标类型的顺序查找合并注解。
     *
     * @param <T> 注解类型
     * @param method 调用方法
     * @param targetClass 目标实现类型
     * @param type 注解类型
     * @return 匹配的注解，未找到时为空
     */
    public static <T extends Annotation> T getAnnotation(
            Method method, Class<?> targetClass, Class<T> type) {
        // 优先解析实现方法，再依次回退到接口方法及类型声明。
        Method specific = AopUtils.getMostSpecificMethod(method, targetClass);
        T annotation = AnnotatedElementUtils.findMergedAnnotation(specific, type);

        if (annotation == null) {
            annotation = AnnotatedElementUtils.findMergedAnnotation(method, type);
        }

        return annotation != null
                ? annotation
                : AnnotatedElementUtils.findMergedAnnotation(targetClass, type);
    }

}
