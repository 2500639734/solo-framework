package com.solo.framework.common.function;

/**
 * 不带参数的结果供应契约。
 *
 * @param <T> 当前模型或处理结果的数据类型
 */
@FunctionalInterface
public interface NoArgSupplier<T> {

    /**
     * 获取无参数计算返回的结果。
     *
     * @return 供应函数计算得到的结果
     */
    T get();

}
