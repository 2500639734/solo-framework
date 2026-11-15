package com.solo.framework.lock;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 使用应用客户端和事务管理器的分布式锁与 REQUIRED 事务模板。
 */
@Slf4j
public class LockTransactionTemplate {

    private final RedissonClient client;
    private final PlatformTransactionManager transactionManager;
    private final long defaultWaitTime;
    private final TimeUnit defaultTimeUnit;

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param client 应用管理的 Redis 客户端
     * @param transactionManager 应用事务管理器
     */
    public LockTransactionTemplate(
            RedissonClient client, PlatformTransactionManager transactionManager) {
        this(client, transactionManager, 1, TimeUnit.SECONDS);
    }

    /**
     * 根据配置创建锁事务模板，单次调用可通过显式参数覆盖默认等待策略。
     *
     * @param client 应用管理的 Redis 客户端
     * @param transactionManager 应用事务管理器
     * @param waitTime 默认等待时间，必须大于等于零
     * @param timeUnit 默认等待时间单位
     */
    public LockTransactionTemplate(
            RedissonClient client,
            PlatformTransactionManager transactionManager,
            long waitTime,
            TimeUnit timeUnit) {
        // 零等待代表立即尝试，负值无法表达有效的默认等待策略。
        if (waitTime < 0) {
            throw new IllegalArgumentException("锁等待时间不能为负数");
        }

        // 保存默认等待策略，显式调用参数仍由各重载独立接收。
        this.defaultWaitTime = waitTime;
        this.defaultTimeUnit = Objects.requireNonNull(timeUnit, "timeUnit");

        // 复用应用管理的客户端和事务管理器，模板不接管其生命周期。
        this.client = Objects.requireNonNull(client, "client");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
    }

    /**
     * 按单个锁键执行事务，使用模板默认等待参数并由客户端看门狗续期。
     *
     * @param <T> 数据类型
     * @param key 数据键
     * @param action 待执行回调
     * @return 事务回调返回的业务结果
     */
    public <T> T execute(String key, TransactionCallback<T> action) {
        return execute(
                Collections.singletonList(key),
                defaultWaitTime,
                defaultTimeUnit,
                () -> new IllegalStateException("获取分布式锁失败"),
                action);
    }

    /**
     * 去重并按字典序获取多个锁，事务结束后逆序释放。
     *
     * @param <T> 结果类型
     * @param keys 锁键集合
     * @param waitTime 每把锁的最大等待时间
     * @param unit 等待时间单位
     * @param lockFailure 锁竞争失败时的异常工厂
     * @param action 事务回调
     * @return 事务回调结果
     */
    public <T> T execute(
            Collection<String> keys,
            long waitTime,
            TimeUnit unit,
            Supplier<? extends RuntimeException> lockFailure,
            TransactionCallback<T> action) {
        List<RLock> locks =
                keys.stream().distinct().sorted().map(client::getLock).collect(Collectors.toList());
        List<RLock> acquired = new ArrayList<>();
        boolean deferred = false;

        try {
            // 所有入口按相同顺序加锁，部分失败时只释放已经取得的锁。
            for (RLock lock : locks) {
                if (! lock.tryLock(waitTime, -1, unit)) {
                    throw lockFailure.get();
                }
                acquired.add(lock);
            }

            // 参与外层事务时，模板返回之后仍需持锁直至真正提交或回滚。
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                TransactionSynchronizationManager.registerSynchronization(
                        new TransactionSynchronization() {

                            /**
                             * 真实事务结束后逆序释放本次持有的锁。
                             *
                             * @param status 事务完成状态
                             */
                            @Override
                            public void afterCompletion(int status) {
                                release(acquired);
                            }

                        });
                deferred = true;
            }
            return new TransactionTemplate(transactionManager).execute(action);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待分布式锁被中断", e);
        } finally {
            if (! deferred) {
                release(acquired);
            }
        }
    }

    /**
     * 逐个释放锁，保证单个解锁失败后仍会处理其他已取得的锁。
     *
     * @param locks 本次已取得的锁集合
     */
    private void release(List<RLock> locks) {
        for (int i = locks.size() - 1; i >= 0; i--) {
            try {
                locks.get(i).unlock();
            } catch (RuntimeException e) {
                log.error("事务结束后释放分布式锁失败, exceptionType={}", e.getClass().getName());
            }
        }
    }

}
