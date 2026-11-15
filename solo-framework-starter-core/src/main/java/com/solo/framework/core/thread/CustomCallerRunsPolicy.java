package com.solo.framework.core.thread;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;

/**
 * 带运行状态日志的 CallerRunsPolicy。
 */
@Slf4j
public class CustomCallerRunsPolicy extends ThreadPoolExecutor.CallerRunsPolicy {

    private final String poolName;

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param poolName 线程池名称
     */
    public CustomCallerRunsPolicy(String poolName) {
        this.poolName = poolName;
    }

    /**
     * 在线程池饱和时记录运行状态，并按 CallerRunsPolicy 处理任务。
     *
     * @param task 待执行的任务
     * @param executor 底层执行器
     */
    @Override
    public void rejectedExecution(Runnable task, ThreadPoolExecutor executor) {
        if (! executor.isShutdown()) {
            log.warn(
                    "线程池饱和，调用方执行任务, pool={}, core={}, max={}, keepAliveSeconds={}, active={}, queued={}, remaining={}",
                    poolName,
                    executor.getCorePoolSize(),
                    executor.getMaximumPoolSize(),
                    executor.getKeepAliveTime(TimeUnit.SECONDS),
                    executor.getActiveCount(),
                    executor.getQueue().size(),
                    executor.getQueue().remainingCapacity());
        }

        super.rejectedExecution(task, executor);
    }

}
