package com.solo.framework.web.serializer;

import com.alibaba.fastjson2.filter.BeanContext;
import com.alibaba.fastjson2.filter.ContextValueFilter;
import com.solo.framework.web.annotation.SensitiveFormat;

/**
 * FastJSON 消息转换器的字段脱敏过滤器。
 */
public class SensitiveFormatFilter implements ContextValueFilter {

    private final ContextValueFilter delegate;

    /**
     * 创建当前数据模型的无参实例。
     */
    public SensitiveFormatFilter() {
        this(null);
    }

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param delegate 原有生效的上下文过滤器
     */
    public SensitiveFormatFilter(ContextValueFilter delegate) {
        this.delegate = delegate;
    }

    /**
     * 先委托已有上下文过滤器，再按字段注解应用脱敏规则。
     *
     * @param context 当前执行上下文
     * @param object 当前待序列化对象
     * @param name 目标名称
     * @param value 待处理的值
     * @return 应用原过滤器及脱敏规则后的字段值
     */
    @Override
    public Object process(BeanContext context, Object object, String name, Object value) {
        // 先应用已有上下文过滤器，保持应用配置的字段转换行为。
        if (delegate != null) {
            value = delegate.process(context, object, name, value);
        }

        SensitiveFormat annotation =
                context == null ? null : context.getAnnotation(SensitiveFormat.class);

        // 有字段脱敏规则时再处理最终值。
        if (annotation == null || value == null) {
            return value;
        }

        return new SensitiveFormatSerializer(
                        annotation.prefixKeep(), annotation.suffixKeep(), annotation.maskChar())
                .format(String.valueOf(value));
    }

}
