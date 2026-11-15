package com.solo.framework.core.context;

import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;

/**
 * 框架统一的 Spring 应用上下文访问入口。
 */
public class SoloFrameworkContextHolder {

    private static ApplicationContext applicationContext;

    /**
     * 保存应用上下文，并按现有父子容器规则选择可见上下文。
     *
     * @param applicationContext 当前 Spring 应用上下文
     * @throws BeansException 处理失败时继续向调用方传递
     */
    public static void setApplicationContext(ApplicationContext applicationContext)
            throws BeansException {
        // 首次初始化保存上下文，后续仅允许直接子容器接管。
        if (getApplicationContext() == null) {
            SoloFrameworkContextHolder.applicationContext = applicationContext;
            return;
        }

        if (getApplicationContext().equals(applicationContext.getParent())) {
            SoloFrameworkContextHolder.applicationContext = applicationContext;
        }
    }

    /**
     * 获取框架当前保存的 Spring 应用上下文。
     *
     * @return 当前保存的上下文，尚未初始化时为空
     */
    public static ApplicationContext getApplicationContext() {
        return applicationContext;
    }

    /**
     * 按名称或类型从已初始化的框架上下文获取 Spring Bean。
     *
     * @param beanName Bean 名称
     * @return 匹配名称及类型的 Bean 实例
     */
    public static Object getBean(String beanName) {
        return applicationContext.getBean(beanName);
    }

    /**
     * 按名称或类型从已初始化的框架上下文获取 Spring Bean。
     *
     * @param <T> 参与当前转换的数据类型
     * @param beanName Bean 名称
     * @param clazz 目标 Bean 类型
     * @return 匹配名称及类型的 Bean 实例
     */
    public static <T> T getBean(String beanName, Class<T> clazz) {
        return applicationContext.getBean(beanName, clazz);
    }

    /**
     * 按名称或类型从已初始化的框架上下文获取 Spring Bean。
     *
     * @param <T> 参与当前转换的数据类型
     * @param beanType 目标 Bean 类型
     * @return 匹配名称及类型的 Bean 实例
     */
    public static <T> T getBean(Class<T> beanType) {
        return applicationContext.getBean(beanType);
    }

}
