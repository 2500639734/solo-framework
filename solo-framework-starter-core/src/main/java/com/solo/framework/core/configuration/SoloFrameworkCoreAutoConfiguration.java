package com.solo.framework.core.configuration;

import cn.hutool.core.collection.CollUtil;
import com.solo.framework.core.context.SoloFrameworkContextHolder;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 框架运行信息与应用扫描范围自动配置。
 */
@Configuration
public class SoloFrameworkCoreAutoConfiguration implements Ordered {

    /**
     * 创建包含应用扫描范围的框架运行信息。
     *
     * @return 包含应用扫描范围的运行信息
     */
    @Bean
    public SoloFrameworkRuntimeInfo soloFrameworkRuntimeInfo() {
        return new SoloFrameworkRuntimeInfo()
                .setBasePackages(
                        getApplicationScanBasePackages(
                                SoloFrameworkContextHolder.getApplicationContext()));
    }

    /**
     * 获取当前应用的扫描包路径
     *
     * @param applicationContext 容器上下文
     * @return 当前应用的扫描包路径
     */
    private Set<String> getApplicationScanBasePackages(ApplicationContext applicationContext) {
        // 上下文尚未登记时返回默认扫描标记。
        if (Objects.isNull(applicationContext)) {
            return CollUtil.newHashSet("/");
        }

        // 优先取@ComponentScan
        Set<String> scanBasePackages = getComponentScanBasePackages(applicationContext);

        if (CollUtil.isNotEmpty(scanBasePackages)) {
            return scanBasePackages;
        }

        // 显式扫描包为空时，根据启动类推导默认包。
        scanBasePackages = getApplicationDefaultScanBasePackages(applicationContext);
        return scanBasePackages;
    }

    /**
     * 获取当前应用的扫描包路径(基于@ComponentScan)
     *
     * @param applicationContext 容器上下文
     * @return 当前应用的扫描包路径
     */
    private Set<String> getComponentScanBasePackages(ApplicationContext applicationContext) {
        return applicationContext
                .getBeansWithAnnotation(ComponentScan.class)
                .values()
                .stream()
                .map(
                        bean ->
                                AnnotatedElementUtils.findMergedAnnotationAttributes(
                                        bean.getClass(), ComponentScan.class, false, true))
                .filter(Objects::nonNull)
                .flatMap(attributes -> Stream.of(attributes.getStringArray("basePackages")))
                .filter(
                        basePackage ->
                                ! basePackage.contains("springfox")
                                        && ! basePackage.contains("com.github"))
                .collect(Collectors.toSet());
    }

    /**
     * 获取当前应用的扫描包路径(基于@SpringBootApplication(未指定scanBasePackages时))
     *
     * @param applicationContext 容器上下文
     * @return 当前应用的扫描包路径
     */
    private Set<String> getApplicationDefaultScanBasePackages(
            ApplicationContext applicationContext) {
        return Arrays.stream(applicationContext.getBeanDefinitionNames())
                .map(
                        beanDefinitionName -> {
                            try {
                                Object bean = applicationContext.getBean(beanDefinitionName);
                                Class<?> clazz = bean.getClass();
                                if (clazz.getAnnotation(SpringBootApplication.class) != null) {
                                    return clazz.getPackage().getName();
                                }
                            } catch (Exception e) {
                                // 推导默认扫描包时跳过创建失败的 Bean，继续检查其他定义。
                            }
                            return null;
                        })
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    /**
     * 声明当前组件参与 Spring 排序时的执行优先级。
     *
     * @return Spring 排序使用的优先级数值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

}
