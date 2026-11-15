package com.solo.framework.web.util;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.alibaba.fastjson2.annotation.JSONField;
import com.alibaba.fastjson2.filter.BeanContext;
import com.fasterxml.jackson.annotation.*;
import com.solo.framework.web.annotation.*;
import com.solo.framework.web.serializer.SensitiveFormatFilter;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import org.springframework.http.HttpEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.HandlerMethod;

/**
 * 验证日志副本的类型推导、动态字段、扁平化拒绝及输入别名传播。
 */
public class FormatterBoundariesTest {

    /**
     * 根字符、缺省长度、空排除列表及默认敏感字段保持确定的隐藏策略。
     */
    @Test
    public void formatsCharactersAndNullableExclusions() {
        RequestLogFormatter formatter = new RequestLogFormatter();
        assertEquals("[文本内容已隐藏]", formatter.format('x', null, 0));
        assertFalse(RequestLogFormatter.isSensitiveName(null));
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("password", "private-marker");
        map.put("ordinary", "kept");
        assertEquals("{\"ordinary\":\"kept\"}", formatter.format(map, null, 0));
        String typed = formatter.format(new Input(), null, 0);
        assertTrue(typed.contains("kept"));
        assertFalse(typed.contains("private-marker"));
        assertTrue(formatter.format(new VisibleDynamic(), null, 0).contains("dynamic-value"));
        assertFalse(formatter.format(new HiddenDynamic(), null, 0).contains("private-marker"));
        assertEquals(Collections.emptyList(), formatter.exclusionsForHandler(new Object(), null));
    }

    /**
     * 请求体支持 HttpEntity、集合和缺省泛型，未知处理器与损坏 JSON 使用固定标记。
     *
     * @throws Exception 处理器方法解析失败时抛出
     */
    @Test
    public void resolvesEntitiesCollectionsAndUnknownHandlers() throws Exception {
        RequestLogFormatter formatter = new RequestLogFormatter();
        byte[] body =
                "{\"ordinary\":\"kept\",\"token\":\"private-marker\"}"
                        .getBytes(StandardCharsets.UTF_8);
        assertEquals(
                "[请求类型未知]",
                formatter.formatCachedJson(body, StandardCharsets.UTF_8, new Object(), null, 0));
        assertEquals(
                "[请求类型未知]",
                formatter.formatCachedJson(
                        body, StandardCharsets.UTF_8, handler("plain", String.class), null, 0));
        for (String name : new String[] {"entity", "rawEntity"}) {
            String text =
                    formatter.formatCachedJson(
                            body, StandardCharsets.UTF_8, handler(name, HttpEntity.class), null, 0);
            assertTrue(text.contains("kept"));
            assertFalse(text.contains("private-marker"));
        }
        String list =
                formatter.formatCachedJson(
                        "[{\"ordinary\":\"kept\",\"masked\":\"private-marker\"}]"
                                .getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8,
                        handler("list", List.class),
                        null,
                        0);
        assertTrue(list.contains("kept"));
        assertFalse(list.contains("private-marker"));
        assertEquals(
                "[请求体无法记录]",
                formatter.formatCachedJson(
                        new byte[] {'{'},
                        StandardCharsets.UTF_8,
                        handler("body", Input.class),
                        null,
                        0));
    }

    /**
     * 显式别名排除传递到内部属性名，getter 与字段的隐藏规则共用同一类型图。
     *
     * @throws Exception 处理器方法解析失败时抛出
     */
    @Test
    public void propagatesAliasesAndGetterRules() throws Exception {
        RequestLogFormatter formatter = new RequestLogFormatter();
        HandlerMethod handler = handler("body", Input.class);
        List<String> excluded =
                formatter.exclusionsForHandler(handler, Collections.singletonList("external"));
        assertTrue(excluded.contains("ordinary"));
        assertTrue(excluded.contains("flag"));
        assertTrue(excluded.contains("hidden"));
        String text =
                formatter.formatCachedJson(
                        "{\"external\":\"private-marker\",\"ordinary\":\"private-marker\",\"included\":\"kept\"}"
                                .getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8,
                        handler,
                        Collections.singletonList("external"),
                        0);
        assertFalse(text.contains("private-marker"));
        assertTrue(text.contains("kept"));
        SensitiveFormat annotation =
                Input.class.getField("masked").getAnnotation(SensitiveFormat.class);
        BeanContext context = mock(BeanContext.class);
        when(context.getAnnotation(SensitiveFormat.class)).thenReturn(annotation);
        assertNull(new SensitiveFormatFilter().process(context, new Input(), "masked", null));
    }

    /**
     * 两种扁平化注解和隐藏动态 getter 均拒绝缓存回退，避免无法映射的字段泄漏。
     *
     * @throws Exception 处理器方法解析失败时抛出
     */
    @Test
    public void rejectsUnwrappedAndHiddenDynamicShapes() throws Exception {
        RequestLogFormatter formatter = new RequestLogFormatter();
        for (Class<?> type :
                new Class<?>[] {Unwrapped.class, FastUnwrapped.class, HiddenDynamic.class}) {
            HandlerMethod handler = handler("unsafe", type);
            assertEquals(
                    "[请求体无法记录]",
                    formatter.formatCachedJson(
                            "{}".getBytes(StandardCharsets.UTF_8),
                            StandardCharsets.UTF_8,
                            handler,
                            null,
                            0));
        }
    }

    /**
     * 生成指定参数类型的处理方法。
     *
     * @param method 方法名
     * @param type 参数类型
     * @return MVC 处理方法
     * @throws Exception 方法不存在时抛出
     */
    private HandlerMethod handler(String method, Class<?> type) throws Exception {
        return new HandlerMethod(new Endpoint(), Endpoint.class.getMethod(method, type));
    }

    /**
     * 支持不同输入结构的处理端点。
     */
    public static class Endpoint {

        /**
         * 普通参数不声明请求正文。
         *
         * @param value 普通参数
         */
        public void plain(String value) {}

        /**
         * 声明带泛型的 HttpEntity 正文。
         *
         * @param value 请求实体
         */
        public void entity(HttpEntity<Input> value) {}

        /**
         * 声明缺少泛型的 HttpEntity 正文。
         *
         * @param value 请求实体
         */
        public void rawEntity(HttpEntity value) {}

        /**
         * 声明集合正文。
         *
         * @param value 请求集合
         */
        public void list(@RequestBody List<Input> value) {}

        /**
         * 声明类型化正文。
         *
         * @param value 请求模型
         */
        public void body(@RequestBody Input value) {}

        /**
         * 声明 Jackson 扁平化模型。
         *
         * @param value 请求模型
         */
        public void unsafe(@RequestBody Unwrapped value) {}

        /**
         * 声明 FastJSON 扁平化模型。
         *
         * @param value 请求模型
         */
        public void unsafe(@RequestBody FastUnwrapped value) {}

        /**
         * 声明隐藏动态字段模型。
         *
         * @param value 请求模型
         */
        public void unsafe(@RequestBody HiddenDynamic value) {}

    }

    /**
     * 组合输入别名、忽略开关及 getter 规则的模型。
     */
    public static class Input {

        @JsonAlias("external")
        public String ordinary = "kept";

        @JsonIgnore(false)
        public String included = "kept";

        @SensitiveFormat public String masked = "private-marker";

        @JsonIgnoreProperties({})
        public Input contextual;

        @JsonUnwrapped(enabled = false)
        public Input nested;

        @JSONField public String json = "kept";

        @JsonProperty("authorization")
        public String credentialAlias = "private-marker";

        /**
         * 通过 getter 隐藏文本。
         *
         * @return 内部测试数据
         */
        @NoRequestLoggingField
        public String getHidden() {
            return "private-marker";
        }

        /**
         * 布尔 getter 同样支持日志隐藏。
         *
         * @return 测试标记
         */
        @NoRequestLoggingField
        public boolean isFlag() {
            return true;
        }

        /**
         * 不完整 getter 名称保持原名称。
         *
         * @return 测试值
         */
        public String get() {
            return "kept";
        }

        /**
         * 不完整 setter 名称保持原名称。
         */
        public void set() {}

        /**
         * 不完整布尔 getter 名称保持原名称。
         *
         * @return 测试标记
         */
        public boolean is() {
            return false;
        }

    }

    /**
     * 可见动态属性的模型。
     */
    public static class VisibleDynamic {

        public String ordinary = "kept";

        /**
         * 提供可见动态字段。
         *
         * @return 普通动态属性
         */
        @JsonAnyGetter
        public Map<String, Object> properties() {
            return Collections.singletonMap("dynamic", "dynamic-value");
        }

    }

    /**
     * 隐藏动态属性的模型。
     */
    public static class HiddenDynamic {

        public String ordinary = "kept";

        /**
         * 提供必须整体隐藏的动态字段。
         *
         * @return 内部动态属性
         */
        @JsonAnyGetter
        @NoRequestLoggingField
        public Map<String, Object> properties() {
            return Collections.singletonMap("hidden", "private-marker");
        }

    }

    /**
     * Jackson 扁平化输入模型。
     */
    public static class Unwrapped {

        @JsonUnwrapped public Input nested;

    }

    /**
     * FastJSON 扁平化输入模型。
     */
    public static class FastUnwrapped {

        @JSONField(unwrapped = true)
        public Input nested;

    }

}
