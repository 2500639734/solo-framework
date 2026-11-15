package com.solo.framework.redis.util;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.redisson.api.*;

/**
 * 验证原子缓存写入、TTL 边界及集合批量操作。
 */
public class RedisUtilsTest {

    /**
     * 以单条命令写入 TTL，条件覆盖使用存在判断。
     */
    @Test
    public void writesAtomicTtlAndUpdatesExistingOnly() {
        // 准备测试数据和依赖。
        RedissonClient client = mock(RedissonClient.class);
        RBucket<Object> bucket = mock(RBucket.class);

        // 执行当前场景。
        when(client.getBucket("key")).thenReturn(bucket);

        // 准备测试数据和依赖。
        RedisUtils redis = new RedisUtils(client);

        // 执行当前场景。
        redis.setCacheObject("key", "value", Duration.ofMillis(1500));

        // 验证返回值、状态及依赖调用。
        verify(bucket).set("value", 1500, TimeUnit.MILLISECONDS);

        // 执行当前场景。
        redis.setObjectIfExists("key", "value", Duration.ofMillis(1500));

        // 验证返回值、状态及依赖调用。
        verify(bucket).setIfExists("value", 1500, TimeUnit.MILLISECONDS);
        verify(bucket, never()).trySet(any(), anyLong(), any());

        // 执行当前场景，并在结束后清理测试资源。
        try {
            redis.setCacheObject("key", "value", Duration.ofNanos(1));
            fail("应拒绝不足一毫秒的 TTL");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    /**
     * 绝对过期设置以原子批次提交，多成员 API 选择正确的集合重载。
     */
    @Test
    public void usesAtomicAbsoluteExpiryAndBulkOperations() {
        // 准备测试数据和依赖。
        RedissonClient client = mock(RedissonClient.class);
        RBatch batch = mock(RBatch.class);
        RBucketAsync<Object> bucket = mock(RBucketAsync.class);

        // 执行当前场景。
        when(client.createBatch(any(BatchOptions.class)))
                .thenAnswer(
                        call -> {
                            assertEquals(
                                    BatchOptions.ExecutionMode.IN_MEMORY_ATOMIC,
                                    ((BatchOptions) call.getArgument(0)).getExecutionMode());
                            return batch;
                        });
        when(batch.getBucket("key")).thenReturn(bucket);

        // 准备测试数据和依赖。
        RedisUtils redis = new RedisUtils(client);

        // 执行当前场景。
        redis.setCacheObjectAt("key", "value", 1);

        // 验证返回值、状态及依赖调用。
        verify(bucket).setAsync("value");
        verify(bucket).expireAsync(Instant.ofEpochSecond(1));
        verify(batch).execute();

        // 准备测试数据和依赖。
        RScoredSortedSet<String> set = mock(RScoredSortedSet.class);

        // 执行当前场景。
        when(client.<String>getScoredSortedSet("set")).thenReturn(set);
        when(set.isExists()).thenReturn(true);

        // 准备测试数据和依赖。
        List<String> members = Arrays.asList("a", "b");

        // 执行当前场景。
        redis.removeZSetMember("set", members);

        // 验证返回值、状态及依赖调用。
        verify(set).removeAll(members);

        // 执行当前场景。
        redis.getZSetMemberScores("set", members);

        // 验证返回值、状态及依赖调用。
        verify(set).getScore(members);

        // 准备测试数据和依赖。
        RGeo<Object> geo = mock(RGeo.class);

        // 执行当前场景。
        when(client.getGeo("geo")).thenReturn(geo);
        redis.batchDeleteGeo("geo", members);

        // 验证返回值、状态及依赖调用。
        verify(geo).removeAll(members);
    }

}
