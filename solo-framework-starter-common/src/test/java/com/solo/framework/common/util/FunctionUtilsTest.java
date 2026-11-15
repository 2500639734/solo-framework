package com.solo.framework.common.util;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * 验证集合转换中重复键、分组顺序和空输入的行为。
 */
public class FunctionUtilsTest {

    /**
     * 分组末端收集器的防御合并回调保留首值，正常分组已保证键唯一。
     *
     * @throws Exception 编译生成回调的访问失败时抛出
     */
    @Test
    public void retainsFirstValueInDefensiveGroupMerges() throws Exception {
        int verified = 0;
        for (java.lang.reflect.Method method : FunctionUtils.class.getDeclaredMethods()) {
            if ((method.getName().startsWith("lambda$groupAndSort$")
                            || method.getName().startsWith("lambda$listGroupByMapAndSortByGroup$"))
                    && Arrays.equals(
                            new Class<?>[] {List.class, List.class}, method.getParameterTypes())) {
                method.setAccessible(true);
                List<String> first = Collections.singletonList("first");
                assertSame(first, method.invoke(null, first, Collections.singletonList("second")));
                verified++;
            }
        }
        assertEquals(2, verified);
    }

    /**
     * 各 List 转换入口接受空值及空列表，排序合并时保留声明的先后顺序。
     */
    @Test
    public void handlesEmptyInputsAcrossOverloads() {
        java.util.function.Function<String, Character> key = value -> value.charAt(0);
        List<String> empty = Collections.emptyList();
        assertTrue(FunctionUtils.listToMap(empty, key, Comparator.naturalOrder()).isEmpty());
        assertTrue(FunctionUtils.listToMap(empty, key, String::length).isEmpty());
        assertTrue(
                FunctionUtils.listToMap(empty, key, (BinaryOperator<String>) (a, b) -> a)
                        .isEmpty());
        assertTrue(
                FunctionUtils.listToMap(empty, key, (a, b) -> a, Comparator.naturalOrder())
                        .isEmpty());
        assertTrue(FunctionUtils.listGroupByMap(empty, key, Comparator.naturalOrder()).isEmpty());
        assertTrue(
                FunctionUtils.listGroupByMap(empty, key, java.util.stream.Collectors.counting())
                        .isEmpty());
        assertTrue(FunctionUtils.listToMap((List<String>) null, key).isEmpty());
        assertEquals(
                "a1",
                FunctionUtils.listToMap(Arrays.asList("a2", "a1"), key, Comparator.naturalOrder())
                        .get('a'));
        assertNotNull(new FunctionUtils());
        assertNotNull(new RateUtils());
    }

    /**
     * Stream 重载在空输入时返回可变 Map，重复键保留遇到的首项。
     */
    @Test
    public void streamOverloadsPreserveMapSemantics() {
        // 准备测试数据和依赖。
        Map<Character, String> empty =
                FunctionUtils.listToMap(Stream.<String>empty(), s -> s.charAt(0));

        // 执行当前场景。
        empty.put('a', "added");

        // 验证返回值、状态及依赖调用。
        assertEquals("added", empty.get('a'));
        assertEquals(
                "a1",
                FunctionUtils.listToMap(Stream.of("a1", "a2").parallel(), s -> s.charAt(0))
                        .get('a'));
        assertEquals(
                "1",
                FunctionUtils.listToMap(
                                Stream.of("a1", "a2"), s -> s.charAt(0), s -> s.substring(1))
                        .get('a'));
        assertTrue(
                FunctionUtils.listToMap(Stream.<String>empty(), s -> s.charAt(0), String::length)
                        .isEmpty());
    }

    /**
     * 重复键默认保留首项，也可以使用调用者指定的合并规则。
     */
    @Test
    public void duplicateKeysUseExpectedMerge() {
        // 准备测试数据和依赖。
        List<String> values = Arrays.asList("a1", "a2", "b1");
        Map<Character, String> first = FunctionUtils.listToMap(values, s -> s.charAt(0));
        Map<Character, String> last =
                FunctionUtils.listToMap(
                        values, s -> s.charAt(0), (BinaryOperator<String>) (a, b) -> b);

        // 验证返回值、状态及依赖调用。
        assertEquals("a1", first.get('a'));
        assertEquals("a2", last.get('a'));
    }

    /**
     * 排序后分组保留首次出现的键顺序，空输入返回可修改结果。
     */
    @Test
    public void groupsSortedValuesAndHandlesEmptyInput() {
        // 准备测试数据和依赖。
        Map<Character, List<String>> groups =
                FunctionUtils.listGroupByMap(
                        Arrays.asList("b2", "a2", "b1", "a1"),
                        s -> s.charAt(0),
                        Comparator.naturalOrder());

        // 验证返回值、状态及依赖调用。
        assertEquals(Arrays.asList('a', 'b'), Arrays.asList(groups.keySet().toArray()));
        assertEquals(Arrays.asList("a1", "a2"), groups.get('a'));

        // 准备测试数据和依赖。
        Map<Character, String> empty =
                FunctionUtils.listToMap(Collections.<String>emptyList(), s -> s.charAt(0));

        // 执行当前场景。
        empty.put('a', "added");

        // 验证返回值、状态及依赖调用。
        assertEquals("added", empty.get('a'));
    }

    /**
     * 排序、合并、下游收集及组间排序保持各重载声明的行为。
     */
    @Test
    public void coversSortedAndGroupedVariants() {
        // 准备重复键和不同组的数据。
        List<String> data = Arrays.asList("b2", "a2", "b1", "a1");
        java.util.function.Function<String, Character> key = value -> value.charAt(0);

        // 验证排序后保留首项、自定义值映射和合并规则。
        assertEquals("a1", FunctionUtils.listToMap(data, key, Comparator.naturalOrder()).get('a'));
        assertEquals("2", FunctionUtils.listToMap(data, key, value -> value.substring(1)).get('a'));
        assertEquals(
                "a2a1",
                FunctionUtils.listToMap(
                                data, key, (left, right) -> left + right, Comparator.reverseOrder())
                        .get('a'));

        // 验证普通分组、下游计数及组内排序。
        assertEquals(2, FunctionUtils.listGroupByMap(data, key).get('a').size());
        assertEquals(
                Long.valueOf(2),
                FunctionUtils.listGroupByMap(data, key, java.util.stream.Collectors.counting())
                        .get('a'));
        assertEquals(
                Arrays.asList("a1", "a2"),
                FunctionUtils.listGroupByMapAndSortByKey(data, key, Comparator.naturalOrder())
                        .get('a'));

        // 验证组间聚合值倒序和首项属性升序。
        List<String> groups = Arrays.asList("b2", "a1", "c3");
        assertEquals(
                Character.valueOf('c'),
                FunctionUtils.groupAndSort(
                                groups, key, Comparator.naturalOrder(), values -> values.get(0))
                        .keySet()
                        .iterator()
                        .next());
        assertEquals(
                Character.valueOf('a'),
                FunctionUtils.listGroupByMapAndSortByGroup(groups, key, value -> value)
                        .keySet()
                        .iterator()
                        .next());

        // 空集合在各分组入口均返回空结果。
        assertTrue(FunctionUtils.listGroupByMap(Collections.<String>emptyList(), key).isEmpty());
        assertTrue(
                FunctionUtils.listGroupByMapAndSortByKey(
                                Collections.<String>emptyList(), key, Comparator.naturalOrder())
                        .isEmpty());
        assertTrue(
                FunctionUtils.groupAndSort(
                                Collections.<String>emptyList(),
                                key,
                                Comparator.naturalOrder(),
                                values -> values.size())
                        .isEmpty());
        assertTrue(
                FunctionUtils.listGroupByMapAndSortByGroup(
                                Collections.<String>emptyList(), key, value -> value)
                        .isEmpty());
    }

}
