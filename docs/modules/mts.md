# 数据访问

> 整合 MyBatis-Plus 和 HikariCP，提供基础实体、分页及 SQL 日志配置。

---

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-mts</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

mts 依赖 core，提供 MyBatis-Plus `3.5.3`、MySQL 驱动与 HikariCP 自动配置。Web 应用通常同时引入 web 和 mts。

| 能力 | 入口 |
|------|------|
| 数据源及全局配置 | `SoloFrameworkMybatisPlusAutoConfiguration` |
| 创建和修改审计字段 | `BaseEntity`、`DefaultMetaObjectHandler` |
| 租户标识字段 | `TenantEntity` |
| 乐观锁与逻辑删除 | `@Version`、`@TableLogic` 及默认插件 |
| 查询字段与排序 | `QueryRequest` |
| 分页请求与响应 | `PageQueryRequest`、`PageResponse` |
| 分页遍历 | `PageUtils` |
| 排除基础字段复制 | `EntityCopyUtils` |
| SQL 执行日志 | `SqlLogExecutorPlugin` |
| 最外层查询结果限行 | `SqlSecurityInterceptor` |

## 数据源与默认配置

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/example?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}

solo:
  framework:
    mts:
      enable-meta-object-handler: true
      sql-log-impl: org.apache.ibatis.logging.slf4j.Slf4jImpl
      datasource:
        maximum-pool-size: 20
        minimum-idle: 5
        idle-timeout: 30000
        connection-timeout: 30000
        max-lifetime: 180000
      global-config:
        id-type: AUTO
        logic-delete-field: deleted
        logic-delete-value: "1"
        logic-not-delete-value: "0"
        table-underline: true
        banner: false
      sql-security:
        enabled: false
        max-limit: 1000
      sql-execution-log:
        enabled: false
        log-sql: true
        max-length: 4000
        suppress-native-log: true
```

连接池时间单位为毫秒。应用已经提供 `DataSource` 时使用应用实例。默认 MyBatis 配置启用下划线转驼峰和懒加载，关闭二级缓存及激进懒加载，一级缓存范围为单条语句。

默认内层插件顺序为乐观锁、MySQL 分页、可选查询限行。自定义 `MybatisPlusInterceptor` 可接管插件链，`GlobalConfig`、`ConfigurationCustomizer` 和 `MetaObjectHandler` 也支持应用提供同类型 Bean。

## 基础实体与审计字段

`BaseEntity` 包含 `creatorCode`、`creatorName`、`createdAt`、`modifierCode`、`modifierName`、`lastModifiedAt`、`deleted`、`remark` 和 `version`。表结构需提供对应列。

插入时填充创建及修改时间、删除状态和当前用户信息。更新时刷新修改时间，并使用 `SoloFrameworkUserContextHolder` 中的当前用户填写修改人。创建人信息保留原值。版本字段通过 `@Version` 参与乐观锁，应用实体或表结构设置其初始版本，例如数据库默认值 `1`。

```java
import com.baomidou.mybatisplus.annotation.TableName;
import com.solo.framework.mts.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 示例用户实体。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("example_user")
public class ExampleUser extends BaseEntity {

    private Long id;
    private String userName;

}
```

Mapper 使用 MyBatis-Plus 的 `BaseMapper<ExampleUser>`。逻辑删除按 `deleted` 标记执行，乐观锁更新需要携带查询得到的 `version`。

`TenantEntity` 在基础字段上声明 `entId`。租户标识赋值、查询条件和租户插件由应用按业务隔离要求配置。

## 查询与分页

| 类型或方法 | 使用方式 |
|------------|----------|
| `QueryRequest.fields` | 选择目标实体直接声明的字段，驼峰或下划线名称均可 |
| `QueryRequest.sortFields`、`sortOrder` | 按允许字段排序，默认 DESC |
| `buildQueryWrapper(Entity.class)` | 创建包含字段选择及排序的 QueryWrapper |
| `PageQueryRequest` | 默认页码 1、大小 10，约束页码至少 1、大小 1～2000 |
| `PageQueryRequest.getOffset()` | `(pageNum - 1) * pageSize` |
| `PageResponse` | 页码、页大小、总记录数、总页数与 records |

查询字段按实体字段名转换为下划线列名，未匹配的名称被过滤。分页请求在接口中配合 `@Validated` 执行约束校验。

```java
// request 为已经通过校验的 PageQueryRequest。
Page<ExampleUser> page = mapper.selectPage(
        new Page<>(request.getPageNum(), request.getPageSize()),
        request.buildQueryWrapper(ExampleUser.class));

PageResponse<ExampleUser> response = new PageResponse<>(page);
```

Web 的统一响应支持将 Page 转为 PageResponse，配置见 [统一响应](../features/response.md)。

`PageUtils.abstractQueryPage` 按固定页大小逐页读取，空页或不足一页结束，可通过重载限制总返回条数。

```java
List<ExampleUser> users = PageUtils.abstractQueryPage(
        page -> mapper.selectPage(page, new QueryWrapper<ExampleUser>().orderByAsc("id")),
        1000,
        100);
```

查询回调应保持稳定排序。页大小需要大于零，最大返回条数不大于零时返回空列表。`EntityCopyUtils.copyObjectIgnoreBase` 和 `copyListIgnoreBase` 在浅复制时排除 BaseEntity 声明的审计、删除、备注及版本字段。

## SQL 执行日志

通过 `solo.framework.mts.sql-execution-log.enabled=true` 启用执行日志。日志记录 mapperId、执行模板、耗时、返回或影响行数及成功状态。

```text
SQL执行, mapperId=example.UserMapper.selectList, SQL=SELECT id FROM example_user WHERE name = ?, COST=12ms, ROWS=2, success=true
```

插件在 MyBatis-Plus 改写后，从六参数查询入口或实际 StatementHandler 取得模板。绑定值和字符串、数字字面量经过遮盖，注释移除，长度在遮盖后截断。`max-length` 非正时使用 4000 字符，`log-sql=false` 时记录执行元信息及模板关闭标记。

启用执行日志后，`suppress-native-log=true` 使用 NoLoggingImpl 关闭 MyBatis 原生日志。模板不可用时输出固定标记，动态 SQL 按数据库调用的原流程求值，嵌套执行的日志作用域在结束后恢复。日志格式化失败继续保留数据库结果或异常。

## 查询结果限行

通过 `solo.framework.mts.sql-security.enabled=true` 启用默认链的查询限行，`max-limit` 需要为正数，默认 1000。

插件只为缺少显式限制的最外层 SELECT 补充 LIMIT。IPage、RowBounds、已有 LIMIT/FETCH/TOP/OFFSET 以及 UNION 分支中的限制沿用原查询语义。MySQL 可执行注释和解析失败的查询保持原文。

限行控制返回记录数，数据库扫描与执行耗时由查询计划决定。应用自定义插件链时，可在分页插件之后显式添加 `new SqlSecurityInterceptor(maxLimit)`。


---

## 相关文档

- [快速开始](../quick-start.md)
- [模块总览](../modules.md)
- [功能导航](../features.md)
- [返回主文档](../../README.md)
