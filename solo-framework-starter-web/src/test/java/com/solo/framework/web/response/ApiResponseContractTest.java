package com.solo.framework.web.response;

import static org.junit.Assert.*;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import com.solo.framework.core.context.*;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.SoloFrameworkProperties;
import com.solo.framework.core.properties.web.response.SoloFrameworkWebResponseProperties;
import com.solo.framework.mts.dto.response.PageResponse;
import com.solo.framework.web.annotation.NoApiResponse;
import com.solo.framework.web.enums.*;
import com.solo.framework.web.exception.*;
import com.solo.framework.web.handle.ApiResponseAdvice;
import com.solo.framework.web.util.SoloFrameworkWebRequestUtil;
import com.solo.framework.web.wrapper.PageResponseWrapper;
import java.lang.annotation.*;
import java.lang.reflect.*;
import java.util.*;
import javax.validation.*;
import javax.validation.constraints.NotBlank;
import org.junit.*;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.http.*;
import org.springframework.http.converter.*;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.*;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.validation.*;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.*;
import org.springframework.web.context.request.*;

/**
 * 验证统一响应、异常映射、分页包装、校验提示和序列化契约。
 */
public class ApiResponseContractTest {

    private SoloFrameworkProperties previous;
    private RequestAttributes attributes;
    private ApiResponseAdvice advice;
    private SoloFrameworkWebResponseProperties config;

    /**
     * 为每个响应场景创建独立配置。
     */
    @Before
    public void prepare() {
        previous = SoloFrameworkRuntimeInfo.INSTANCE.getSoloFrameworkProperties();
        SoloFrameworkProperties properties = new SoloFrameworkProperties();
        properties.getWeb().getInternation().setEnabled(false);
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(properties);
        attributes = RequestContextHolder.getRequestAttributes();
        RequestContextHolder.resetRequestAttributes();
        advice = new ApiResponseAdvice();
        config = new SoloFrameworkWebResponseProperties();
        advice.setSoloFrameworkWebResponseProperties(config);
    }

    /**
     * 还原运行配置和请求作用域。
     */
    @After
    public void cleanup() {
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(previous);
        SoloFrameworkTraceIdContextHolder.removeTraceId();
        RequestContextHolder.setRequestAttributes(attributes);
    }

    /**
     * 响应工厂保留业务状态、链路和时间，异常细节在两种 JSON 序列化器中隐藏。
     *
     * @throws Exception JSON 编码失败时抛出
     */
    @Test
    public void createsResponsesWithoutSerializingPrivateExceptionDetails() throws Exception {
        SoloFrameworkTraceIdContextHolder.setTraceId("response-trace");
        ApiResponse<String> success = ApiResponse.success("data");
        assertEquals(0, success.getCode());
        assertEquals("data", success.getData());
        assertEquals("response-trace", success.getTraceId());
        assertTrue(success.getTimestamp() > 0);
        Throwable cause = new IllegalArgumentException("private-detail");
        ApiResponse<String> error = ApiResponse.error(-9, "公开提示", "data", cause);
        assertEquals("private-detail", error.getExceptionMessage());
        assertSame(cause, error.getException());
        for (String text :
                new String[] {
                    JSON.toJSONString(error), new ObjectMapper().writeValueAsString(error)
                }) {
            assertFalse(text.contains("private-detail"));
            assertFalse(text.contains("stackTrace"));
        }
        IErrorException business = new IErrorException(42, "业务提示");
        assertEquals("业务提示", ApiResponse.error(42, "公开提示", business).getExceptionMessage());
        assertEquals(-1, ApiResponse.error(ErrorCodeEnums.ERROR, null).getCode());
        assertEquals(42, ApiResponse.success(42, "message", "data").getCode());
        for (ErrorCodeEnums code : ErrorCodeEnums.values()) {
            assertSame(code, ErrorCodeEnums.getByCode(code.getCode()));
        }
        assertNull(ErrorCodeEnums.getByCode(999));
        SoloFrameworkRuntimeInfo.INSTANCE
                .getSoloFrameworkProperties()
                .getWeb()
                .getInternation()
                .setEnabled(true);
        assertEquals("success.message", ErrorCodeEnums.SUCCESS.getMessage());
    }

    /**
     * 响应工厂及继承扩展入口保持同一契约，所有非空参数约束一致生效。
     *
     * @throws Exception 扩展方法调用失败时抛出
     */
    @Test
    public void preservesProtectedFactoryAndNullContracts() throws Exception {
        ApiResponse<String> response = new ApiResponse<>();
        for (Method method : ApiResponse.class.getDeclaredMethods()) {
            if (method.isBridge() || method.isSynthetic()) {
                continue;
            }
            method.setAccessible(true);
            Class<?>[] types = method.getParameterTypes();
            Object[] args = new Object[types.length];
            for (int i = 0; i < types.length; i++) {
                args[i] =
                        types[i] == int.class
                                ? 0
                                : types[i] == String.class
                                        ? "message"
                                        : types[i] == IErrorCode.class
                                                ? ErrorCodeEnums.SUCCESS
                                                : null;
            }
            assertTrue(
                    method.getName(), method.invoke(response, args) instanceof ApiResponseAbstract);
            for (int i = 0; i < types.length; i++) {
                if (types[i] == String.class || types[i] == IErrorCode.class) {
                    Object[] invalid = args.clone();
                    invalid[i] = null;
                    InvocationTargetException failure =
                            assertThrows(
                                    InvocationTargetException.class,
                                    () -> method.invoke(response, invalid));
                    assertTrue(
                            method.getName(), failure.getCause() instanceof NullPointerException);
                }
            }
        }
        assertThrows(
                NullPointerException.class, () -> ApiResponse.success((IErrorCode) null, "data"));
        assertThrows(NullPointerException.class, () -> ApiResponse.success(0, null, "data"));
        assertThrows(NullPointerException.class, () -> ApiResponse.error((IErrorCode) null, null));
        assertThrows(NullPointerException.class, () -> ApiResponse.error(0, null, null));
        assertThrows(NullPointerException.class, () -> ApiResponse.error(0, null, "data", null));
    }

    /**
     * 支持开关、组合排除注解和文档接口排除均通过 Advice 正式入口验证。
     *
     * @throws Exception 方法解析失败时抛出
     */
    @Test
    public void respectsResponseExclusions() throws Exception {
        MethodParameter plain = method("plain");
        assertTrue(advice.supports(plain, MappingJackson2HttpMessageConverter.class));
        config.setEnabled(false);
        assertFalse(advice.supports(plain, MappingJackson2HttpMessageConverter.class));
        config.setEnabled(true);
        assertFalse(advice.supports(method("excluded"), MappingJackson2HttpMessageConverter.class));
        assertFalse(
                advice.supports(
                        new MethodParameter(Excluded.class.getMethod("call"), -1),
                        MappingJackson2HttpMessageConverter.class));
        assertFalse(
                advice.supports(
                        plain.withContainingClass(
                                springfox.documentation.spring.web.plugins.Docket.class),
                        MappingJackson2HttpMessageConverter.class));
        assertFalse(
                advice.supports(
                        plain.withContainingClass(
                                Class.forName(
                                        "com.github.xiaoymin.knife4j.spring.configuration.Knife4jAutoConfiguration")),
                        MappingJackson2HttpMessageConverter.class));
        assertFalse(
                ReflectionTestUtils.invokeMethod(
                        advice,
                        "hasNoApiResponseAnnotation",
                        new MethodParameter(Endpoints.class.getConstructor(), -1)));
        assertEquals(Ordered.LOWEST_PRECEDENCE, advice.getOrder());
    }

    /**
     * 字符串、普通对象、已包装对象和分页结果保持公开返回契约。
     *
     * @throws Exception 方法解析失败时抛出
     */
    @Test
    public void wrapsBodyAndPageResults() throws Exception {
        assertEquals("value", JSON.parseObject((String) write("value")).getString("data"));
        ApiResponse<String> ready = ApiResponse.success("ready");
        assertSame(ready, write(ready));
        assertNull(((ApiResponse<?>) write(null)).getData());
        Page<String> page = new Page<>(1, 10, 12);
        page.setRecords(Collections.singletonList("row"));
        assertTrue(((ApiResponse<?>) write(page)).getData() instanceof PageResponse);
        config.setWrapperPage(false);
        assertSame(page, ((ApiResponse<?>) write(page)).getData());
        assertNull(PageResponseWrapper.wrapIfPage(null));
        Object ordinary = new Object();
        assertSame(ordinary, PageResponseWrapper.wrapIfPage(ordinary));
        assertNull(
                ReflectionTestUtils.invokeMethod(
                        PageResponseWrapper.class, "findPageClass", new Object[] {null}));
        Page<String> broken =
                new Page<String>() {

                    /**
                     * 模拟分页来源读取失败，包装器应保留原对象。
                     *
                     * @return 本场景不会返回
                     */
                    @Override
                    public List<String> getRecords() {
                        throw new IllegalStateException("测试读取失败");
                    }

                };
        assertSame(broken, PageResponseWrapper.wrapIfPage(broken));
    }

    /**
     * 不存在接口及静态资源的错误页 Map 按原有规则处理。
     *
     * @throws Exception 方法解析失败时抛出
     */
    @Test
    public void distinguishesMissingApiFromExcludedResources() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("status", 404);
        body.put("error", "Not Found");
        body.put("path", "/missing-api");
        assertThrows(IErrorHttpNoFoundException.class, () -> write(body));
        body.put("path", "/favicon.ico");
        assertTrue(write(body) instanceof ApiResponse);
        body.put("path", "/missing-api");
        body.put("status", 500);
        assertTrue(write(body) instanceof ApiResponse);
        body.put("status", 404);
        body.put("error", "Other");
        assertTrue(write(body) instanceof ApiResponse);
    }

    /**
     * 全部异常映射保持配置的 HTTP 状态和业务码，保护正文错误使用固定公开提示。
     */
    @Test
    public void mapsFailuresAndProtectsRequestBodies() {
        config.setApiNotFoundCode(404);
        config.setApiBadRequestCode(400);
        config.setApiErrorCode(500);
        assertEquals(
                404,
                advice.handleNoHandlerFoundException(new IErrorHttpNoFoundException(-3, "missing"))
                        .getStatusCodeValue());
        assertEquals(
                -4,
                advice.handleHttpRequestMethodNotSupportedException(
                                new HttpRequestMethodNotSupportedException("POST"))
                        .getBody()
                        .getCode());
        assertEquals(
                -6,
                advice.handleNoHandlerFoundException(
                                new MissingServletRequestParameterException("name", "String"))
                        .getBody()
                        .getCode());
        MockHttpInputMessage message = new MockHttpInputMessage(new byte[0]);
        HttpMessageNotReadableException malformed =
                new HttpMessageNotReadableException("bad-json", message);
        assertEquals(
                400, advice.handleHttpMessageNotReadableException(malformed).getStatusCodeValue());
        assertEquals(
                42,
                advice.handleIErrorException(new IErrorException(42, "business"))
                        .getBody()
                        .getCode());
        assertEquals(
                -1,
                advice.handleIErrorException(new IllegalStateException("internal"))
                        .getBody()
                        .getCode());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SoloFrameworkWebRequestUtil.PROTECTED_BODY_ATTRIBUTE, Boolean.TRUE);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        assertEquals(
                "请求正文无效",
                advice.handleHttpMessageNotReadableException(malformed).getBody().getMessage());
        assertEquals(
                "business",
                advice.handleIErrorException(new IErrorException(42, "business"))
                        .getBody()
                        .getMessage());
        request.setAttribute(SoloFrameworkWebRequestUtil.PROTECTED_BODY_ATTRIBUTE, Boolean.FALSE);
        assertEquals(
                -6, advice.handleHttpMessageNotReadableException(malformed).getBody().getCode());
        Throwable failure = new UnsupportedOperationException();
        advice.putExceptionLogLevel(failure, SoloFrameworkLoggingEnum.DEBUG);
        assertEquals(SoloFrameworkLoggingEnum.DEBUG, advice.getExceptionLogLevel(failure));
        advice.putExceptionLogLevel(
                UnsupportedOperationException.class, SoloFrameworkLoggingEnum.WARN);
        assertEquals(
                SoloFrameworkLoggingEnum.WARN,
                advice.getExceptionLogLevel(UnsupportedOperationException.class));
    }

    /**
     * 字段校验和集合校验保留错误业务码及可配置字段提示。
     *
     * @throws Exception 反射方法或校验配置失败时抛出
     */
    @Test
    public void mapsValidationFailures() throws Exception {
        Input target = new Input();
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(target, "input");
        binding.addError(new FieldError("input", "name", "不能为空"));
        MethodArgumentNotValidException failure =
                new MethodArgumentNotValidException(method("input"), binding);
        config.setShowValidFailField(true);
        assertTrue(
                advice.handleValidationExceptions(failure)
                        .getBody()
                        .getMessage()
                        .contains("[name]"));
        config.setShowValidFailField(false);
        assertFalse(
                advice.handleValidationExceptions(failure)
                        .getBody()
                        .getMessage()
                        .contains("[name]"));
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            ConstraintViolationException violations =
                    new ConstraintViolationException(factory.getValidator().validate(target));
            assertEquals(-5, advice.handleValidationExceptions(violations).getBody().getCode());
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setAttribute(
                    SoloFrameworkWebRequestUtil.PROTECTED_BODY_ATTRIBUTE, Boolean.TRUE);
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            assertEquals(
                    "请求正文无效", advice.handleValidationExceptions(violations).getBody().getMessage());
            assertEquals(
                    "请求正文无效", advice.handleValidationExceptions(failure).getBody().getMessage());
        }
    }

    /**
     * 业务异常的各重载保留原因链、格式化参数和空原因语义。
     */
    @Test
    public void preservesBusinessExceptionConstructors() {
        IErrorCode code =
                new IErrorCode() {

                    /**
                     * 返回测试业务码。
                     *
                     * @return 业务码
                     */
                    public Integer getCode() {
                        return 42;
                    }

                    /**
                     * 返回格式化消息。
                     *
                     * @return 消息模板
                     */
                    public String getMessage() {
                        return "invalid {0}";
                    }

                };
        assertEquals("invalid value", new IErrorException(code, "value").getErrorMessage());
        assertNull(new IErrorException(42, "message", null).getCause());
        Throwable cause = new IllegalArgumentException();
        assertSame(cause, new IErrorException(code, cause, "value").getCause());
        assertSame(cause, new IErrorException(42, "message", cause).getCause());
    }

    /**
     * 国际化开启时读取字段约束及集合约束属性，空字段名不追加字段提示。
     *
     * @throws Exception 方法解析或上下文恢复失败时抛出
     */
    @Test
    public void translatesValidationMessagesAndBlankFieldNames() throws Exception {
        org.springframework.context.ApplicationContext contextBefore =
                SoloFrameworkContextHolder.getApplicationContext();
        Field holder = SoloFrameworkContextHolder.class.getDeclaredField("applicationContext");
        holder.setAccessible(true);
        try (org.springframework.context.support.GenericApplicationContext context =
                        new org.springframework.context.support.GenericApplicationContext();
                ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            org.springframework.context.support.StaticMessageSource messages =
                    new org.springframework.context.support.StaticMessageSource();
            messages.addMessage("validation.message", Locale.getDefault(), "字段不能为空");
            context.getBeanFactory().registerSingleton("messageSource", messages);
            context.refresh();
            holder.set(null, context);
            SoloFrameworkRuntimeInfo.INSTANCE
                    .getSoloFrameworkProperties()
                    .getWeb()
                    .getInternation()
                    .setEnabled(true);
            Input input = new Input();
            BeanPropertyBindingResult binding = new BeanPropertyBindingResult(input, "input");
            binding.addError(new FieldError("input", "name", "validation.message"));
            assertEquals(
                    "字段不能为空",
                    advice.handleValidationExceptions(
                                    new MethodArgumentNotValidException(method("input"), binding))
                            .getBody()
                            .getMessage());
            ConstraintViolationException violations =
                    new ConstraintViolationException(factory.getValidator().validate(input));
            assertEquals(-5, advice.handleValidationExceptions(violations).getBody().getCode());
            config.setShowValidFailField(true);
            assertFalse(ReflectionTestUtils.invokeMethod(advice, "showValidFailField", " "));
        } finally {
            holder.set(null, contextBefore);
        }
    }

    /**
     * 使用标准请求和响应适配器执行 Advice。
     *
     * @param body 业务正文
     * @return Advice 处理结果
     * @throws Exception 方法解析失败时抛出
     */
    private Object write(Object body) throws Exception {
        return advice.beforeBodyWrite(
                body,
                method("plain"),
                MediaType.APPLICATION_JSON,
                MappingJackson2HttpMessageConverter.class,
                new ServletServerHttpRequest(new MockHttpServletRequest()),
                new ServletServerHttpResponse(new MockHttpServletResponse()));
    }

    /**
     * 创建响应方法元信息。
     *
     * @param name 方法名称
     * @return 返回类型参数
     * @throws Exception 方法不存在时抛出
     */
    private MethodParameter method(String name) throws Exception {
        Method method =
                name.equals("input")
                        ? Endpoints.class.getMethod(name, Input.class)
                        : Endpoints.class.getMethod(name);
        return new MethodParameter(method, -1);
    }

    /**
     * 支持方法及类级组合排除的标记。
     */
    @NoApiResponse
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.METHOD, ElementType.TYPE})
    public @interface Exclude {

    }

    /**
     * 响应方法测试模型。
     */
    public static class Endpoints {

        /**
         * 普通响应入口。
         *
         * @return 测试数据
         */
        public Object plain() {
            return "value";
        }

        /**
         * 排除统一包装的入口。
         *
         * @return 测试数据
         */
        @Exclude
        public Object excluded() {
            return "value";
        }

        /**
         * 参数校验入口。
         *
         * @param input 校验模型
         */
        public void input(Input input) {}

    }

    /**
     * 整类排除统一包装的模型。
     */
    @Exclude
    public static class Excluded {

        /**
         * 提供类级标记解析入口。
         */
        public void call() {}

    }

    /**
     * 字段校验模型。
     */
    public static class Input {

        @NotBlank public String name;

    }

}
