package com.solo.framework.lock.integration;

import static org.junit.Assert.*;

import com.solo.framework.lock.LockTransactionTemplate;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.*;
import org.redisson.Redisson;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 使用两个真实 Redis 客户端及 MySQL 事务验证锁与数据库提交边界。
 */
public class LockMySqlRedisIntegrationTest {

    private static final String SERVER = "jdbc:mysql://127.0.0.1:3306/";
    private static final String OPTIONS =
            "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&connectTimeout=20000&socketTimeout=20000";
    private static String database;
    private static String username;
    private static String password;
    private static String key;
    private static RedissonClient first;
    private static RedissonClient second;
    private static JdbcTemplate jdbc;
    private static DataSourceTransactionManager manager;
    private static LockTransactionTemplate locks;

    /**
     * 创建独立测试库、专用锁键和两个应用客户端。
     *
     * @throws Exception 本地服务连接或建表失败时抛出
     */
    @BeforeClass
    public static void prepare() throws Exception {
        Assume.assumeTrue(Boolean.getBoolean("solo.it.enabled"));
        username = System.getenv().getOrDefault("SOLO_IT_MYSQL_USER", "root");
        password = System.getenv().getOrDefault("SOLO_IT_MYSQL_PASSWORD", "");
        String run = UUID.randomUUID().toString().replace("-", "");
        key = "solo:it:lock:" + run;
        String name = "solo_framework_it_" + run;
        try (Connection connection =
                        DriverManager.getConnection(SERVER + OPTIONS, username, password);
                Statement sql = connection.createStatement()) {
            sql.execute("CREATE DATABASE `" + name + "`");
            database = name;
        }

        // 表只保留一个计数值，便于检查提交、回滚及并发丢失更新。
        DriverManagerDataSource source =
                new DriverManagerDataSource(SERVER + database + OPTIONS, username, password);
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE it_counter (id INT PRIMARY KEY, amount INT NOT NULL)");
        jdbc.update("INSERT INTO it_counter VALUES (1, 0)");
        manager = new DataSourceTransactionManager(source);
        first = client();
        second = client();
        locks = new LockTransactionTemplate(first, manager, 60, TimeUnit.SECONDS);
    }

    /**
     * 关闭客户端并删除本测试库，不访问其他库或缓存键。
     *
     * @throws Exception 清理测试库失败时抛出
     */
    @AfterClass
    public static void cleanup() throws Exception {
        if (second != null) {
            second.shutdown();
        }
        if (first != null) {
            first.getKeys().delete(key, key + ":a", key + ":b");
            first.shutdown();
        }
        if (database != null) {
            try (Connection connection =
                            DriverManager.getConnection(SERVER + OPTIONS, username, password);
                    Statement sql = connection.createStatement()) {
                sql.execute("DROP DATABASE `" + database + "`");
            }
        }
    }

    /**
     * 每个场景从相同的已提交计数开始。
     */
    @Before
    public void reset() {
        jdbc.update("UPDATE it_counter SET amount=0 WHERE id=1");
    }

    /**
     * 回调返回后，另一客户端取得锁时能够读取已提交数据。
     *
     * @throws Exception 获取竞争锁失败时抛出
     */
    @Test
    public void commitsBeforeAnotherClientCanEnter() throws Exception {
        Integer result =
                locks.execute(
                        key,
                        status -> {
                            jdbc.update("UPDATE it_counter SET amount=7 WHERE id=1");
                            assertTrue(first.getLock(key).isHeldByCurrentThread());
                            return 7;
                        });
        assertEquals(Integer.valueOf(7), result);
        RLock competing = second.getLock(key);
        assertTrue(competing.tryLock(1, TimeUnit.SECONDS));
        try {
            assertEquals(
                    Integer.valueOf(7),
                    jdbc.queryForObject("SELECT amount FROM it_counter WHERE id=1", Integer.class));
        } finally {
            competing.unlock();
        }
    }

    /**
     * 内层参与外层事务时持续持锁，外层回滚后才释放且数据恢复。
     */
    @Test
    public void retainsLocksUntilOuterRollback() {
        new TransactionTemplate(manager)
                .execute(
                        status -> {
                            locks.execute(
                                    key,
                                    inner -> {
                                        jdbc.update("UPDATE it_counter SET amount=9 WHERE id=1");
                                        return null;
                                    });
                            assertTrue(first.getLock(key).isHeldByCurrentThread());
                            status.setRollbackOnly();
                            return null;
                        });
        assertFalse(first.getLock(key).isLocked());
        assertEquals(
                Integer.valueOf(0),
                jdbc.queryForObject("SELECT amount FROM it_counter WHERE id=1", Integer.class));
    }

    /**
     * 业务异常回滚真实写入，第二把锁竞争失败时释放已取得的第一把锁。
     */
    @Test
    public void rollsBackAndReleasesPartialAcquisition() {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        locks.execute(
                                key,
                                status -> {
                                    jdbc.update("UPDATE it_counter SET amount=9 WHERE id=1");
                                    throw new IllegalArgumentException("测试回滚");
                                }));
        assertEquals(
                Integer.valueOf(0),
                jdbc.queryForObject("SELECT amount FROM it_counter WHERE id=1", Integer.class));
        assertFalse(first.getLock(key).isLocked());

        // 两客户端的锁所有者独立，即使调用来自同一测试线程也会发生真实竞争。
        RLock occupied = second.getLock(key + ":b");
        occupied.lock();
        try {
            assertThrows(
                    IllegalStateException.class,
                    () ->
                            locks.execute(
                                    Arrays.asList(key + ":b", key + ":a"),
                                    0,
                                    TimeUnit.SECONDS,
                                    IllegalStateException::new,
                                    status -> {
                                        fail("锁竞争失败后不能进入事务");
                                        return null;
                                    }));
            assertFalse(first.getLock(key + ":a").isLocked());
            assertTrue(occupied.isHeldByCurrentThread());
        } finally {
            occupied.unlock();
        }
    }

    /**
     * 两客户端交替执行读改写，所有事务均完成且最终计数准确。
     *
     * @throws Exception 并发任务超时或执行失败时抛出
     */
    @Test
    public void serializesConcurrentReadModifyWrite() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> tasks = new ArrayList<>();
        LockTransactionTemplate other =
                new LockTransactionTemplate(second, manager, 60, TimeUnit.SECONDS);
        try {
            for (int i = 0; i < 6; i++) {
                LockTransactionTemplate template = i % 2 == 0 ? locks : other;
                tasks.add(
                        pool.submit(
                                () -> {
                                    start.await();
                                    return template.execute(
                                            key,
                                            status -> {
                                                Integer amount =
                                                        jdbc.queryForObject(
                                                                "SELECT amount FROM it_counter WHERE id=1",
                                                                Integer.class);
                                                jdbc.update(
                                                        "UPDATE it_counter SET amount=? WHERE id=1",
                                                        amount + 1);
                                                return null;
                                            });
                                }));
            }
            start.countDown();
            for (Future<?> task : tasks) {
                task.get(120, TimeUnit.SECONDS);
            }
            assertEquals(
                    Integer.valueOf(6),
                    jdbc.queryForObject("SELECT amount FROM it_counter WHERE id=1", Integer.class));
            assertFalse(first.getLock(key).isLocked());
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    /**
     * 创建线程数受限的本地客户端。
     *
     * @return 本测试负责关闭的客户端
     */
    private static RedissonClient client() {
        Config config = new Config();
        config.setThreads(2);
        config.setNettyThreads(2);
        config.useSingleServer()
                .setAddress("redis://127.0.0.1:6379")
                .setConnectionMinimumIdleSize(1)
                .setConnectionPoolSize(4)
                .setSubscriptionConnectionMinimumIdleSize(1)
                .setSubscriptionConnectionPoolSize(2);
        String secret = System.getenv("SOLO_IT_REDIS_PASSWORD");
        if (secret != null && ! secret.isEmpty()) {
            config.useSingleServer().setPassword(secret);
        }
        return Redisson.create(config);
    }

}
