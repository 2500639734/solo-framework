package com.solo.framework.core.thread;

import java.util.concurrent.ExecutorService;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.scheduling.concurrent.ConcurrentTaskExecutor;

/**
 * Spring {@code @Async} 使用的线程池适配器。 <p>这里的作用主要有两点： 1. 将自定义的 {@link ExecutorService} 适配成 Spring 可识别的 {@link ConcurrentTaskExecutor} 2. 在 Spring 容器销毁时，主动关闭底层线程池，避免线程资源泄漏。
 */
public class ManagedAsyncTaskExecutor extends ConcurrentTaskExecutor implements DisposableBean {

    /**
     * 底层真实执行任务的线程池。
     *
     * <p>保留这个引用是为了在 {@link #destroy()} 中统一关闭线程池。
     */
    private final ExecutorService executorService;

    /**
     * 基于已有的线程池创建 Spring 异步执行器。
     *
     * @param executorService 已完成 TTL / MDC 包装的底层线程池
     */
    public ManagedAsyncTaskExecutor(ExecutorService executorService) {
        super(executorService);
        this.executorService = executorService;
    }

    /**
     * Spring 容器关闭时回调，释放底层线程池资源。
     */
    @Override
    public void destroy() {
        executorService.shutdown();
    }

}
