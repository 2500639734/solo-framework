package com.solo.framework.lock.test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.solo.framework.lock.LockTransactionTemplate;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.redisson.api.*;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.*;

/**
 * 验证锁获取、事务提交回滚和失败清理的执行顺序。
 */
public class LockTransactionTemplateTest {

    /**
     * 单键入口使用默认竞争异常，回调不会执行。
     *
     * @throws Exception 模拟锁接口失败时抛出
     */
    @Test
    public void reportsDefaultLockFailure() throws Exception {
        RedissonClient client = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(client.getLock("occupied")).thenReturn(lock);
        LockTransactionTemplate template =
                new LockTransactionTemplate(client, new TestManager(new ArrayList<>()));
        IllegalStateException failure =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                template.execute(
                                        "occupied",
                                        status -> {
                                            fail("竞争失败不能执行事务");
                                            return null;
                                        }));
        assertEquals("获取分布式锁失败", failure.getMessage());
        verify(lock, never()).unlock();
    }

    /**
     * 中断恢复线程标记，解锁失败时继续清理其他已取得的锁。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void handlesInterruptAndUnlockFailure() throws Exception {
        // 准备测试数据和依赖。
        List<String> events = new ArrayList<>();
        RedissonClient client = locks(events, true);

        // 执行当前场景。
        when(client.getLock("b").tryLock(1, -1, TimeUnit.SECONDS))
                .thenThrow(new InterruptedException());

        // 执行当前场景，并在结束后清理测试资源。
        try {
            new LockTransactionTemplate(client, new TestManager(events))
                    .execute(
                            Arrays.asList("a", "b"),
                            1,
                            TimeUnit.SECONDS,
                            IllegalStateException::new,
                            status -> null);
            fail("应报告中断");
        } catch (IllegalStateException expected) {
            assertTrue(Thread.currentThread().isInterrupted());
            assertTrue(events.contains("unlock:a"));
        } finally {
            Thread.interrupted();
        }

        // 执行当前场景。
        events.clear();
        client = locks(events, true);

        // 准备测试数据和依赖。
        RLock second = client.getLock("b");

        // 执行当前场景。
        doThrow(new IllegalStateException()).when(second).unlock();
        new LockTransactionTemplate(client, new TestManager(events))
                .execute(
                        Arrays.asList("a", "b"),
                        1,
                        TimeUnit.SECONDS,
                        IllegalStateException::new,
                        status -> null);

        // 验证返回值、状态及依赖调用。
        assertTrue(events.contains("unlock:a"));
    }

    /**
     * 参与外层事务的锁在外层回滚完成后释放。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void releasesAfterOuterRollback() throws Exception {
        // 准备测试数据和依赖。
        List<String> events = new ArrayList<>();
        TestManager manager = new TestManager(events);
        LockTransactionTemplate locks = new LockTransactionTemplate(locks(events, true), manager);

        // 执行当前场景。
        new TransactionTemplate(manager)
                .execute(
                        status -> {
                            locks.execute("a", inner -> null);
                            assertFalse(events.contains("unlock:a"));
                            status.setRollbackOnly();
                            return null;
                        });

        // 验证返回值、状态及依赖调用。
        assertEquals(Arrays.asList("lock:a", "rollback", "unlock:a"), events);
    }

    /**
     * 多锁按排序取得，事务提交后逆序释放。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void commitsBeforeUnlockAndParticipatesInOuterTransaction() throws Exception {
        // 准备测试数据和依赖。
        List<String> events = new ArrayList<>();
        RedissonClient client = locks(events, true);
        TestManager manager = new TestManager(events);
        LockTransactionTemplate template = new LockTransactionTemplate(client, manager);

        // 执行当前场景。
        template.execute(
                Arrays.asList("b", "a", "a"),
                1,
                TimeUnit.SECONDS,
                IllegalStateException::new,
                status -> {
                    events.add("action");
                    return null;
                });

        // 验证返回值、状态及依赖调用。
        assertEquals(
                Arrays.asList("lock:a", "lock:b", "action", "commit", "unlock:b", "unlock:a"),
                events);

        // 执行当前场景。
        events.clear();
        new TransactionTemplate(manager)
                .execute(
                        status -> {
                            template.execute(
                                    "a",
                                    inner -> {
                                        events.add("action");
                                        return null;
                                    });
                            assertFalse(events.contains("unlock:a"));
                            events.add("outer");
                            return null;
                        });

        // 验证返回值、状态及依赖调用。
        assertEquals(Arrays.asList("lock:a", "action", "outer", "commit", "unlock:a"), events);
    }

    /**
     * 业务失败回滚，部分获取失败仅释放已取得的锁。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void rollsBackAndCleansPartialAcquisition() throws Exception {
        // 准备测试数据和依赖。
        List<String> events = new ArrayList<>();
        TestManager manager = new TestManager(events);
        LockTransactionTemplate template =
                new LockTransactionTemplate(locks(events, true), manager);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            template.execute(
                    "a",
                    status -> {
                        throw new IllegalArgumentException();
                    });
            fail("应保留业务异常");
        } catch (IllegalArgumentException expected) {
            assertEquals(Arrays.asList("lock:a", "rollback", "unlock:a"), events);
        }

        // 执行当前场景。
        events.clear();
        template = new LockTransactionTemplate(locks(events, false), manager);

        // 执行当前场景，并在结束后清理测试资源。
        try {
            template.execute(
                    Arrays.asList("a", "b"),
                    1,
                    TimeUnit.SECONDS,
                    IllegalStateException::new,
                    status -> {
                        fail("获取锁失败后不应执行业务");
                        return null;
                    });
            fail("应报告锁竞争失败");
        } catch (IllegalStateException expected) {
            assertEquals(Arrays.asList("lock:a", "lock:b", "unlock:a"), events);
        }
    }
    /**
     * 模拟两把锁并记录实际执行顺序。
     *
     * @param events 执行顺序记录
     * @param secondAvailable 第二把锁是否可用
     * @return 带执行顺序记录的测试 Redis 客户端
     * @throws Exception 当前操作无法完成时抛出
     */
    private RedissonClient locks(List<String> events, boolean secondAvailable) throws Exception {
        // 准备测试数据和依赖。
        RedissonClient client = mock(RedissonClient.class);

        // 执行当前场景。
        for (String name : Arrays.asList("a", "b")) {
            RLock lock = mock(RLock.class);
            when(client.getLock(name)).thenReturn(lock);
            when(lock.tryLock(1, -1, TimeUnit.SECONDS))
                    .thenAnswer(
                            call -> {
                                events.add("lock:" + name);
                                return ! name.equals("b") || secondAvailable;
                            });
            doAnswer(
                            call -> {
                                events.add("unlock:" + name);
                                return null;
                            })
                    .when(lock)
                    .unlock();
        }

        return client;
    }

    /**
     * 用真实 Spring 同步生命周期记录提交和回滚，覆盖 REQUIRED 参与行为。
     */
    private static class TestManager extends AbstractPlatformTransactionManager {

        private final List<String> events;
        private final ThreadLocal<Tx> current = new ThreadLocal<>();

        /**
         * 使用调用方提供的参数创建当前适配器或数据对象。
         *
         * @param events 执行顺序记录
         */
        TestManager(List<String> events) {
            // 执行当前场景。
            this.events = events;
        }

        /**
         * 获取当前线程事务，缺少时创建测试事务状态。
         *
         * @return 当前线程事务，尚未绑定时返回新的测试事务状态
         */
        protected Object doGetTransaction() {
            // 执行当前场景。
            return current.get() == null ? new Tx() : current.get();
        }

        /**
         * 判断测试事务是否已经处于活动状态。
         *
         * @param value 待处理的值
         * @return 满足上述条件时返回 true，否则返回 false
         */
        protected boolean isExistingTransaction(Object value) {
            // 执行当前场景。
            return ((Tx) value).active;
        }

        /**
         * 将测试事务绑定到当前线程并标记为活动状态。
         *
         * @param value 待处理的值
         * @param definition 事务定义
         */
        protected void doBegin(Object value, TransactionDefinition definition) {
            // 执行当前场景。
            ((Tx) value).active = true;
            current.set((Tx) value);
        }

        /**
         * 记录实际事务提交时机。
         *
         * @param status 事务完成状态
         */
        protected void doCommit(DefaultTransactionStatus status) {
            // 执行当前场景。
            events.add("commit");
        }

        /**
         * 记录实际事务回滚时机。
         *
         * @param status 事务完成状态
         */
        protected void doRollback(DefaultTransactionStatus status) {
            // 执行当前场景。
            events.add("rollback");
        }

        /**
         * 将当前事务标记为只能回滚。
         *
         * @param status 事务完成状态
         */
        protected void doSetRollbackOnly(DefaultTransactionStatus status) {
            // 执行当前场景。
            ((Tx) status.getTransaction()).rollbackOnly = true;
        }

        /**
         * 清理当前线程绑定的已完成测试事务。
         *
         * @param value 待处理的值
         */
        protected void doCleanupAfterCompletion(Object value) {
            // 执行当前场景。
            ((Tx) value).active = false;
            current.remove();
        }

    }

    /**
     * 记录活动及回滚标记的测试事务状态。
     */
    private static class Tx implements SmartTransactionObject {

        boolean active;
        boolean rollbackOnly;

        /**
         * 读取当前测试事务的全局回滚标记。
         *
         * @return 满足上述条件时返回 true，否则返回 false
         */
        public boolean isRollbackOnly() {
            // 执行当前场景。
            return rollbackOnly;
        }

        /**
         * 提供测试事务的无外部资源刷新回调。
         */
        public void flush() {}

    }

}
