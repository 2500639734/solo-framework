package com.solo.framework.web.util;

import static org.junit.Assert.*;

import com.solo.framework.web.enums.IErrorCode;
import com.solo.framework.web.exception.IErrorException;
import java.util.*;
import org.junit.Test;

/**
 * 验证响应头读取和各类条件校验入口的空值边界。
 */
public class HttpAndValidationUtilsTest {

    /**
     * 响应头读取忽略大小写，缺少名称、集合或值时返回空。
     */
    @Test
    public void readsFirstHeaderAndHandlesMissingValues() {
        // 准备多值响应头和空值头。
        Map<String, Collection<String>> headers = new LinkedHashMap<>();
        headers.put("X-Result", Arrays.asList("first", "second"));
        headers.put("Empty", Collections.emptyList());

        // 验证大小写匹配和缺省分支。
        assertEquals("first", HttpResponseUtils.getFirstHeader(headers, "x-result"));
        assertNull(HttpResponseUtils.getFirstHeader(headers, "Empty"));
        assertNull(HttpResponseUtils.getFirstHeader(headers, "missing"));
        assertNull(HttpResponseUtils.getFirstHeader(null, "name"));
        assertNull(HttpResponseUtils.getFirstHeader(headers, null));
    }

    /**
     * 各类条件异常共用调用方错误码，非触发条件正常返回。
     */
    @Test
    public void appliesAllConditionalChecks() {
        // 使用固定错误契约，避免依赖运行环境和国际化状态。
        IErrorCode error =
                new IErrorCode() {

                    /**
                     * 返回测试错误码。
                     *
                     * @return 测试错误码
                     */
                    public Integer getCode() {
                        return 99;
                    }
                    /**
                     * 返回支持格式化的测试消息。
                     *
                     * @return 测试消息模板
                     */
                    public String getMessage() {
                        return "invalid {0}";
                    }

                };
        List<Runnable> checks =
                Arrays.asList(
                        () -> ValidatorUtils.isFalse(false, error, "value"),
                        () -> ValidatorUtils.isNull(null, error, "value"),
                        () -> ValidatorUtils.isBlank(" ", error, "value"),
                        () -> ValidatorUtils.isEmpty(Collections.emptyMap(), error, "value"));

        // 验证不同入口均保留错误码和格式化参数。
        for (Runnable check : checks) {
            try {
                check.run();
                fail("应触发条件异常");
            } catch (IErrorException expected) {
                assertEquals(99, expected.getErrorCode());
                assertEquals("invalid value", expected.getErrorMessage());
            }
        }

        // 非触发条件不抛出异常。
        ValidatorUtils.isFalse(true, error);
        ValidatorUtils.isNull(new Object(), error);
        ValidatorUtils.isBlank("value", error);
        ValidatorUtils.isEmpty(Collections.singletonMap("key", "value"), error);
    }

}
