package com.solo.framework.redis.integration;

import static org.junit.Assert.*;

import com.solo.framework.redis.util.RedisUtils;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.*;
import org.redisson.Redisson;
import org.redisson.api.*;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;

/**
 * 使用本地 Redis 验证缓存原子写入、数据结构、消息、限流及多客户端行为。
 */
public class RedisIntegrationTest {

    private static RedissonClient first;
    private static RedissonClient second;
    private static RedisUtils redis;
    private static String run;

    /**
     * 创建两个独立连接客户端，所有测试键使用本次随机标识。
     */
    @BeforeClass
    public static void connect() {
        Assume.assumeTrue(Boolean.getBoolean("solo.it.enabled"));
        run = UUID.randomUUID().toString().replace("-", "");
        first = client();
        second = client();
        redis = new RedisUtils(first);
    }

    /**
     * 仅删除本次随机标识下的键，并关闭测试客户端。
     */
    @AfterClass
    public static void cleanup() {
        if (first != null) {
            for (String key : first.getKeys().getKeysByPattern("*" + run + "*")) {
                first.getKeys().delete(key);
            }
        }
        if (second != null) {
            second.shutdown();
        }
        if (first != null) {
            first.shutdown();
        }
    }

    /**
     * 真实 Redis 条件写入、保留 TTL 和绝对过期使用声明语义。
     */
    @Test
    public void preservesAtomicExpiryAndConditionalWrites() {
        String key = key("ttl");
        redis.setCacheObject(key, "first", Duration.ofSeconds(20));
        assertTrue(redis.getTimeToLive(key) > 0);
        assertFalse(redis.setObjectIfAbsent(key, "wrong", Duration.ofSeconds(20)));
        assertTrue(redis.setObjectIfExists(key, "second", Duration.ofSeconds(20)));
        redis.setCacheObject(key, "third", true);
        assertEquals("third", second.getBucket(key).get());
        assertTrue(redis.getTimeToLive(key) > 0);
        assertFalse(redis.setObjectIfExists(key("missing"), "value", Duration.ofSeconds(20)));

        // 绝对过期时间写入与值在同一原子批次生效。
        redis.setCacheObjectAt(key, "absolute", Instant.now().plusSeconds(20).getEpochSecond());
        assertEquals("absolute", redis.getCacheObject(key));
        assertTrue(redis.getTimeToLive(key) > 0);
        redis.setCacheObjectAt(key, "expired", Instant.now().minusSeconds(1).getEpochSecond());
        assertNull(redis.getCacheObject(key));
    }

    /**
     * 列表、集合、Map 和有序集合能够实际写入、读取和批量删除。
     */
    @Test
    public void operatesOnRealCollectionsAndCounters() {
        redis.setCacheList(key("list"), Arrays.asList("a", "b"));
        redis.addCacheList(key("list"), "c");
        assertEquals(Arrays.asList("a", "b", "c"), redis.getCacheList(key("list")));
        assertEquals(Arrays.asList("a", "b"), redis.getCacheListRange(key("list"), 0, 1));
        redis.setCacheSet(key("set"), new HashSet<>(Arrays.asList("a", "b")));
        assertFalse(redis.addCacheSet(key("set"), "a"));
        assertEquals(2, redis.getCacheSet(key("set")).size());
        redis.setCacheMap(key("map"), Collections.singletonMap("a", "one"));
        redis.setCacheMapValue(key("map"), "b", "two");
        assertEquals("one", redis.getCacheMapValue(key("map"), "a"));
        redis.delMultiCacheMapValue(key("map"), new HashSet<>(Arrays.asList("a", "b")));
        assertTrue(redis.getCacheMap(key("map")).isEmpty());

        // 验证此前容易误用单成员重载的批量分数和删除方法。
        redis.zSetAdd(key("sorted"), 1, "a");
        redis.zSetAdd(key("sorted"), 2, "b");
        assertEquals(
                Arrays.asList(1D, 2D),
                redis.getZSetMemberScores(key("sorted"), Arrays.asList("a", "b")));
        redis.removeZSetMember(key("sorted"), Arrays.asList("a", "b"));
        assertEquals(0, redis.getZSetSize(key("sorted")));
        first.getGeo(key("geo")).add(1, 1, "a");
        first.getGeo(key("geo")).add(2, 2, "b");
        redis.batchDeleteGeo(key("geo"), Arrays.asList("a", "b"));
        assertEquals(0, first.getGeo(key("geo")).size());
        redis.setAtomicValue(key("count"), 1);
        assertEquals(2, redis.incrAtomicValue(key("count")));
        assertEquals(1, redis.decrAtomicValue(key("count")));
        assertFalse(redis.keys("*" + run + "*", 2).isEmpty());
    }

    /**
     * 对象删除、Map 多字段读取、有序集合范围、排名和异步操作经真实 Redis 验证。
     *
     * @throws Exception 等待异步命令完成失败时抛出
     */
    @Test
    public void operatesOnRemainingCacheAndSortedSetEntries() throws Exception {
        redis.setCacheObject(key("plain"), "value");
        assertTrue(redis.hasKey(key("plain")));
        assertTrue(redis.isExistsObject(key("plain")));
        assertTrue(redis.expire(key("plain"), 30));
        assertTrue(redis.expire(key("plain"), Duration.ofSeconds(30)));
        assertTrue(redis.deleteObject(key("plain")));
        assertFalse(redis.hasKey(key("plain")));
        assertSame(first, redis.getClient());
        redis.setCacheObject(key("batch1"), "one");
        redis.setCacheObject(key("batch2"), "two");
        redis.deleteObject(Arrays.asList(key("batch1"), key("batch2")));
        assertFalse(redis.isExistsObject(key("batch1")));
        redis.setCacheObject(key("delete-pattern"), "value");
        redis.deleteKeys(key("delete-pattern"));
        assertTrue(redis.keys(key("delete-pattern")).isEmpty());
        redis.setCacheMap(key("map-extra"), Collections.singletonMap("a", "one"));
        assertEquals(Collections.singleton("a"), redis.getCacheMapKeySet(key("map-extra")));
        assertEquals(
                Collections.singletonMap("a", "one"),
                redis.getMultiCacheMapValue(key("map-extra"), Collections.singleton("a")));
        assertEquals("one", redis.delCacheMapValue(key("map-extra"), "a"));
        redis.setCacheMap(key("map-null"), null);
        redis.setAtomicValue(key("atomic"), 8);
        assertEquals(8, redis.getAtomicValue(key("atomic")));

        // 异步接口后使用同一连接完成屏障，等待写入状态可见。
        String sorted = key("ranges");
        redis.zSetAddAsync(sorted, 1, "a");
        awaitSize(sorted, 1);
        redis.zSetAdd(sorted, 2, "b");
        redis.zSetRefreshExpire(sorted, 30L);
        assertEquals(Arrays.asList("a", "b"), new ArrayList<>(redis.getZSetMembers(sorted, 0, -1)));
        assertEquals(
                Arrays.asList("b", "a"),
                new ArrayList<>(redis.getZSetMembersReversed(sorted, 0, -1)));
        assertEquals("a", redis.getZSetEntryRange(sorted, 0, -1).iterator().next().getValue());
        assertEquals(
                "b", redis.getZSetEntryRangeReversed(sorted, 0, -1).iterator().next().getValue());
        assertEquals(Double.valueOf(1), redis.getZSetMemberScore(sorted, "a"));
        assertEquals(Integer.valueOf(0), redis.getZSetMemberRank(sorted, "a"));
        assertEquals(2, redis.getZSetCountByScoresInclusive(sorted, 1, 2));
        assertEquals(
                Arrays.asList("a", "b"),
                new ArrayList<>(redis.getZSetMembersByScoresInclusive(sorted, 1, 2)));
        redis.removeZSetMemberAsync(sorted, "a");
        awaitSize(sorted, 1);
        redis.removeZSetMemberAsync(sorted, Collections.singletonList("b"));
        awaitSize(sorted, 0);
        redis.zSetAdd(sorted, 1, "single");
        redis.removeZSetMember(sorted, (Object) "single");
        assertEquals(0, redis.getZSetSize(sorted));
        assertTrue(redis.keys("*" + run + "*", 0).size() >= 1);
    }

    /**
     * 在有界时间内等待异步集合操作完成。
     *
     * @param sorted 集合键
     * @param size 预期成员数量
     * @throws InterruptedException 等待被中断时抛出
     */
    private void awaitSize(String sorted, int size) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (redis.getZSetSize(sorted) != size && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertEquals(size, redis.getZSetSize(sorted));
    }

    /**
     * 两个客户端共享全局限流状态，消息订阅实际收到发布结果。
     *
     * @throws Exception 等待消息失败时抛出
     */
    @Test
    public void sharesRateLimitsAndDeliversMessages() throws Exception {
        assertTrue(redis.rateLimiter(key("rate"), RateType.OVERALL, 1, 60) >= 0);
        assertEquals(-1, new RedisUtils(second).rateLimiter(key("rate"), RateType.OVERALL, 1, 60));
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<String> value = new AtomicReference<>();
        redis.subscribe(
                key("topic"),
                String.class,
                message -> {
                    value.set(message);
                    received.countDown();
                });
        try {
            second.getTopic(key("topic")).publish("message");
            assertTrue(received.await(5, TimeUnit.SECONDS));
            assertEquals("message", value.get());
        } finally {
            first.getTopic(key("topic")).removeAllListeners();
        }
    }

    /**
     * 创建使用本机端口的独立客户端。
     *
     * @return 测试客户端
     */
    private static RedissonClient client() {
        Config config = new Config();
        config.setCodec(StringCodec.INSTANCE);
        config.setThreads(2);
        config.setNettyThreads(2);
        config.useSingleServer()
                .setAddress("redis://127.0.0.1:6379")
                .setConnectionMinimumIdleSize(1)
                .setConnectionPoolSize(4)
                .setSubscriptionConnectionMinimumIdleSize(1)
                .setSubscriptionConnectionPoolSize(2);
        String password = System.getenv("SOLO_IT_REDIS_PASSWORD");
        if (password != null && ! password.isEmpty()) {
            config.useSingleServer().setPassword(password);
        }
        return Redisson.create(config);
    }

    /**
     * 为测试功能创建独立键。
     *
     * @param suffix 功能名称
     * @return 当前测试专用键
     */
    private static String key(String suffix) {
        return "solo:it:" + run + ":" + suffix;
    }

}
