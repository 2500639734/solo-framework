package com.solo.framework.mts.integration;

import static org.junit.Assert.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.core.*;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.mts.configuration.SoloFrameworkMybatisPlusAutoConfiguration;
import com.solo.framework.mts.entity.BaseEntity;
import com.solo.framework.mts.handler.DefaultMetaObjectHandler;
import com.solo.framework.mts.interceptor.SqlLogExecutorPlugin;
import com.solo.framework.mts.properties.SoloFrameworkMtsProperties;
import java.sql.*;
import java.util.*;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.*;
import org.slf4j.LoggerFactory;

/**
 * 在独立 MySQL 测试库验证实际 MyBatis-Plus、填充、分页、乐观锁和 SQL 日志链。
 */
public class MySqlIntegrationTest {

    private static final String SERVER = "jdbc:mysql://127.0.0.1:3306/";
    private static final String OPTIONS =
            "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai";
    private static String database;
    private static String username;
    private static String password;
    private static SqlSessionFactory factory;
    private LoginUser<?> previous;

    /**
     * 创建本次独占测试库，实际构建框架插件链。
     *
     * @throws Exception 数据源或建库失败时抛出
     */
    @BeforeClass
    public static void prepareDatabase() throws Exception {
        Assume.assumeTrue(Boolean.getBoolean("solo.it.enabled"));
        username = System.getenv().getOrDefault("SOLO_IT_MYSQL_USER", "root");
        password = System.getenv().getOrDefault("SOLO_IT_MYSQL_PASSWORD", "");
        String name = "solo_framework_it_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection =
                        DriverManager.getConnection(SERVER + OPTIONS, username, password);
                Statement sql = connection.createStatement()) {
            sql.execute("CREATE DATABASE `" + name + "` CHARACTER SET utf8mb4");
            database = name;
        }
        try (Connection connection = connection();
                Statement sql = connection.createStatement()) {
            sql.execute(
                    "CREATE TABLE it_item (id BIGINT PRIMARY KEY AUTO_INCREMENT, name VARCHAR(120), creator_code VARCHAR(64), creator_name VARCHAR(64), created_at DATETIME(3), modifier_code VARCHAR(64), modifier_name VARCHAR(64), last_modified_at DATETIME(3), deleted INT DEFAULT 0, remark VARCHAR(255), version INT DEFAULT 1)");
        }
        // 使用与自动装配相同的日志、分页和兜底链，连接由真实 JDBC 提供。
        MybatisConfiguration configuration = new MybatisConfiguration();
        SoloFrameworkMtsProperties properties = new SoloFrameworkMtsProperties();
        properties.getSqlExecutionLog().setEnabled(true);
        properties.getSqlSecurity().setEnabled(true);
        properties.getSqlSecurity().setMaxLimit(3);
        SoloFrameworkMybatisPlusAutoConfiguration auto =
                new SoloFrameworkMybatisPlusAutoConfiguration();
        auto.configurationCustomizer(properties).customize(configuration);
        configuration.setEnvironment(
                new Environment(
                        "local-integration",
                        new JdbcTransactionFactory(),
                        new UnpooledDataSource(
                                "com.mysql.cj.jdbc.Driver",
                                SERVER + database + OPTIONS,
                                username,
                                password)));
        GlobalConfig global = auto.globalConfig(properties);
        global.setMetaObjectHandler(new DefaultMetaObjectHandler());
        GlobalConfigUtils.setGlobalConfig(configuration, global);
        configuration.addInterceptor(auto.sqlLogExecutorPlugin(properties));
        configuration.addInterceptor(auto.mybatisPlusInterceptor(properties));
        configuration.addMapper(ItemMapper.class);
        factory = new MybatisSqlSessionFactoryBuilder().build(configuration);
    }

    /**
     * 仅清理本测试创建的独立库。
     *
     * @throws Exception 清理失败时抛出
     */
    @AfterClass
    public static void dropDatabase() throws Exception {
        if (database != null) {
            try (Connection connection =
                            DriverManager.getConnection(SERVER + OPTIONS, username, password);
                    Statement sql = connection.createStatement()) {
                sql.execute("DROP DATABASE `" + database + "`");
            }
        }
    }

    /**
     * 每个场景从空表开始，并保存当前线程用户。
     *
     * @throws Exception 清理失败时抛出
     */
    @Before
    public void resetRows() throws Exception {
        previous = SoloFrameworkUserContextHolder.getUser();
        try (Connection connection = connection();
                Statement sql = connection.createStatement()) {
            sql.executeUpdate("DELETE FROM it_item");
        }
    }

    /**
     * 恢复线程用户，避免测试类之间串用。
     */
    @After
    public void restoreUser() {
        SoloFrameworkUserContextHolder.setUser(previous);
    }

    /**
     * 创建、更新、乐观锁冲突及逻辑删除均经真实 Mapper 执行。
     */
    @Test
    public void fillsAuditFieldsAndEnforcesVersionAndDeletion() {
        setUser("creator");
        try (SqlSession session = factory.openSession(true)) {
            ItemMapper mapper = session.getMapper(ItemMapper.class);
            Item item = new Item();
            item.setName("中文 item");
            assertEquals(1, mapper.insert(item));
            assertNotNull(item.getId());
            Item loaded = mapper.selectById(item.getId());
            Item stale = mapper.selectById(item.getId());
            assertEquals("creator", loaded.getCreatorCode());
            assertNotNull(loaded.getCreatedAt());
            assertEquals(Integer.valueOf(1), loaded.getVersion());

            // 从库中加载的旧审计值应在更新时被当前用户替换。
            setUser("modifier");
            loaded.setName("changed");
            assertEquals(1, mapper.updateById(loaded));
            Item changed = mapper.selectById(item.getId());
            assertEquals("modifier", changed.getModifierCode());
            assertEquals(Integer.valueOf(2), changed.getVersion());
            stale.setName("stale");
            assertEquals(0, mapper.updateById(stale));
            assertEquals("changed", mapper.selectById(item.getId()).getName());
            assertEquals(1, mapper.deleteById(item.getId()));
            assertNull(mapper.selectById(item.getId()));
        }
    }

    /**
     * 分页总数、显式分页与普通查询兜底在真实数据库中保持各自语义。
     */
    @Test
    public void preservesPaginationTotalsAndCapsUnpagedResults() {
        try (SqlSession session = factory.openSession(true)) {
            ItemMapper mapper = session.getMapper(ItemMapper.class);
            for (int i = 0; i < 8; i++) {
                Item item = new Item();
                item.setName("item-" + i);
                mapper.insert(item);
            }
            assertEquals(Long.valueOf(8), mapper.selectCount(null));
            assertEquals(3, mapper.selectList(new QueryWrapper<Item>().orderByAsc("id")).size());
            Page<Item> page =
                    mapper.selectPage(new Page<>(2, 2), new QueryWrapper<Item>().orderByAsc("id"));
            assertEquals(8, page.getTotal());
            assertEquals(2, page.getRecords().size());
            assertEquals("item-2", page.getRecords().get(0).getName());
        }
    }

    /**
     * 回滚实际 JDBC 事务，执行日志保留模板与指标并隐藏参数。
     */
    @Test
    public void rollsBackAndRedactsActualSqlLogs() {
        Logger logger = (Logger) LoggerFactory.getLogger(SqlLogExecutorPlugin.class);
        ListAppender<ILoggingEvent> records = new ListAppender<>();
        records.start();
        logger.addAppender(records);
        try {
            try (SqlSession session = factory.openSession(false)) {
                Item item = new Item();
                item.setName("private-example");
                session.getMapper(ItemMapper.class).insert(item);
                assertEquals(
                        "private-example",
                        session.getMapper(ItemMapper.class).selectById(item.getId()).getName());
                session.rollback();
            }
            try (SqlSession session = factory.openSession(true)) {
                assertEquals(
                        Long.valueOf(0), session.getMapper(ItemMapper.class).selectCount(null));
            }
            assertFalse(records.list.isEmpty());
            boolean sawInsert = false;
            for (ILoggingEvent event : records.list) {
                String text = event.getFormattedMessage();
                assertFalse(text.contains("private-example"));
                assertTrue(text.contains("COST="));
                sawInsert |= text.toLowerCase(Locale.ROOT).contains("insert into");
            }
            assertTrue(sawInsert);
        } finally {
            logger.detachAppender(records);
            records.stop();
        }
    }

    /**
     * 创建仅访问本次数据库的连接。
     *
     * @return JDBC 连接
     * @throws SQLException 连接失败时抛出
     */
    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(SERVER + database + OPTIONS, username, password);
    }

    /**
     * 写入当前审计用户。
     *
     * @param code 用户标识
     */
    private void setUser(String code) {
        LoginUser<Object> user = new LoginUser<>();
        user.setUserCode(code);
        user.setUserName(code);
        SoloFrameworkUserContextHolder.setUser(user);
    }

    /**
     * 集成测试表的真实 Mapper。
     */
    public interface ItemMapper extends BaseMapper<Item> {

    }

    /**
     * 包含框架基础字段的测试实体。
     */
    @TableName("it_item")
    public static class Item extends BaseEntity {

        @TableId(type = IdType.AUTO)
        private Long id;

        private String name;

        /**
         * 获取主键。
         *
         * @return 主键
         */
        public Long getId() {
            return id;
        }
        /**
         * 设置主键。
         *
         * @param id 主键
         */
        public void setId(Long id) {
            this.id = id;
        }
        /**
         * 获取业务名称。
         *
         * @return 名称
         */
        public String getName() {
            return name;
        }
        /**
         * 设置业务名称。
         *
         * @param name 名称
         */
        public void setName(String name) {
            this.name = name;
        }

    }

}
