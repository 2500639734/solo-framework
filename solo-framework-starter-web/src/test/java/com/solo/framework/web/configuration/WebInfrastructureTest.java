package com.solo.framework.web.configuration;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.alibaba.fastjson2.filter.*;
import com.alibaba.fastjson2.support.config.FastJsonConfig;
import com.alibaba.fastjson2.support.spring.http.converter.FastJsonHttpMessageConverter;
import com.solo.framework.core.constant.SoloFrameworkWebSwaggerPropertiesConstant;
import com.solo.framework.core.context.*;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.SoloFrameworkProperties;
import com.solo.framework.core.properties.web.fastjson.SoloFrameworkWebFastJsonProperties;
import com.solo.framework.core.properties.web.internation.SoloFrameworkWebInternationProperties;
import com.solo.framework.core.properties.web.swagger.SoloFrameworkWebSwaggerProperties;
import com.solo.framework.core.user.ISoloFrameworkUser;
import com.solo.framework.web.configuration.web.SoloFrameworkWebAutoConfiguration;
import com.solo.framework.web.configuration.web.internation.SoloFrameworkWebInternationAutoConfiguration;
import com.solo.framework.web.configuration.web.json.SoloFrameworkWebFastJsonAutoConfiguration;
import com.solo.framework.web.configuration.web.response.SoloFrameworkWebResponseAutoConfiguration;
import com.solo.framework.web.configuration.web.swagger.SoloFrameworkWebSwaggerAutoConfiguration;
import com.solo.framework.web.context.SoloFrameworkBootstrapListener;
import com.solo.framework.web.controller.SoloFrameworkDefaultController;
import com.solo.framework.web.processor.SoloFrameworkWebPropertyPostProcessor;
import com.solo.framework.web.serializer.SensitiveFormatFilter;
import com.solo.framework.web.trace.ISoloFrameworkTraceId;
import com.solo.framework.web.util.SoloFrameworkMessageUtil;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Predicate;
import org.junit.*;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.*;
import org.springframework.core.env.*;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.mock.web.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.i18n.*;
import springfox.documentation.RequestHandler;

/**
 * 验证 Web 基础装配、国际化、文档配置及启动事件。
 */
public class WebInfrastructureTest {

    private ApplicationContext previous;
    private SoloFrameworkProperties properties;
    private Field holder;

    /**
     * 隔离静态运行信息。
     *
     * @throws Exception 上下文访问失败时抛出
     */
    @Before
    public void saveRuntime() throws Exception {
        previous = SoloFrameworkContextHolder.getApplicationContext();
        properties = SoloFrameworkRuntimeInfo.INSTANCE.getSoloFrameworkProperties();
        holder = SoloFrameworkContextHolder.class.getDeclaredField("applicationContext");
        holder.setAccessible(true);
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(new SoloFrameworkProperties());
    }

    /**
     * 恢复上下文和区域，避免影响其他测试类。
     *
     * @throws Exception 恢复失败时抛出
     */
    @After
    public void restoreRuntime() throws Exception {
        holder.set(null, previous);
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(properties);
        LocaleContextHolder.resetLocaleContext();
    }

    /**
     * 默认转换器、用户、链路和编码过滤器均可创建，缺少解析器时跳过注册。
     */
    @Test
    public void createsWebAdaptersAndOptionalFilters() {
        assertNotNull(new SoloFrameworkAutoConfiguration());
        assertNotNull(new SoloFrameworkWebResponseAutoConfiguration().apiResponseAdvice());
        SoloFrameworkWebAutoConfiguration auto = new SoloFrameworkWebAutoConfiguration();
        assertEquals("UTF-8", auto.characterEncodingFilter().getEncoding());
        assertEquals("system", auto.defaultSoloFrameworkUser().getLoginUser().getUserCode());
        assertNotNull(auto.defaultSoloFrameworkTraceId());
        ObjectProvider<ISoloFrameworkUser> users = mock(ObjectProvider.class);
        ObjectProvider<ISoloFrameworkTraceId> traces = mock(ObjectProvider.class);
        assertNull(auto.userFilterRegistrationBean(users).getFilter());
        assertNull(auto.traceIdFilterRegistrationBean(traces).getFilter());
        when(users.getIfAvailable()).thenReturn(auto.defaultSoloFrameworkUser());
        when(traces.getIfAvailable()).thenReturn(auto.defaultSoloFrameworkTraceId());
        assertNotNull(auto.userFilterRegistrationBean(users).getFilter());
        assertNotNull(auto.traceIdFilterRegistrationBean(traces).getFilter());
        List<HttpMessageConverter<?>> converters = new ArrayList<>();
        FastJsonHttpMessageConverter converter = new FastJsonHttpMessageConverter();
        auto.setFastJsonHttpMessageConverter(converter);
        auto.configureMessageConverters(converters);
        assertSame(converter, converters.get(0));
    }

    /**
     * JSON 默认配置可读取全部特性，应用自定义过滤器按原顺序保留。
     */
    @Test
    public void createsJsonConfigAndCombinesFilters() {
        SoloFrameworkWebFastJsonAutoConfiguration auto =
                new SoloFrameworkWebFastJsonAutoConfiguration();
        auto.setSoloFrameworkWebFastJsonProperties(new SoloFrameworkWebFastJsonProperties());
        FastJsonConfig defaults = auto.fastJsonConfig();
        assertTrue(defaults.getReaderFeatures().length > 0);
        assertTrue(defaults.getWriterFeatures().length > 0);
        assertNotNull(auto.fastJsonHttpMessageConverter(defaults));
        FastJsonConfig empty = new FastJsonConfig();
        empty.setWriterFilters((Filter[]) null);
        assertEquals(
                1,
                auto.fastJsonHttpMessageConverter(empty)
                        .getFastJsonConfig()
                        .getWriterFilters()
                        .length);
        NameFilter name = (object, key, value) -> key;
        ContextValueFilter value = (context, object, key, input) -> input;
        FastJsonConfig custom = new FastJsonConfig();
        custom.setWriterFilters(name, value);
        Filter[] combined =
                auto.fastJsonHttpMessageConverter(custom).getFastJsonConfig().getWriterFilters();
        assertSame(name, combined[0]);
        assertTrue(combined[1] instanceof SensitiveFormatFilter);
    }

    /**
     * 国际化可切换 Cookie 与 Session 区域策略，消息支持缺省及占位符。
     *
     * @throws Exception 上下文替换失败时抛出
     */
    @Test
    public void resolvesLocalesAndMessages() throws Exception {
        SoloFrameworkWebInternationAutoConfiguration auto =
                new SoloFrameworkWebInternationAutoConfiguration();
        SoloFrameworkWebInternationProperties config = new SoloFrameworkWebInternationProperties();
        auto.setSoloFrameworkWebInternationProperties(config);
        assertNotNull(auto.messageSource());
        config.setLocaleResolver(SoloFrameworkWebInternationProperties.LocaleResolver.COOKIE);
        assertTrue(auto.localeResolver() instanceof CookieLocaleResolver);
        config.setLocaleResolver(SoloFrameworkWebInternationProperties.LocaleResolver.SESSION);
        SessionLocaleResolver resolver = (SessionLocaleResolver) auto.localeResolver();
        SoloFrameworkDefaultController controller = auto.soloFrameworkPathController();
        controller.setLocaleResolver(resolver);
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertEquals(
                200,
                controller
                        .setLocale("en-US", request, new MockHttpServletResponse())
                        .getStatusCodeValue());
        assertEquals(Locale.US, resolver.resolveLocale(request));

        try (GenericApplicationContext context = new GenericApplicationContext()) {
            StaticMessageSource messages = new StaticMessageSource();
            messages.addMessage("greeting", Locale.US, "Hello {name}");
            context.getBeanFactory().registerSingleton("messageSource", messages);
            context.refresh();
            holder.set(null, context);
            LocaleContextHolder.setLocale(Locale.US);
            SoloFrameworkProperties runtime =
                    SoloFrameworkRuntimeInfo.INSTANCE.getSoloFrameworkProperties();
            runtime.getWeb().getInternation().setEnabled(true);
            assertEquals(
                    "Hello {name}", SoloFrameworkMessageUtil.getInternationMessage("greeting"));
            assertEquals(
                    "Hello User",
                    SoloFrameworkMessageUtil.getInternationPlaceholdersMessage(
                            "greeting", Collections.singletonMap("name", "User")));
            assertEquals(
                    "fallback", SoloFrameworkMessageUtil.getInternationMessage(" ", "fallback"));
            assertEquals(
                    "fallback",
                    SoloFrameworkMessageUtil.getInternationMessage("unknown", "fallback"));
            runtime.getWeb().getInternation().setEnabled(false);
            assertEquals(
                    "fallback",
                    SoloFrameworkMessageUtil.getInternationMessage("greeting", "fallback"));
        }
    }

    /**
     * 文档环境处理器同步第三方开关，Docket 支持应用包、显式包和空扫描范围。
     */
    @Test
    public void configuresDocumentationAndDefaults() {
        StandardEnvironment environment = new StandardEnvironment();
        environment
                .getPropertySources()
                .addFirst(
                        new MapPropertySource(
                                "test",
                                Collections.singletonMap(
                                        SoloFrameworkWebSwaggerPropertiesConstant.ENABLED_KEY,
                                        false)));
        new SoloFrameworkWebPropertyPostProcessor()
                .postProcessEnvironment(environment, new SpringApplication());
        assertEquals(
                "false",
                environment.getProperty(
                        SoloFrameworkWebSwaggerPropertiesConstant.SPRINGFOX_DOCUMENTATION_ENABLED));
        assertEquals(
                "false",
                environment.getProperty(SoloFrameworkWebSwaggerPropertiesConstant.KEN4J_ENABLED));
        SoloFrameworkWebSwaggerAutoConfiguration auto =
                new SoloFrameworkWebSwaggerAutoConfiguration();
        SoloFrameworkWebSwaggerProperties config = new SoloFrameworkWebSwaggerProperties();
        auto.setSoloFrameworkWebSwaggerProperties(config);
        SoloFrameworkRuntimeInfo runtime =
                new SoloFrameworkRuntimeInfo()
                        .setBasePackages(new HashSet<>(Arrays.asList("example", "other")));
        assertNotNull(auto.soloFrameworkSwaggerDocket(runtime));
        config.setBasePackages(Collections.emptySet());
        runtime.setBasePackages(Collections.emptySet());
        Predicate<RequestHandler> predicate =
                ReflectionTestUtils.invokeMethod(auto, "requestHandlerPredicate", runtime);
        assertFalse(predicate.test(mock(RequestHandler.class)));
    }

    /**
     * 启动监听器仅处理 Web 就绪事件，各日志阈值与文档开关均可正常执行。
     *
     * @throws Exception 上下文替换失败时抛出
     */
    @Test
    public void handlesWebReadyEventsAtEveryLogThreshold() throws Exception {
        SoloFrameworkBootstrapListener listener = new SoloFrameworkBootstrapListener();
        Logger logger = (Logger) LoggerFactory.getLogger(SoloFrameworkBootstrapListener.class);
        Level previousLevel = logger.getLevel();
        try (GenericApplicationContext plain = new GenericApplicationContext();
                GenericWebApplicationContext web = new GenericWebApplicationContext()) {
            plain.refresh();
            SoloFrameworkProperties config =
                    SoloFrameworkRuntimeInfo.INSTANCE.getSoloFrameworkProperties();
            web.getBeanFactory().registerSingleton("frameworkProperties", config);
            web.refresh();
            holder.set(null, web);
            listener.onApplicationEvent(
                    new org.springframework.context.event.ContextRefreshedEvent(plain));
            listener.onApplicationEvent(
                    new ApplicationReadyEvent(new SpringApplication(), new String[0], plain));
            for (Level level : new Level[] {Level.DEBUG, Level.INFO, Level.OFF}) {
                logger.setLevel(level);
                for (boolean enabled : new boolean[] {true, false}) {
                    config.getWeb().getSwagger().setEnabled(enabled);
                    listener.onApplicationEvent(
                            new ApplicationReadyEvent(new SpringApplication(), new String[0], web));
                }
            }
        } finally {
            logger.setLevel(previousLevel);
        }
    }

}
