package com.solo.framework.common.function;

/**
 * 不带参数的消费动作契约。
 */
@FunctionalInterface
public interface NoArgConsumer {

    /**
     * 执行无参数的消费动作。
     */
    void accept();

}
