package com.solo.framework.core.thread;

import com.alibaba.ttl.threadpool.TtlExecutors;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.MDC;

/**
 * 显式传播 TTL 与 MDC 的线程池包装器。
 */
public final class ContextExecutorService extends AbstractExecutorService {

    private final ExecutorService delegate;

    /**
     * 包装已有线程池，关闭此包装器也会关闭底层线程池。
     *
     * @param executorService 底层线程池
     */
    public ContextExecutorService(ExecutorService executorService) {
        this.delegate =
                TtlExecutors.getTtlExecutorService(
                        Objects.requireNonNull(executorService, "executorService"));
    }

    /**
     * 捕获提交线程的 MDC，任务结束后恢复执行线程原有状态。
     *
     * @param command 待执行任务
     */
    @Override
    public void execute(Runnable command) {
        // 提交前检查任务并捕获调用线程 MDC。
        Objects.requireNonNull(command, "command");
        Map<String, String> captured = MDC.getCopyOfContextMap();

        // 任务在执行线程中使用捕获快照，结束后恢复原上下文。
        delegate.execute(
                () -> {
                    Map<String, String> previous = MDC.getCopyOfContextMap();
                    try {
                        restore(captured);
                        command.run();
                    } finally {
                        restore(previous);
                    }
                });
    }

    /**
     * 恢复指定 MDC，null 表示清空。
     *
     * @param context 当前执行上下文
     */
    private static void restore(Map<String, String> context) {
        if (context == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(context);
        }
    }

    /**
     * 向底层执行器提交有序关闭请求。
     */
    @Override
    public void shutdown() {
        delegate.shutdown();
    }

    /**
     * 向底层执行器提交立即关闭请求并返回未开始任务。
     *
     * @return 尚未开始执行的任务列表
     */
    @Override
    public List<Runnable> shutdownNow() {
        return delegate.shutdownNow();
    }

    /**
     * 读取底层执行器是否已开始关闭。
     *
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean isShutdown() {
        return delegate.isShutdown();
    }

    /**
     * 读取底层执行器是否已完成关闭。
     *
     * @return 满足上述条件时返回 true，否则返回 false
     */
    @Override
    public boolean isTerminated() {
        return delegate.isTerminated();
    }

    /**
     * 在指定等待时间内等待底层执行器结束。
     *
     * @param timeout 最长等待时间
     * @param unit 时间单位
     * @return 满足上述条件时返回 true，否则返回 false
     * @throws InterruptedException 当前操作无法完成时抛出
     */
    @Override
    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        return delegate.awaitTermination(timeout, unit);
    }

}
