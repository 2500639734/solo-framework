package com.solo.framework.common.util;

import cn.hutool.core.collection.CollUtil;
import java.util.*;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 集合转换、分组与排序工具。
 */
public class FunctionUtils {

    /**
     * List转Map, 通过toMap()方法，返参Map为一对一
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param list 要转换的List
     * @param keyMapper 将List元素转换为Map键的函数
     * @return 转换后的Map：k-自定义字段，v-列表元素
     */
    public static <T, K> Map<K, T> listToMap(List<T> list, Function<T, K> keyMapper) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new HashMap<>();
        }

        return list.stream()
                .collect(Collectors.toMap(keyMapper, Function.identity(), (v1, v2) -> v1));
    }

    /**
     * List转Map, 通过toMap()方法，返参Map为一对一
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param list 要转换的List
     * @param keyMapper 将List元素转换为Map键的函数
     * @param comparator 排序器
     * @return 转换后的Map：k-自定义字段，v-列表元素
     */
    public static <T, K> Map<K, T> listToMap(
            List<T> list, Function<T, K> keyMapper, Comparator<T> comparator) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new HashMap<>();
        }

        return list.stream()
                .sorted(comparator)
                .collect(
                        Collectors.toMap(
                                keyMapper,
                                Function.identity(),
                                (v1, v2) -> v1,
                                LinkedHashMap::new));
    }

    /**
     * List转Map，通过toMap()方法，返参Map为一对一
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param <V> Map值的类型
     * @param list 要转换的List
     * @param keyMapper 将List元素转换为Map键的函数
     * @param valueMapper 将List元素转换为Map值的函数
     * @return 转换后的Map：k-自定义字段，v-列表元素
     */
    public static <T, K, V> Map<K, V> listToMap(
            List<T> list, Function<T, K> keyMapper, Function<T, V> valueMapper) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new HashMap<>();
        }

        return list.stream().collect(Collectors.toMap(keyMapper, valueMapper, (v1, v2) -> v1));
    }

    /**
     * List转Map，通过toMap()方法，返参Map为一对一
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param list 要转换的List
     * @param keyMapper 将List元素转换为Map键的函数
     * @param mergeFunction 自定义合并函数
     * @return 转换后的Map：k-自定义字段，v-列表元素
     */
    public static <T, K> Map<K, T> listToMap(
            List<T> list, Function<T, K> keyMapper, BinaryOperator<T> mergeFunction) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new HashMap<>();
        }

        return list.stream()
                .collect(Collectors.toMap(keyMapper, Function.identity(), mergeFunction));
    }

    /**
     * List转Map, 通过toMap()方法，返参Map为一对一
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param list 要转换的List
     * @param keyMapper 将List元素转换为Map键的函数
     * @param mergeFunction 自定义合并函数
     * @param comparator 排序器
     * @return 转换后的Map：k-自定义字段，v-列表元素
     */
    public static <T, K> Map<K, T> listToMap(
            List<T> list,
            Function<T, K> keyMapper,
            BinaryOperator<T> mergeFunction,
            Comparator<T> comparator) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new HashMap<>();
        }

        return list.stream()
                .sorted(comparator)
                .collect(
                        Collectors.toMap(
                                keyMapper, Function.identity(), mergeFunction, LinkedHashMap::new));
    }

    /**
     * List转Map, 通过toMap()方法，返参Map为一对一
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param stream 流
     * @param keyMapper 将List元素转换为Map键的函数
     * @return 转换后的Map：k-自定义字段，v-列表元素
     */
    public static <T, K> Map<K, T> listToMap(Stream<T> stream, Function<T, K> keyMapper) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        return stream.sequential()
                .collect(Collectors.toMap(keyMapper, Function.identity(), (v1, v2) -> v1));
    }

    /**
     * List转Map，通过toMap()方法，返参Map为一对一
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param <V> Map值的类型
     * @param stream 流
     * @param keyMapper 将List元素转换为Map键的函数
     * @param valueMapper 将List元素转换为Map值的函数
     * @return 转换后的Map：k-自定义字段，v-列表元素
     */
    public static <T, K, V> Map<K, V> listToMap(
            Stream<T> stream, Function<T, K> keyMapper, Function<T, V> valueMapper) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        return stream.sequential()
                .collect(Collectors.toMap(keyMapper, valueMapper, (v1, v2) -> v1));
    }

    /**
     * List转Map, 通过groupingBy()方法，返参Map为一对多
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param list 要转换的List
     * @param keyMapper 将List元素转换为Map键的函数
     * @return 转换后的Map：k-自定义字段，v-List
     */
    public static <T, K> Map<K, List<T>> listGroupByMap(List<T> list, Function<T, K> keyMapper) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new HashMap<>();
        }

        return list.stream().collect(Collectors.groupingBy(keyMapper));
    }

    /**
     * List转Map，通过groupingBy()方法，返参Map为一对多，支持排序
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param list 要转换的List
     * @param keyMapper 将List元素转换为Map键的函数
     * @param comparator 排序器
     * @return 转换后的Map：k-自定义字段，v-List，顺序受排序控制
     */
    public static <T, K> Map<K, List<T>> listGroupByMap(
            List<T> list, Function<T, K> keyMapper, Comparator<T> comparator) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new LinkedHashMap<>();
        }

        return list.stream()
                .sorted(comparator)
                .collect(Collectors.groupingBy(keyMapper, LinkedHashMap::new, Collectors.toList()));
    }

    /**
     * List转Map, 通过groupingBy()方法，返参Map为一对多，并使用自定义Collector
     *
     * @param <T> List中元素的类型
     * @param <K> Map键的类型
     * @param <D> 最终结果的类型
     * @param <A> 中间结果容器的类型
     * @param list 要转换的List
     * @param keyMapper 将List元素转换为Map键的函数
     * @param downstreamCollector 自定义的Collector，用于对分组后的值进行处理
     * @return 转换后的Map：k-自定义字段，v-List
     */
    public static <T, K, D, A> Map<K, D> listGroupByMap(
            List<T> list, Function<T, K> keyMapper, Collector<T, A, D> downstreamCollector) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new HashMap<>();
        }

        return list.stream().collect(Collectors.groupingBy(keyMapper, downstreamCollector));
    }

    /**
     * 分组并排序：List 转换为 {@code Map<K, List<T>>}，组内按指定规则排序
     *
     * @param <T> 列表元素类型
     * @param <K> Map 的 Key 类型
     * @param list 要转换的 List
     * @param keyMapper 分组键提取函数
     * @param comparator 组内排序规则
     * @return 分组后，组内排序后的 Map
     */
    public static <T, K> Map<K, List<T>> listGroupByMapAndSortByKey(
            List<T> list, Function<T, K> keyMapper, Comparator<T> comparator) {

        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new HashMap<>();
        }

        return list.stream()
                .collect(
                        Collectors.groupingBy(
                                keyMapper,
                                Collectors.collectingAndThen(
                                        Collectors.toList(),
                                        l ->
                                                l.stream()
                                                        .sorted(comparator)
                                                        .collect(Collectors.toList()))));
    }

    /**
     * 对列表先分组，再对每组进行倒序排序，最后对整个Map按每组的聚合值倒序排序。
     *
     * @param <T> 数据类型
     * @param <K> 数据类型
     * @param <G> 数据类型
     * @param list 原始数据列表
     * @param keyMapper 分组的 key 提取函数
     * @param demandQtyComparator 倒序比较器（组内）
     * @param groupAggregator 用于汇总每组的聚合函数
     * @return 分组+组内倒序+组间倒序排序的Map
     */
    public static <T, K, G extends Comparable<G>> Map<K, List<T>> groupAndSort(
            List<T> list,
            Function<T, K> keyMapper,
            Comparator<T> demandQtyComparator,
            Function<List<T>, G> groupAggregator) {
        if (CollUtil.isEmpty(list)) {
            return new LinkedHashMap<>();
        }

        // 分组并对组内排序（倒序）
        Map<K, List<T>> groupedMap =
                list.stream()
                        .collect(
                                Collectors.groupingBy(
                                        keyMapper,
                                        Collectors.collectingAndThen(
                                                Collectors.toList(),
                                                l ->
                                                        l.stream()
                                                                .sorted(demandQtyComparator)
                                                                .collect(Collectors.toList()))));

        // 对整个 Map 按照每组聚合值进行倒序排序
        return groupedMap
                .entrySet()
                .stream()
                .sorted(
                        (e1, e2) ->
                                groupAggregator
                                        .apply(e2.getValue())
                                        .compareTo(groupAggregator.apply(e1.getValue())))
                .collect(
                        Collectors.toMap(
                                Map.Entry::getKey,
                                Map.Entry::getValue,
                                (v1, v2) -> v1,
                                LinkedHashMap::new));
    }

    /**
     * List 分组后，按组内第一个元素的某个字段排序，返回有序 Map
     *
     * @param <T> 数据类型
     * @param <K> 数据类型
     * @param <U> 数据类型
     * @param list 待转换的数据列表
     * @param keyMapper 键转换函数
     * @param groupSortKeyExtractor 组间排序值提取函数
     * @return 按组首项排序值排列的有序分组 Map
     */
    public static <T, K, U extends Comparable<? super U>>
            Map<K, List<T>> listGroupByMapAndSortByGroup(
                    List<T> list, Function<T, K> keyMapper, Function<T, U> groupSortKeyExtractor) {
        // 空集合沿用工具约定，其余数据按调用方提供的转换或排序规则收集。
        if (CollUtil.isEmpty(list)) {
            return new LinkedHashMap<>();
        }

        return list.stream()
                .collect(Collectors.groupingBy(keyMapper))
                .entrySet()
                .stream()
                .sorted(Comparator.comparing(e -> groupSortKeyExtractor.apply(e.getValue().get(0))))
                .collect(
                        Collectors.toMap(
                                Map.Entry::getKey,
                                Map.Entry::getValue,
                                (v1, v2) -> v1,
                                LinkedHashMap::new));
    }

}
