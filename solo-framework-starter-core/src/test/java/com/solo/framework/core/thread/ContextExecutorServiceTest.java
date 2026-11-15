package com.solo.framework.core.thread;

import static org.junit.Assert.*;

import com.solo.framework.core.context.SoloFrameworkTraceIdContextHolder;
import java.util.Arrays;
import java.util.concurrent.*;
import org.junit.Test;
import org.slf4j.MDC;

/**
 * 验证线程池传播与恢复 TTL 和 MDC 的行为。
 */
public class ContextExecutorServiceTest {

    /**
     * 提交、批量任务和异常任务均传播当前上下文，复用线程不遗留上次数据。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void propagatesAndClearsAcrossTasks() throws Exception {
        // 准备测试数据和依赖。
        ExecutorService raw = Executors.newSingleThreadExecutor();
        ExecutorService executor = new ContextExecutorService(raw);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            SoloFrameworkTraceIdContextHolder.setTraceId("trace-one");
            MDC.put("trace", "one");
            assertEquals(
                    "trace-one:one",
                    executor.submit(
                                    () ->
                                            SoloFrameworkTraceIdContextHolder.getTraceId()
                                                    + ":"
                                                    + MDC.get("trace"))
                            .get());
            assertEquals(
                    "one", executor.invokeAll(Arrays.asList(() -> MDC.get("trace"))).get(0).get());
            assertEquals(
                    "one",
                    executor.invokeAny(Arrays.asList(() -> MDC.get("trace")), 1, TimeUnit.SECONDS));
            assertEquals(
                    "one",
                    executor.invokeAll(Arrays.asList(() -> MDC.get("trace")), 1, TimeUnit.SECONDS)
                            .get(0)
                            .get());
            try {
                executor.submit(
                                () -> {
                                    throw new IllegalStateException();
                                })
                        .get();
                fail("任务应抛出异常");
            } catch (ExecutionException expected) {
                assertTrue(expected.getCause() instanceof IllegalStateException);
            }
            SoloFrameworkTraceIdContextHolder.removeTraceId();
            MDC.clear();
            assertNull(executor.submit(() -> MDC.get("trace")).get());
            assertNull(executor.submit(SoloFrameworkTraceIdContextHolder::getTraceId).get());
        } finally {
            SoloFrameworkTraceIdContextHolder.removeTraceId();
            MDC.clear();
            executor.shutdownNow();
        }
    }

    /**
     * 真实线程池饱和后触发调用方执行，任务修改后恢复调用方上下文。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void restoresCallerContext() throws Exception {
        // 准备测试数据和依赖。
        ExecutorService raw =
                new ThreadPoolExecutor(
                        1,
                        1,
                        0,
                        TimeUnit.SECONDS,
                        new SynchronousQueue<>(),
                        new ThreadPoolExecutor.CallerRunsPolicy());
        ExecutorService executor = new ContextExecutorService(raw);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            // 占用唯一工作线程，使后续任务在当前调用线程执行。
            executor.submit(
                    () -> {
                        started.countDown();
                        release.await();
                        return null;
                    });
            assertTrue(started.await(2, TimeUnit.SECONDS));
            MDC.put("trace", "caller");
            SoloFrameworkTraceIdContextHolder.setTraceId("caller");
            Thread caller = Thread.currentThread();
            executor.submit(
                            () -> {
                                assertSame(caller, Thread.currentThread());
                                assertEquals(
                                        "caller", SoloFrameworkTraceIdContextHolder.getTraceId());
                                MDC.put("trace", "changed");
                                SoloFrameworkTraceIdContextHolder.setTraceId("changed");
                            })
                    .get(2, TimeUnit.SECONDS);
            assertEquals("caller", MDC.get("trace"));
            assertEquals("caller", SoloFrameworkTraceIdContextHolder.getTraceId());
        } finally {
            release.countDown();
            SoloFrameworkTraceIdContextHolder.removeTraceId();
            MDC.clear();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS));
        }
    }

    /**
     * 批量超时取消后工作线程恢复上下文，关闭操作传递到底层线程池。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void cleansUpCancelledTasksAndClosesDelegate() throws Exception {
        // 准备测试数据和依赖。
        ExecutorService raw = Executors.newSingleThreadExecutor();
        ExecutorService executor = new ContextExecutorService(raw);
        CountDownLatch release = new CountDownLatch(1);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            MDC.put("trace", "cancelled");
            java.util.List<Future<String>> futures =
                    executor.invokeAll(
                            Arrays.asList(
                                    () -> {
                                        release.await();
                                        return MDC.get("trace");
                                    }),
                            20,
                            TimeUnit.MILLISECONDS);
            assertTrue(futures.get(0).isCancelled());
            MDC.clear();
            assertNull(executor.submit(() -> MDC.get("trace")).get(2, TimeUnit.SECONDS));
            assertNull(raw.submit(() -> MDC.get("trace")).get(2, TimeUnit.SECONDS));
            executor.shutdown();
            assertTrue(raw.isShutdown());
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            MDC.clear();
            executor.shutdownNow();
        }
    }

}
