package com.solo.framework.redis.util;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.redisson.api.*;
import org.redisson.api.listener.MessageListener;

/**
 * 验证缓存、集合、消息、计数、扫描和有序集合的客户端契约。
 */
public class RedisFeaturesTest {

    /**
     * 对象及集合监听器传递到相应数据结构，零窗口在创建限流器前被拒绝。
     */
    @Test
    public void registersAllKeyListenersAndRejectsInvalidWindow() {
        RedissonClient client = mock(RedissonClient.class);
        RBucket<Object> bucket = mock(RBucket.class);
        RList<Object> list = mock(RList.class);
        RSet<Object> set = mock(RSet.class);
        RMap<Object, Object> map = mock(RMap.class);
        when(client.getBucket("key")).thenReturn(bucket);
        when(client.getList("key")).thenReturn(list);
        when(client.getSet("key")).thenReturn(set);
        when(client.getMap("key")).thenReturn(map);
        ObjectListener listener = mock(ObjectListener.class);
        RedisUtils redis = new RedisUtils(client);
        redis.addObjectListener("key", listener);
        redis.addListListener("key", listener);
        redis.addSetListener("key", listener);
        redis.addMapListener("key", listener);
        verify(bucket).addListener(listener);
        verify(list).addListener(listener);
        verify(set).addListener(listener);
        verify(map).addListener(listener);
        assertThrows(
                IllegalArgumentException.class,
                () -> redis.rateLimiter("key", RateType.OVERALL, 1, 0));
        verify(client, never()).getRateLimiter(anyString());
    }

    /**
     * 普通写入、保留 TTL、条件写入和删除使用对应的客户端命令。
     */
    @Test
    public void handlesObjectLifecycle() {
        // 配置对象存储及其返回状态。
        RedissonClient client = mock(RedissonClient.class);
        RBucket<Object> bucket = mock(RBucket.class);
        when(client.getBucket("key")).thenReturn(bucket);
        when(bucket.get()).thenReturn("value");
        when(bucket.delete()).thenReturn(true);
        when(bucket.isExists()).thenReturn(true);
        when(bucket.remainTimeToLive()).thenReturn(1000L);
        when(bucket.expire(Duration.ofSeconds(1))).thenReturn(true);
        when(bucket.setIfAbsent("value", Duration.ofSeconds(1))).thenReturn(true);
        RedisUtils redis = new RedisUtils(client);

        // 验证普通写入与保留 TTL 的分支。
        redis.setCacheObject("key", "value");
        redis.setCacheObject("key", "value", true);
        verify(bucket).set("value");
        verify(bucket).setAndKeepTTL("value");

        // 核对读取、过期、条件写入及删除的结果。
        assertEquals("value", redis.getCacheObject("key"));
        assertEquals(1000L, redis.getTimeToLive("key"));
        assertTrue(redis.isExistsObject("key"));
        assertTrue(redis.expire("key", 1));
        assertTrue(redis.setObjectIfAbsent("key", "value", Duration.ofSeconds(1)));
        assertTrue(redis.deleteObject("key"));
        assertSame(client, redis.getClient());
    }

    /**
     * 列表、集合和 Map 的批量及单成员操作保持原生返回语义。
     */
    @Test
    public void delegatesDataStructures() {
        // 准备三个互相独立的数据结构。
        RedissonClient client = mock(RedissonClient.class);
        RList<Object> list = mock(RList.class);
        RSet<Object> set = mock(RSet.class);
        RMap<Object, Object> map = mock(RMap.class);
        when(client.getList("list")).thenReturn(list);
        when(client.getSet("set")).thenReturn(set);
        when(client.getMap("map")).thenReturn(map);
        List<Object> values = Arrays.asList("a", "b");
        Set<Object> members = new LinkedHashSet<>(values);
        when(list.readAll()).thenReturn(values);
        when(list.range(0, 1)).thenReturn(values);
        when(set.readAll()).thenReturn(members);
        when(map.get("field")).thenReturn("value");
        RedisUtils redis = new RedisUtils(client);

        // 执行写入并核对读取值。
        redis.setCacheList("list", values);
        redis.addCacheList("list", "c");
        redis.setCacheSet("set", members);
        redis.addCacheSet("set", "c");
        redis.setCacheMap("map", Collections.singletonMap("field", "value"));
        redis.setCacheMapValue("map", "field", "value");
        assertEquals(values, redis.getCacheList("list"));
        assertEquals(values, redis.getCacheListRange("list", 0, 1));
        assertEquals(members, redis.getCacheSet("set"));
        assertEquals("value", redis.getCacheMapValue("map", "field"));

        // 验证写入和单字段删除的目标及参数。
        verify(list).addAll(values);
        verify(list).add("c");
        verify(set).addAll(members);
        verify(set).add("c");
        verify(map).putAll(Collections.singletonMap("field", "value"));
        redis.delCacheMapValue("map", "field");
        verify(map).remove("field");
    }

    /**
     * 发布订阅回调保留消息内容，限流成功和失败分支返回声明值。
     */
    @Test
    public void supportsMessagingAndRateLimits() {
        // 准备消息与限流客户端。
        RedissonClient client = mock(RedissonClient.class);
        RTopic topic = mock(RTopic.class);
        RRateLimiter limiter = mock(RRateLimiter.class);
        when(client.getTopic("channel")).thenReturn(topic);
        when(client.getRateLimiter("limit")).thenReturn(limiter);
        when(limiter.tryAcquire()).thenReturn(true, false);
        when(limiter.availablePermits()).thenReturn(2L);
        RedisUtils redis = new RedisUtils(client);
        AtomicReference<String> received = new AtomicReference<>();

        // 验证发布后的本地回调及订阅回调。
        redis.publish("channel", "value", received::set);
        assertEquals("value", received.get());
        redis.publish("channel", "other");
        redis.subscribe("channel", String.class, received::set);
        ArgumentCaptor<MessageListener> listener = ArgumentCaptor.forClass(MessageListener.class);
        verify(topic).addListener(eq(String.class), listener.capture());
        listener.getValue().onMessage("channel", "incoming");
        assertEquals("incoming", received.get());

        // 验证限流与非法窗口边界。
        assertEquals(2L, redis.rateLimiter("limit", RateType.OVERALL, 3, 1));
        assertEquals(-1L, redis.rateLimiter("limit", RateType.OVERALL, 3, 1));

        try {
            redis.rateLimiter("limit", RateType.OVERALL, 0, 1);
            fail("应拒绝非正速率");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    /**
     * 原子计数和按模式扫描保留结果及数量上限。
     */
    @Test
    public void handlesCountersAndScanLimits() {
        // 配置计数与扫描结果。
        RedissonClient client = mock(RedissonClient.class);
        RAtomicLong counter = mock(RAtomicLong.class);
        RKeys keys = mock(RKeys.class);
        when(client.getAtomicLong("count")).thenReturn(counter);
        when(counter.get()).thenReturn(5L);
        when(counter.incrementAndGet()).thenReturn(6L);
        when(counter.decrementAndGet()).thenReturn(4L);
        when(client.getKeys()).thenReturn(keys);
        when(keys.getKeysByPattern("pattern")).thenReturn(Arrays.asList("a", "b", "c"));
        when(keys.countExists("a")).thenReturn(1L);
        RedisUtils redis = new RedisUtils(client);

        // 验证计数结果及扫描截断。
        redis.setAtomicValue("count", 5);
        verify(counter).set(5);
        assertEquals(5L, redis.getAtomicValue("count"));
        assertEquals(6L, redis.incrAtomicValue("count"));
        assertEquals(4L, redis.decrAtomicValue("count"));
        assertEquals(3, redis.keys("pattern").size());
        assertEquals(2, redis.keys("pattern", 2).size());
        assertTrue(redis.hasKey("a"));
        redis.deleteKeys("pattern");
        verify(keys).deleteByPattern("pattern");
    }

}
