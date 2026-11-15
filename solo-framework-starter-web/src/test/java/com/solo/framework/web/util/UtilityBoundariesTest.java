package com.solo.framework.web.util;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.alibaba.fastjson2.JSONReader;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanProperty;
import com.solo.framework.core.context.SoloFrameworkContextHolder;
import com.solo.framework.core.env.SoloFrameworkRuntimeInfo;
import com.solo.framework.core.properties.SoloFrameworkProperties;
import com.solo.framework.web.enums.ErrorCodeEnums;
import com.solo.framework.web.exception.IErrorException;
import com.solo.framework.web.serializer.*;
import com.solo.framework.web.validation.CreateGroup;
import com.solo.framework.web.wrapper.BufferingClientHttpResponseWrapper;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;
import javax.validation.constraints.NotBlank;
import org.junit.*;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.http.*;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

/**
 * 验证通用 Web 工具的空值、字符集、异常、分组校验及序列化上下文边界。
 */
public class UtilityBoundariesTest {

    private SoloFrameworkProperties previous;

    /**
     * 安装当前工具测试使用的消息配置。
     */
    @Before
    public void prepareRuntime() {
        previous = SoloFrameworkRuntimeInfo.INSTANCE.getSoloFrameworkProperties();
        SoloFrameworkProperties properties = new SoloFrameworkProperties();
        properties.getWeb().getInternation().setEnabled(false);
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(properties);
    }

    /**
     * 还原其他测试的消息配置。
     */
    @After
    public void restoreRuntime() {
        SoloFrameworkRuntimeInfo.INSTANCE.setSoloFrameworkProperties(previous);
    }

    /**
     * 各空值检查入口保留指定错误码，分组校验通过后正常返回。
     *
     * @throws Exception 测试容器恢复失败时抛出
     */
    @Test
    public void validatesEveryEmptyShapeAndGroups() throws Exception {
        assertThrows(
                IErrorException.class,
                () -> ValidatorUtils.isTrue(true, ErrorCodeEnums.ERROR, (Object[]) null));
        assertThrows(
                IErrorException.class, () -> ValidatorUtils.isBlank(null, ErrorCodeEnums.ERROR));
        ValidatorUtils.isBlank("value", ErrorCodeEnums.ERROR);
        assertThrows(
                IErrorException.class,
                () -> ValidatorUtils.isEmpty((Collection<?>) null, ErrorCodeEnums.ERROR));
        assertThrows(
                IErrorException.class,
                () -> ValidatorUtils.isEmpty(Collections.emptyList(), ErrorCodeEnums.ERROR));
        ValidatorUtils.isEmpty(Collections.singletonList("value"), ErrorCodeEnums.ERROR);
        assertThrows(
                IErrorException.class,
                () -> ValidatorUtils.isEmpty((Map<?, ?>) null, ErrorCodeEnums.ERROR));
        ValidatorUtils.isEmpty(Collections.singletonMap("key", "value"), ErrorCodeEnums.ERROR);
        ApplicationContext previous = SoloFrameworkContextHolder.getApplicationContext();
        Field field = SoloFrameworkContextHolder.class.getDeclaredField("applicationContext");
        field.setAccessible(true);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            validator.afterPropertiesSet();
            context.getBeanFactory().registerSingleton("validator", validator);
            context.refresh();
            field.set(null, context);
            Input input = new Input();
            ValidatorUtils.validate(input);
            assertThrows(
                    IErrorException.class, () -> ValidatorUtils.validate(input, CreateGroup.class));
            input.name = "valid";
            ValidatorUtils.validate(input, CreateGroup.class);
        } finally {
            field.set(null, previous);
            validator.close();
        }
    }

    /**
     * 请求头前缀、空排除项与扩展 JSON 媒体类型均有确定行为。
     */
    @Test
    public void handlesHeaderAndUriBoundaryInputs() {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        headers.put("Sec-Fetch-Site", Collections.singletonList("same-origin"));
        headers.put("x-ignored-test", Collections.singletonList("hidden"));
        headers.put("x-custom", Collections.singletonList("visible"));
        assertEquals(
                Collections.singletonMap("x-custom", "visible"),
                SoloFrameworkWebRequestUtil.getCustomHeaders(headers));
        Map<String, String> values = new HashMap<>();
        values.put("keep", "value");
        SoloFrameworkWebRequestUtil.removeExcludedNames(values, Arrays.asList(null, "other"));
        assertEquals("value", values.get("keep"));
        assertEquals("", SoloFrameworkWebRequestUtil.getRequestBody(null, null));
        assertFalse(
                SoloFrameworkWebRequestUtil.matchesExcludeUri("/test", Collections.emptyList()));
        assertFalse(
                SoloFrameworkWebRequestUtil.matchesExcludeUri("/test", Arrays.asList(null, " ")));
        assertTrue(
                SoloFrameworkWebRequestUtil.isJsonOrFormContentType(
                        MediaType.parseMediaType("application/custom+json")));
        Map<String, Collection<String>> responseHeaders = new LinkedHashMap<>();
        responseHeaders.put("X-Test", null);
        assertNull(HttpResponseUtils.getFirstHeader(responseHeaders, "x-test"));
    }

    /**
     * 缓存正文按配置截断，读取失败转为固定公开异常。
     *
     * @throws Exception 响应模拟失败时抛出
     */
    @Test
    public void truncatesAndRejectsUnreadableResponseBodies() throws Exception {
        BufferingClientHttpResponseWrapper wrapper =
                new BufferingClientHttpResponseWrapper(
                        new MockClientHttpResponse("abcdef".getBytes("UTF-8"), HttpStatus.OK));
        assertTrue(SoloFrameworkWebRequestUtil.extractResponseBody(wrapper, 2).startsWith("ab..."));
        assertEquals("abcdef", SoloFrameworkWebRequestUtil.extractResponseBody(wrapper, 0));
        ClientHttpResponse broken = mock(ClientHttpResponse.class);
        when(broken.getHeaders()).thenReturn(new HttpHeaders());
        when(broken.getBody()).thenThrow(new IOException("测试读取失败"));
        IErrorException error =
                assertThrows(
                        IErrorException.class,
                        () ->
                                SoloFrameworkWebRequestUtil.extractResponseBody(
                                        new BufferingClientHttpResponseWrapper(broken), 2));
        assertEquals("解析响应体失败", error.getErrorMessage());
    }

    /**
     * 序列化规则支持空上下文和空值，日期空值与非法内容遵守各输入协议。
     *
     * @throws Exception 日期读取失败时抛出
     */
    @Test
    public void handlesSerializationNullsAndContextDefaults() throws Exception {
        SensitiveFormatSerializer serializer = new SensitiveFormatSerializer();
        assertNull(serializer.format(null));
        assertThrows(
                IllegalArgumentException.class, () -> new SensitiveFormatSerializer(1, -1, '*'));
        assertSame(serializer, serializer.createContextual(null, null));
        assertSame(serializer, serializer.createContextual(null, mock(BeanProperty.class)));
        SensitiveFormatFilter filter = new SensitiveFormatFilter();
        assertEquals("value", filter.process(null, new Object(), "name", "value"));
        FlexibleLocalDateTimeDeserializer dates = new FlexibleLocalDateTimeDeserializer();
        try (JSONReader reader = JSONReader.of("null")) {
            assertNull(dates.readObject(reader, null, null, 0));
        }
        JsonParser parser = mock(JsonParser.class);
        when(parser.getValueAsString()).thenReturn(null);
        assertThrows(
                com.fasterxml.jackson.databind.JsonMappingException.class,
                () -> dates.deserialize(parser, null));
    }

    /**
     * 普通写入、空批次及不足一页均生成可读取 Excel 文件，非法页大小提前失败。
     */
    @Test
    public void writesEmptyAndShortExcelBatches() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ExcelUtils.export(output, ExcelUtilsTest.Row.class, Collections.emptyList());
        assertTrue(
                ExcelUtils.importExcel(
                                new ByteArrayInputStream(output.toByteArray()),
                                ExcelUtilsTest.Row.class)
                        .isEmpty());
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        ExcelUtils.exportBatch(
                                output, ExcelUtilsTest.Row.class, 0, (page, size) -> null));
        ByteArrayOutputStream empty = new ByteArrayOutputStream();
        ExcelUtils.exportBatch(empty, ExcelUtilsTest.Row.class, 2, (page, size) -> null);
        assertTrue(empty.size() > 0);
        ByteArrayOutputStream shortPage = new ByteArrayOutputStream();
        ExcelUtils.exportBatch(
                shortPage,
                ExcelUtilsTest.Row.class,
                2,
                (page, size) -> Collections.singletonList(new ExcelUtilsTest.Row()));
        assertTrue(shortPage.size() > 0);
    }

    /**
     * 仅创建分组要求名称的校验模型。
     */
    public static class Input {

        @NotBlank(groups = CreateGroup.class)
        public String name;

    }

}
