package com.solo.framework.redis.util;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import org.redisson.api.*;
import org.redisson.client.protocol.ScoredEntry;

/**
 * redis 工具类。
 *
 * @author Lion Li
 * @version 3.1.0 新增
 */
@SuppressWarnings(value = {"unchecked", "rawtypes"})
public class RedisUtils {

    private final RedissonClient client;

    /**
     * 接收调用方管理的客户端与 Codec。
     *
     * @param client 应用管理的 Redis 客户端
     */
    public RedisUtils(RedissonClient client) {
        this.client = Objects.requireNonNull(client, "client");
    }

    /**
     * 通过 Redisson 公共限流 API 申请令牌，首次调用确定该键配置。
     *
     * @param key 限流键
     * @param rateType 全局或实例限流
     * @param rate 窗口令牌数
     * @param rateInterval 窗口秒数
     * @return 可用令牌数，申请失败返回 -1
     */
    public long rateLimiter(String key, RateType rateType, int rate, int rateInterval) {
        // 先检查速率和窗口，避免创建无效限流配置。
        if (rate <= 0 || rateInterval <= 0) {
            throw new IllegalArgumentException("限流速率和窗口必须大于零");
        }

        // 复用调用方客户端，以 Redisson 公共 API 完成令牌申请。
        RRateLimiter limiter = client.getRateLimiter(key);
        limiter.trySetRate(rateType, rate, rateInterval, RateIntervalUnit.SECONDS);
        return limiter.tryAcquire() ? limiter.availablePermits() : -1L;
    }

    /**
     * 获取客户端实例
     *
     * @return 应用提供的 Redis 客户端
     */
    public RedissonClient getClient() {
        return client;
    }

    /**
     * 发布通道消息
     *
     * @param <T> 数据类型
     * @param channelKey 通道key
     * @param msg 发送数据
     * @param consumer 自定义处理
     */
    public <T> void publish(String channelKey, T msg, Consumer<T> consumer) {
        // 先发布到指定通道，再执行该重载约定的本地回调。
        RTopic topic = client.getTopic(channelKey);
        topic.publish(msg);
        consumer.accept(msg);
    }

    /**
     * 发布消息到指定的频道
     *
     * @param <T> 数据类型
     * @param channelKey 通道key
     * @param msg 发送数据
     */
    public <T> void publish(String channelKey, T msg) {
        // 先发布到指定通道，再执行该重载约定的本地回调。
        RTopic topic = client.getTopic(channelKey);
        topic.publish(msg);
    }

    /**
     * 订阅通道接收消息
     *
     * @param <T> 数据类型
     * @param channelKey 通道key
     * @param clazz 消息类型
     * @param consumer 自定义处理
     */
    public <T> void subscribe(String channelKey, Class<T> clazz, Consumer<T> consumer) {
        RTopic topic = client.getTopic(channelKey);
        topic.addListener(clazz, (channel, msg) -> consumer.accept(msg));
    }

    /**
     * 缓存基本的对象，Integer、String、实体类等
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param value 缓存的值
     */
    public <T> void setCacheObject(final String key, final T value) {
        setCacheObject(key, value, false);
    }

    /**
     * 缓存基本的对象，保留当前对象 TTL 有效期
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param value 缓存的值
     * @param isSaveTtl 是否保留TTL有效期(例如: set之前ttl剩余90 set之后还是为90) 保留 TTL 使用 Redis 6.X 及以上的原生命令。
     */
    public <T> void setCacheObject(final String key, final T value, final boolean isSaveTtl) {
        RBucket<T> bucket = client.getBucket(key);

        if (isSaveTtl) {
            bucket.setAndKeepTTL(value);
        } else {
            bucket.set(value);
        }
    }

    /**
     * 缓存基本的对象，Integer、String、实体类等
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param value 缓存的值
     * @param duration 时间
     */
    public <T> void setCacheObject(final String key, final T value, final Duration duration) {
        client.<T>getBucket(key)
                .set(value, ttlMillis(duration), java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /**
     * 缓存基本对象，并按绝对时间戳过期
     *
     * @param <T> 数据类型
     * @param key 缓存键
     * @param value 缓存值
     * @param expireEpochSeconds 过期时间（秒级时间戳）
     */
    public <T> void setCacheObjectAt(
            final String key, final T value, final long expireEpochSeconds) {
        // 先检查绝对过期时间是否可表示为 Redis 毫秒时间戳。
        Instant expiry = Instant.ofEpochSecond(expireEpochSeconds);
        Math.multiplyExact(expireEpochSeconds, 1000L);

        // 将写入与过期操作放入同一个原子批次。
        RBatch batch =
                client.createBatch(
                        BatchOptions.defaults()
                                .executionMode(BatchOptions.ExecutionMode.IN_MEMORY_ATOMIC));
        RBucketAsync<T> bucket = batch.getBucket(key);
        bucket.setAsync(value);
        bucket.expireAsync(expiry);
        batch.execute();
    }

    /**
     * 如果不存在则设置 并返回 true 如果存在则返回 false
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param value 缓存的值
     * @param duration 有效期
     * @return set成功或失败
     */
    public <T> boolean setObjectIfAbsent(final String key, final T value, final Duration duration) {
        RBucket<T> bucket = client.getBucket(key);
        return bucket.setIfAbsent(value, Duration.ofMillis(ttlMillis(duration)));
    }

    /**
     * 如果存在则设置 并返回 true 如果不存在则返回 false
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param value 缓存的值
     * @param duration 过期时间，精度为毫秒
     * @return set成功或失败
     */
    public <T> boolean setObjectIfExists(final String key, final T value, final Duration duration) {
        RBucket<T> bucket = client.getBucket(key);
        return bucket.setIfExists(
                value, ttlMillis(duration), java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /**
     * 注册对象监听器 <p>key 监听器需开启 `notify-keyspace-events` 等 redis 相关配置
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param listener 监听器配置
     */
    public <T> void addObjectListener(final String key, final ObjectListener listener) {
        RBucket<T> result = client.getBucket(key);
        result.addListener(listener);
    }

    /**
     * 设置有效时间
     *
     * @param key Redis键
     * @param timeout 超时时间
     * @return true=设置成功；false=设置失败
     */
    public boolean expire(final String key, final long timeout) {
        return expire(key, Duration.ofSeconds(timeout));
    }

    /**
     * 设置有效时间
     *
     * @param key Redis键
     * @param duration 超时时间
     * @return true=设置成功；false=设置失败
     */
    public boolean expire(final String key, final Duration duration) {
        RBucket rBucket = client.getBucket(key);
        return rBucket.expire(duration);
    }

    /**
     * 获得缓存的基本对象。
     *
     * @param <T> 数据类型
     * @param key 缓存键值
     * @return 缓存值，不存在时为空
     */
    public <T> T getCacheObject(final String key) {
        RBucket<T> rBucket = client.getBucket(key);
        return rBucket.get();
    }

    /**
     * 获得key剩余存活时间（单位: 毫秒）
     *
     * @param <T> 数据类型
     * @param key 缓存键值
     * @return 剩余存活时间
     */
    public <T> long getTimeToLive(final String key) {
        RBucket<T> rBucket = client.getBucket(key);
        return rBucket.remainTimeToLive();
    }

    /**
     * 删除单个对象
     *
     * @param key 缓存的键值
     * @return 满足上述条件时返回 true，否则返回 false
     */
    public boolean deleteObject(final String key) {
        // 将各缓存键的删除加入同一客户端批次。
        return client.getBucket(key).delete();
    }

    /**
     * 删除集合对象
     *
     * @param collection 多个对象
     */
    public void deleteObject(final Collection collection) {
        // 将各缓存键的删除加入同一客户端批次。
        RBatch batch = client.createBatch();
        collection.forEach(
                t -> {
                    batch.getBucket(t.toString()).deleteAsync();
                });
        batch.execute();
    }

    /**
     * 检查缓存对象是否存在
     *
     * @param key 缓存的键值
     * @return 满足上述条件时返回 true，否则返回 false
     */
    public boolean isExistsObject(final String key) {
        return client.getBucket(key).isExists();
    }

    /**
     * 缓存List数据
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param dataList 待缓存的List数据
     * @return 新增至少一个元素时返回 true，否则返回 false
     */
    public <T> boolean setCacheList(final String key, final List<T> dataList) {
        RList<T> rList = client.getList(key);
        return rList.addAll(dataList);
    }

    /**
     * 追加缓存List数据
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param data 待缓存的数据
     * @return 新增至少一个元素时返回 true，否则返回 false
     */
    public <T> boolean addCacheList(final String key, final T data) {
        RList<T> rList = client.getList(key);
        return rList.add(data);
    }

    /**
     * 注册List监听器 <p>key 监听器需开启 `notify-keyspace-events` 等 redis 相关配置
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param listener 监听器配置
     */
    public <T> void addListListener(final String key, final ObjectListener listener) {
        RList<T> rList = client.getList(key);
        rList.addListener(listener);
    }

    /**
     * 获得缓存的list对象
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @return 缓存列表中的全部元素
     */
    public <T> List<T> getCacheList(final String key) {
        RList<T> rList = client.getList(key);
        return rList.readAll();
    }

    /**
     * 获得缓存的list对象(范围)
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param form 起始下标
     * @param to 截止下标
     * @return 指定索引范围内的列表元素
     */
    public <T> List<T> getCacheListRange(final String key, int form, int to) {
        RList<T> rList = client.getList(key);
        return rList.range(form, to);
    }

    /**
     * 缓存Set
     *
     * @param <T> 数据类型
     * @param key 缓存键值
     * @param dataSet 缓存的数据
     * @return 新增至少一个元素时返回 true，否则返回 false
     */
    public <T> boolean setCacheSet(final String key, final Set<T> dataSet) {
        RSet<T> rSet = client.getSet(key);
        return rSet.addAll(dataSet);
    }

    /**
     * 追加缓存Set数据
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param data 待缓存的数据
     * @return 新增至少一个元素时返回 true，否则返回 false
     */
    public <T> boolean addCacheSet(final String key, final T data) {
        RSet<T> rSet = client.getSet(key);
        return rSet.add(data);
    }

    /**
     * 注册Set监听器 <p>key 监听器需开启 `notify-keyspace-events` 等 redis 相关配置
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param listener 监听器配置
     */
    public <T> void addSetListener(final String key, final ObjectListener listener) {
        RSet<T> rSet = client.getSet(key);
        rSet.addListener(listener);
    }

    /**
     * 获得缓存的set
     *
     * @param <T> 数据类型
     * @param key 缓存的key
     * @return set对象
     */
    public <T> Set<T> getCacheSet(final String key) {
        RSet<T> rSet = client.getSet(key);
        return rSet.readAll();
    }

    /**
     * 缓存Map
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param dataMap 缓存的数据
     */
    public <T> void setCacheMap(final String key, final Map<String, T> dataMap) {
        if (dataMap != null) {
            RMap<String, T> rMap = client.getMap(key);
            rMap.putAll(dataMap);
        }
    }

    /**
     * 注册Map监听器 <p>key 监听器需开启 `notify-keyspace-events` 等 redis 相关配置
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @param listener 监听器配置
     */
    public <T> void addMapListener(final String key, final ObjectListener listener) {
        RMap<String, T> rMap = client.getMap(key);
        rMap.addListener(listener);
    }

    /**
     * 获得缓存的Map
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @return map对象
     */
    public <T> Map<String, T> getCacheMap(final String key) {
        RMap<String, T> rMap = client.getMap(key);
        return rMap.getAll(rMap.keySet());
    }

    /**
     * 获得缓存Map的key列表
     *
     * @param <T> 数据类型
     * @param key 缓存的键值
     * @return key列表
     */
    public <T> Set<String> getCacheMapKeySet(final String key) {
        RMap<String, T> rMap = client.getMap(key);
        return rMap.keySet();
    }

    /**
     * 往Hash中存入数据
     *
     * @param <T> 数据类型
     * @param key Redis键
     * @param hKey Hash键
     * @param value 值
     */
    public <T> void setCacheMapValue(final String key, final String hKey, final T value) {
        RMap<String, T> rMap = client.getMap(key);
        rMap.put(hKey, value);
    }

    /**
     * 获取Hash中的数据
     *
     * @param <T> 数据类型
     * @param key Redis键
     * @param hKey Hash键
     * @return Hash中的对象
     */
    public <T> T getCacheMapValue(final String key, final String hKey) {
        RMap<String, T> rMap = client.getMap(key);
        return rMap.get(hKey);
    }

    /**
     * 删除Hash中的数据
     *
     * @param <T> 数据类型
     * @param key Redis键
     * @param hKey Hash键
     * @return Hash中的对象
     */
    public <T> T delCacheMapValue(final String key, final String hKey) {
        RMap<String, T> rMap = client.getMap(key);
        return rMap.remove(hKey);
    }

    /**
     * 删除Hash中的数据
     *
     * @param <T> 数据类型
     * @param key Redis键
     * @param hKeys Hash键
     */
    public <T> void delMultiCacheMapValue(final String key, final Set<String> hKeys) {
        // 对选定 Map 字段创建批量删除操作。
        RBatch batch = client.createBatch();
        RMapAsync<String, T> rMap = batch.getMap(key);

        for (String hKey : hKeys) {
            rMap.removeAsync(hKey);
        }

        batch.execute();
    }

    /**
     * 获取多个Hash中的数据
     *
     * @param <K> 数据类型
     * @param <V> 数据类型
     * @param key Redis键
     * @param hKeys Hash键集合
     * @return Hash对象集合
     */
    public <K, V> Map<K, V> getMultiCacheMapValue(final String key, final Set<K> hKeys) {
        RMap<K, V> rMap = client.getMap(key);
        return rMap.getAll(hKeys);
    }

    /**
     * 设置原子值
     *
     * @param key Redis键
     * @param value 值
     */
    public void setAtomicValue(String key, long value) {
        RAtomicLong atomic = client.getAtomicLong(key);
        atomic.set(value);
    }

    /**
     * 获取原子值
     *
     * @param key Redis键
     * @return 当前值
     */
    public long getAtomicValue(String key) {
        RAtomicLong atomic = client.getAtomicLong(key);
        return atomic.get();
    }

    /**
     * 递增原子值
     *
     * @param key Redis键
     * @return 当前值
     */
    public long incrAtomicValue(String key) {
        RAtomicLong atomic = client.getAtomicLong(key);
        return atomic.incrementAndGet();
    }

    /**
     * 递减原子值
     *
     * @param key Redis键
     * @return 当前值
     */
    public long decrAtomicValue(String key) {
        RAtomicLong atomic = client.getAtomicLong(key);
        return atomic.decrementAndGet();
    }

    /**
     * 获得缓存的基本对象列表(全局匹配忽略租户 自行拼接租户id)
     *
     * @param pattern 字符串前缀
     * @return 对象列表
     */
    public Collection<String> keys(final String pattern) {
        // 通过扫描迭代收集键，带数量限制的重载在达到上限后停止。
        RKeys rKeys = client.getKeys();

        // 3.17.x 没有 KeysScanOptions
        Iterable<String> keysIterable = rKeys.getKeysByPattern(pattern);
        List<String> keyList = new ArrayList<>();
        keysIterable.forEach(keyList::add);
        return keyList;
    }

    /**
     * 通过扫描参数获取缓存的基本对象列表
     *
     * @param pattern 键匹配模式
     * @param limit 返回数量上限，非正值表示不限数量
     * @return 对象列表
     */
    public Collection<String> keys(final String pattern, final int limit) {
        // 通过扫描迭代收集键，带数量限制的重载在达到上限后停止。
        RKeys rKeys = client.getKeys();
        Iterable<String> keysIterable = rKeys.getKeysByPattern(pattern);
        List<String> keyList = new ArrayList<>();
        int count = 0;

        for (String key : keysIterable) {
            keyList.add(key);
            count++;
            if (limit > 0 && count >= limit) break;
        }

        return keyList;
    }

    /**
     * 删除缓存的基本对象列表(全局匹配忽略租户 自行拼接租户id)
     *
     * @param pattern 字符串前缀
     */
    public void deleteKeys(final String pattern) {
        client.getKeys().deleteByPattern(pattern);
    }

    /**
     * 检查redis中是否存在key
     *
     * @param key 键
     * @return 键存在时返回 true，否则返回 false
     */
    public Boolean hasKey(String key) {
        RKeys rKeys = client.getKeys();
        return rKeys.countExists(key) > 0;
    }

    /**
     * 批量删除 GEO 数据
     *
     * @param key Redis 的 GEO 键
     * @param members 要删除的成员名称列表
     */
    public void batchDeleteGeo(String key, List<String> members) {
        RGeo<Object> geo = client.getGeo(key);
        geo.removeAll(members);
    }

    /**
     * 新增ZSet元素,存在则刷新
     *
     * @param <T> 数据类型
     * @param key 数据键
     * @param score 有序集合分数
     * @param member 集合成员
     */
    public <T> void zSetAdd(String key, double score, T member) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        scoredSortedSet.add(score, member);
    }

    /**
     * 新增ZSet元素,存在则刷新
     *
     * @param <T> 数据类型
     * @param key 数据键
     * @param score 有序集合分数
     * @param member 集合成员
     */
    public <T> void zSetAddAsync(String key, double score, T member) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        scoredSortedSet.addAsync(score, member);
    }

    /**
     * 新增ZSet元素,存在则刷新
     *
     * @param <T> 数据类型
     * @param key 数据键
     * @param refreshExpire 过期时间，单位为秒，调用方须提供非空值
     */
    public <T> void zSetRefreshExpire(String key, Long refreshExpire) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        scoredSortedSet.expire(Duration.ofSeconds(refreshExpire));
    }

    /**
     * 获取 ZSet 中元素的总个数
     *
     * @param key 数据键
     * @return 有序集合成员数量
     */
    public long getZSetSize(String key) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.size();
    }

    /**
     * 读取指定 key 下所有 member, 按照 score 升序(默认)
     *
     * @param key 数据键
     * @param startIndex 起始索引，包含该位置
     * @param endIndex 结束索引，包含该位置
     * @return 按分数升序排列的指定成员范围
     */
    public Collection<Object> getZSetMembers(String key, int startIndex, int endIndex) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.valueRange(startIndex, endIndex);
    }

    /**
     * 取指定 key 下所有 member, 按照 score 降序
     *
     * @param key 数据键
     * @param startIndex 起始索引，包含该位置
     * @param endIndex 结束索引，包含该位置
     * @return 按分数降序排列的指定成员范围
     */
    public Collection<Object> getZSetMembersReversed(String key, int startIndex, int endIndex) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.valueRangeReversed(startIndex, endIndex);
    }

    /**
     * 读取 member和score, 按照 score 升序(默认)
     *
     * @param key 数据键
     * @param startIndex 起始索引，包含该位置
     * @param endIndex 结束索引，包含该位置
     * @return 按分数升序排列的成员及分数范围
     */
    public Collection<ScoredEntry<Object>> getZSetEntryRange(
            String key, int startIndex, int endIndex) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.entryRange(startIndex, endIndex);
    }

    /**
     * 读取 member和score, 按照 score 降序
     *
     * @param key 数据键
     * @param startIndex 起始索引，包含该位置
     * @param endIndex 结束索引，包含该位置
     * @return 按分数降序排列的成员及分数范围
     */
    public Collection<ScoredEntry<Object>> getZSetEntryRangeReversed(
            String key, int startIndex, int endIndex) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.entryRangeReversed(startIndex, endIndex);
    }

    /**
     * 读取指定 key 下 member 的 score 返回null 表示不存在
     *
     * @param key 数据键
     * @param member 集合成员
     * @return 指定成员分数，不存在时为空
     */
    public Double getZSetMemberScore(String key, Object member) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.getScore(member);
    }

    /**
     * 批量读取指定成员的分数，结果顺序与输入成员一致。
     *
     * @param key 数据键
     * @param memberList 集合成员列表
     * @return 各成员对应的分数，缺失成员的位置为空
     */
    public List<Double> getZSetMemberScores(String key, List<String> memberList) {
        RScoredSortedSet<String> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.getScore(memberList);
    }

    /**
     * 读取指定 key 下 member 的 rank 排名(升序情况) 返回null 表示不存在, 下标从0开始
     *
     * @param key 数据键
     * @param member 集合成员
     * @return 从零开始的升序排名，成员不存在时为空
     */
    public Integer getZSetMemberRank(String key, String member) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.rank(member);
    }

    /**
     * 同步删除 ZSet 中的指定成员
     *
     * @param key 数据键
     * @param member 集合成员
     */
    public void removeZSetMember(String key, Object member) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        scoredSortedSet.remove(member);
    }

    /**
     * 同步删除 ZSet 中的指定多个成员
     *
     * @param key 数据键
     * @param memberList 集合成员列表
     */
    public void removeZSetMember(String key, Collection<?> memberList) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        scoredSortedSet.removeAll(memberList);
    }

    /**
     * 异步删除指定 ZSet 中的指定 memberName 元素
     *
     * @param key 数据键
     * @param memberName 待删除的成员名称
     */
    public void removeZSetMemberAsync(String key, String memberName) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        scoredSortedSet.removeAsync(memberName);
    }

    /**
     * 异步批量删除指定 ZSet 中的指定 member 元素列表
     *
     * @param key 数据键
     * @param memberList 集合成员列表
     */
    public void removeZSetMemberAsync(String key, Collection<String> memberList) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        scoredSortedSet.removeAllAsync(memberList);
    }

    /**
     * 统计ZSet分数范围内元素总数. 区间包含分数本身 注意这里不能用 -1 代替最大值
     *
     * @param key 数据键
     * @param startScore 分数范围下限
     * @param endScore 分数范围上限
     * @return 分数闭区间内的成员数量
     */
    public int getZSetCountByScoresInclusive(String key, double startScore, double endScore) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.count(startScore, true, endScore, true);
    }

    /**
     * 返回ZSet分数范围内 member 列表. 区间包含分数本身. 注意这里不能用 -1 代替最大值
     *
     * @param key 数据键
     * @param startScore 分数范围下限
     * @param endScore 分数范围上限
     * @return 分数闭区间内的成员集合
     */
    public Collection<Object> getZSetMembersByScoresInclusive(
            String key, double startScore, double endScore) {
        RScoredSortedSet<Object> scoredSortedSet = client.getScoredSortedSet(key);
        return scoredSortedSet.valueRange(startScore, true, endScore, true);
    }
    /**
     * 将缓存有效期转换为 Redis 支持的正毫秒值。
     *
     * @param duration 有效期
     * @return 当前操作返回的数值结果
     */
    private long ttlMillis(Duration duration) {
        // 将有效期统一为 Redis 支持的毫秒精度。
        long millis = duration.toMillis();

        if (millis <= 0) {
            throw new IllegalArgumentException("缓存有效期至少为一毫秒");
        }

        return millis;
    }

}
