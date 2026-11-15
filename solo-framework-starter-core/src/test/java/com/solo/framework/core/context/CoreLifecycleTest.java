package com.solo.framework.core.context;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.core.configuration.SoloFrameworkCoreAutoConfiguration;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.SoloFrameworkProperties;
import com.solo.framework.core.properties.web.fastjson.SoloFrameworkWebFastJsonProperties;
import com.solo.framework.core.thread.*;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.core.util.*;
import java.lang.annotation.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.*;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;

/**
 * 验证上下文初始化、运行配置、注解表达式和执行器生命周期边界。
 */
public class CoreLifecycleTest {

    private ApplicationContext previous;
    private Field holder;

    /**
     * 保存静态上下文，允许每个场景独立构造容器层级。
     *
     * @throws Exception 反射字段不可访问时抛出
     */
    @Before
    public void saveContext() throws Exception {
        previous = SoloFrameworkContextHolder.getApplicationContext();
        holder = SoloFrameworkContextHolder.class.getDeclaredField("applicationContext");
        holder.setAccessible(true);
        holder.set(null, null);
    }

    /**
     * 恢复其他测试使用的上下文。
     *
     * @throws Exception 静态字段恢复失败时抛出
     */
    @After
    public void restoreContext() throws Exception {
        holder.set(null, previous);
        SoloFrameworkUserContextHolder.clear();
        SoloFrameworkTraceIdContextHolder.removeTraceId();
    }

    /**
     * 首次容器及直接子容器可以接管上下文，平级容器不能覆盖。
     */
    @Test
    public void resolvesBeansAcrossParentAndChildContexts() {
        try (GenericApplicationContext parent = new GenericApplicationContext();
                GenericApplicationContext child = new GenericApplicationContext(parent);
                GenericApplicationContext unrelated = new GenericApplicationContext()) {
            parent.getBeanFactory().registerSingleton("text", "parent");
            parent.refresh();
            child.refresh();
            unrelated.refresh();
            new SoloFrameworkContextInitializer().initialize(parent);
            SoloFrameworkContextHolder.setApplicationContext(unrelated);
            assertSame(parent, SoloFrameworkContextHolder.getApplicationContext());
            SoloFrameworkContextHolder.setApplicationContext(child);
            assertSame(child, SoloFrameworkContextHolder.getApplicationContext());
            assertEquals("parent", SoloFrameworkContextHolder.getBean("text"));
            assertEquals("parent", SoloFrameworkContextHolder.getBean("text", String.class));
            assertEquals("parent", SoloFrameworkContextHolder.getBean(String.class));
        }
        assertNotNull(new SoloFrameworkContextHolder());
        assertNotNull(new SoloFrameworkUserContextHolder());
        assertNotNull(new SoloFrameworkTraceIdContextHolder());
        LoginUser<Object> user = new LoginUser<>();
        SoloFrameworkUserContextHolder.setUser(user);
        assertSame(user, SoloFrameworkUserContextHolder.getUser());
        SoloFrameworkUserContextHolder.clear();
        assertNull(SoloFrameworkUserContextHolder.getUser());
    }

    /**
     * 应用就绪后加载最终配置，其他事件保持原运行信息。
     */
    @Test
    public void initializesRuntimeOnlyWhenReady() {
        SoloFrameworkRuntimeInfo runtime = SoloFrameworkRuntimeInfo.INSTANCE;
        String name = runtime.getApplicationName();
        String version = runtime.getVersion();
        SoloFrameworkProperties properties = runtime.getSoloFrameworkProperties();
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            SoloFrameworkProperties expected = new SoloFrameworkProperties();
            context.getBeanFactory().registerSingleton("properties", expected);
            Map<String, Object> values = new HashMap<>();
            values.put("spring.application.name", "core-test");
            values.put("solo.framework.version", "test-version");
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(new MapPropertySource("test", values));
            context.refresh();
            SoloFrameworkContextHolder.setApplicationContext(context);
            SoloFrameworkCoreBootstrapListener listener = new SoloFrameworkCoreBootstrapListener();
            listener.onApplicationEvent(
                    new org.springframework.context.event.ContextRefreshedEvent(context));
            assertSame(properties, runtime.getSoloFrameworkProperties());
            listener.onApplicationEvent(
                    new ApplicationReadyEvent(new SpringApplication(), new String[0], context));
            assertSame(expected, runtime.getSoloFrameworkProperties());
            assertEquals("core-test", runtime.getApplicationName());
            assertEquals("test-version", runtime.getVersion());
            assertEquals(Ordered.HIGHEST_PRECEDENCE, listener.getOrder());
        } finally {
            runtime.setApplicationName(name)
                    .setVersion(version)
                    .setSoloFrameworkProperties(properties);
        }
    }

    /**
     * 显式扫描过滤框架文档包，缺省扫描定位启动类并跳过创建失败的 Bean。
     *
     * @throws Exception 上下文替换失败时抛出
     */
    @Test
    public void derivesScanPackagesAndHandlesBrokenBeans() throws Exception {
        SoloFrameworkCoreAutoConfiguration auto = new SoloFrameworkCoreAutoConfiguration();
        assertEquals(Collections.singleton("/"), auto.soloFrameworkRuntimeInfo().getBasePackages());
        ApplicationContext context = mock(ApplicationContext.class);
        holder.set(null, context);
        Map<String, Object> beans = new LinkedHashMap<>();
        beans.put("scanned", new Scanned());
        // 来自扩展容器的非注解对象应被忽略。
        beans.put("plain", new Object());
        when(context.getBeansWithAnnotation(ComponentScan.class)).thenReturn(beans);
        assertEquals(
                Collections.singleton("example.app"),
                auto.soloFrameworkRuntimeInfo().getBasePackages());
        when(context.getBeansWithAnnotation(ComponentScan.class))
                .thenReturn(Collections.emptyMap());
        when(context.getBeanDefinitionNames())
                .thenReturn(new String[] {"plain", "broken", "application"});
        when(context.getBean("plain")).thenReturn(new Object());
        when(context.getBean("broken")).thenThrow(new IllegalStateException("测试 Bean 创建失败"));
        when(context.getBean("application")).thenReturn(new Application());
        assertEquals(
                Collections.singleton(getClass().getPackage().getName()),
                auto.soloFrameworkRuntimeInfo().getBasePackages());
        assertEquals(Ordered.HIGHEST_PRECEDENCE, auto.getOrder());
    }

    /**
     * 表达式支持 Bean、静态类型和空值，环境查询覆盖无激活及无缺省情况。
     *
     * @throws Exception 目标方法解析失败时抛出
     */
    @Test
    public void resolvesExpressionsAndEmptyProfiles() throws Exception {
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            context.getBeanFactory().registerSingleton("label", "bean-value");
            context.refresh();
            holder.set(null, context);
            Method method = Runnable.class.getMethod("run");
            assertEquals(
                    "bean-value",
                    SpringExpressionUtils.parse(method, new Object[0], "@label", String.class));
            assertEquals(
                    "quoted",
                    SpringExpressionUtils.parse(method, new Object[0], "'quoted'", String.class));
            assertEquals(
                    Integer.valueOf(4),
                    SpringExpressionUtils.parse(
                            method, new Object[0], "T(java.lang.Math).abs(-4)", Integer.class));
            assertNull(SpringExpressionUtils.parse(method, new Object[0], null, String.class));
            assertNull(SpringExpressionUtils.parse(method, new Object[0], "  ", String.class));
            assertFalse(EnvironmentUtils.isProfile(null));
            assertFalse(EnvironmentUtils.isProfile("missing"));
        }
        ApplicationContext application = mock(ApplicationContext.class);
        Environment env = mock(Environment.class);
        when(application.getEnvironment()).thenReturn(env);
        when(env.getActiveProfiles()).thenReturn(new String[0]);
        when(env.getDefaultProfiles()).thenReturn(new String[0]);
        holder.set(null, application);
        assertEquals("unknown", EnvironmentUtils.getActiveProfile());
        assertTrue(EnvironmentUtils.getActiveProfilesSet().isEmpty());
    }

    /**
     * 类标记可回退解析，没有任何标记时返回空。
     *
     * @throws Exception 方法解析失败时抛出
     */
    @Test
    public void fallsBackToTypeAnnotations() throws Exception {
        assertNotNull(
                MethodAnnotationUtils.getAnnotation(
                        Runnable.class.getMethod("run"), Marked.class, Marker.class));
        assertNull(
                MethodAnnotationUtils.getAnnotation(
                        Runnable.class.getMethod("run"), Plain.class, Marker.class));
    }

    /**
     * 未关闭线程池执行被拒任务，关闭后丢弃任务，包装器正确暴露结束状态。
     *
     * @throws Exception 等待关闭失败时抛出
     */
    @Test
    public void appliesCallerRunsAndTerminationSemantics() throws Exception {
        ThreadPoolExecutor raw =
                new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new SynchronousQueue<>());
        CustomCallerRunsPolicy policy = new CustomCallerRunsPolicy("test");
        AtomicBoolean executed = new AtomicBoolean();
        policy.rejectedExecution(() -> executed.set(true), raw);
        assertTrue(executed.get());
        raw.shutdown();
        executed.set(false);
        policy.rejectedExecution(() -> executed.set(true), raw);
        assertFalse(executed.get());
        ContextExecutorService wrapper = new ContextExecutorService(raw);
        assertTrue(wrapper.isShutdown());
        assertTrue(wrapper.awaitTermination(2, TimeUnit.SECONDS));
        assertTrue(wrapper.isTerminated());
    }

    /**
     * JSON 缺省配置与自定义配置均通过正式读取方法返回。
     */
    @Test
    public void readsJsonDefaults() {
        SoloFrameworkWebFastJsonProperties properties = new SoloFrameworkWebFastJsonProperties();
        assertEquals("UTF-8", properties.httpChartSetIfNullDefault());
        assertEquals("UTF-8", properties.chartSetIfNullDefault());
        assertEquals("yyyy-MM-dd HH:mm:ss", properties.dateFormatIfNullDefault());
        assertEquals(
                Collections.singleton("application/json"),
                properties.supportedMediaTypesIfNullDefault());
        assertTrue(properties.readerFeaturesIfNullDefault().contains("fieldBased"));
        assertTrue(properties.writerFeaturesIfNullDefault().contains("prettyFormat"));
    }

    /**
     * 扫描排除规则测试配置。
     */
    @ComponentScan(basePackages = {"example.app", "springfox.test", "com.github.test"})
    public static class Scanned {

    }

    /**
     * 默认扫描范围的启动类。
     */
    @SpringBootApplication
    public static class Application {

    }

    /**
     * 类级注解。
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface Marker {

    }

    /**
     * 具有类标记的实现。
     */
    @Marker
    public static class Marked implements Runnable {

        /**
         * 提供注解解析入口。
         */
        public void run() {}

    }

    /**
     * 未声明类标记的实现。
     */
    public static class Plain implements Runnable {

        /**
         * 提供未命中注解的解析入口。
         */
        public void run() {}

    }

}
