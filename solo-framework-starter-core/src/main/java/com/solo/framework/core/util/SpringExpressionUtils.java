package com.solo.framework.core.util;

import com.solo.framework.core.context.SoloFrameworkContextHolder;
import java.lang.reflect.Method;
import org.springframework.context.ApplicationContext;
import org.springframework.context.expression.BeanFactoryResolver;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.expression.common.TemplateParserContext;
import org.springframework.expression.spel.standard.SpelExpressionParser;

/**
 * 解析代码注解或受信配置提供的表达式。
 */
public final class SpringExpressionUtils {

    private static final SpelExpressionParser PARSER = new SpelExpressionParser();
    private static final DefaultParameterNameDiscoverer NAMES =
            new DefaultParameterNameDiscoverer();
    private static final TemplateParserContext TEMPLATE = new TemplateParserContext();

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private SpringExpressionUtils() {}

    /**
     * 基于方法参数求值，普通字符串直接转换为目标类型。
     *
     * @param <T> 目标类型
     * @param method 目标方法
     * @param args 调用参数
     * @param expression 受信表达式，支持参数索引和模板
     * @param type 目标类型
     * @return 求值结果，空表达式返回空
     */
    public static <T> T parse(Method method, Object[] args, String expression, Class<T> type) {
        // 空表达式按工具契约返回空结果。
        if (expression == null || expression.trim().isEmpty()) {
            return null;
        }

        // 区分受信表达式、混合模板和普通文本的解析入口。
        boolean template = expression.contains("#{");
        String trimmed = expression.trim();
        boolean direct =
                trimmed.startsWith("#")
                        || trimmed.startsWith("@")
                        || trimmed.startsWith("'")
                        || trimmed.startsWith("T(");

        if (! template && ! direct) {
            return DefaultConversionService.getSharedInstance().convert(expression, type);
        }

        // 为方法参数创建求值上下文，并在可用时接入容器 Bean 解析。
        MethodBasedEvaluationContext context =
                new MethodBasedEvaluationContext(null, method, args, NAMES);
        ApplicationContext application = SoloFrameworkContextHolder.getApplicationContext();

        if (application != null) {
            context.setBeanResolver(new BeanFactoryResolver(application));
        }

        return template
                ? PARSER.parseExpression(expression, TEMPLATE).getValue(context, type)
                : PARSER.parseExpression(expression).getValue(context, type);
    }

}
