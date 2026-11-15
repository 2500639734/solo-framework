package com.solo.framework.common.util;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;

/**
 * 字段注解及多级属性访问工具。
 */
public class ReflectionUtils extends ReflectUtil {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private ReflectionUtils() {}

    private static final String SETTER_PREFIX = "set";

    private static final String GETTER_PREFIX = "get";

    /**
     * 获取字段注解属性
     *
     * @param targetClass 目标类
     * @param fieldName 字段名称
     * @return 字段注解属性信息Map(k-属性名称,v-属性值)
     */
    public static Map<String, Object> getFieldAnnotationsAttributes(
            Class<?> targetClass, String fieldName) {
        // 先定位目标字段，字段不存在时返回空的属性集合。
        Map<String, Object> attributes = MapUtil.newHashMap();
        Field field = ReflectUtil.getField(targetClass, fieldName);

        if (Objects.isNull(field)) {
            return attributes;
        }

        // 逐个读取字段注解的属性方法，保留既有异常日志策略。
        Annotation[] annotations = field.getAnnotations();

        try {
            for (Annotation annotation : annotations) {
                Method[] methods = annotation.annotationType().getDeclaredMethods();
                for (Method method : methods) {
                    Object value = method.invoke(annotation);
                    attributes.put(method.getName(), value);
                }
            }
        } catch (Exception e) {
            LogUtil.log("获取注解属性失败", SoloFrameworkLoggingEnum.WARN, e);
        }

        return attributes;
    }

    /**
     * 调用Getter方法. 支持多级，如：对象名.对象名.方法
     *
     * @param <E> 参与当前转换的数据类型
     * @param obj 当前方法使用的 obj
     * @param propertyName 文本参数
     * @return 指定属性路径的读取结果
     */
    @SuppressWarnings("unchecked")
    public static <E> E invokeGetter(Object obj, String propertyName) {
        // 按属性路径从外层对象逐级读取到目标值。
        Object object = obj;

        for (String name : StrUtil.split(propertyName, ".")) {
            String getterMethodName = GETTER_PREFIX + StringUtils.capitalize(name);
            object = invoke(object, getterMethodName);
        }

        return (E) object;
    }

    /**
     * 调用Setter方法, 仅匹配方法名。 支持多级，如：对象名.对象名.方法
     *
     * @param <E> 参与当前转换的数据类型
     * @param obj 当前方法使用的 obj
     * @param propertyName 文本参数
     * @param value 待处理值
     */
    public static <E> void invokeSetter(Object obj, String propertyName, E value) {
        // 先遍历到最后一层所属对象，再定位目标 setter。
        Object object = obj;
        List<String> names = StrUtil.split(propertyName, ".");

        for (int i = 0; i < names.size(); i++) {
            if (i < names.size() - 1) {
                String getterMethodName = GETTER_PREFIX + StringUtils.capitalize(names.get(i));
                object = invoke(object, getterMethodName);
            } else {
                String setterMethodName = SETTER_PREFIX + StringUtils.capitalize(names.get(i));
                Method method = getMethodByName(object.getClass(), setterMethodName);
                invoke(object, method, value);
            }
        }
    }

}
