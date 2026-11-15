# 数据访问

`solo-framework-starter-mts` 整合 MyBatis-Plus、MySQL 驱动和 HikariCP，提供分页、基础实体、审计字段填充、乐观锁、逻辑删除，以及可选的 SQL 日志和查询限行。

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-mts</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

Web API 应用同时引入 `solo-framework-starter-web`。单独使用数据访问模块时，先完成 [core 配置接入](core.md#配置接入)。模块使用 MyBatis-Plus 3.5.3 和 MySQL 驱动 8.0.33。

## 配置数据源

在 `application.yml` 中填写数据库连接信息。

```yaml
spring:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/example?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
```

启动前通过环境变量提供用户名和密码。框架默认创建 HikariDataSource，应用已经提供 DataSource Bean 时使用应用实例。

## 创建实体和 Mapper

下面以商品表为例。表中的审计、删除和版本字段对应 BaseEntity。

```sql
CREATE TABLE product (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(120) NOT NULL,
    creator_code VARCHAR(64),
    creator_name VARCHAR(64),
    created_at DATETIME,
    modifier_code VARCHAR(64),
    modifier_name VARCHAR(64),
    last_modified_at DATETIME,
    deleted INT DEFAULT 0,
    remark VARCHAR(255),
    version INT DEFAULT 1
);
```

在应用扫描包下定义实体。

```java
import com.baomidou.mybatisplus.annotation.TableName;
import com.solo.framework.mts.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 商品记录。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("product")
public class Product extends BaseEntity {

    private Long id;
    private String name;

}
```

Mapper 继承 MyBatis-Plus 的 BaseMapper。

```java
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 商品数据访问。
 */
@Mapper
public interface ProductMapper extends BaseMapper<Product> {

}
```

在业务方法中注入 ProductMapper 后，可以调用以下方法。

```java
Product product = new Product();
product.setName("示例商品");
mapper.insert(product);

Product loaded = mapper.selectById(product.getId());
loaded.setName("更新后的商品");
int updated = mapper.updateById(loaded);

mapper.deleteById(product.getId());
```

插入时填写创建、修改时间及当前用户信息。更新时刷新修改时间和修改人，创建人保留原值。Web 应用的当前用户配置见[用户解析](../features/trace-user.md#用户解析)。

`deleteById` 对 BaseEntity 的 deleted 字段执行逻辑删除。`updateById` 使用已读取的 version 进行乐观锁检查，成功时版本递增，冲突时更新行数为 0。示例通过数据库默认值为新记录设置初始版本 1。

## 分页查询

PageQueryRequest 包含页码、页大小、查询字段和排序字段。以下接口返回分页结果，Product 和 ProductMapper 使用上面的定义。

```java
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.solo.framework.mts.dto.request.PageQueryRequest;
import com.solo.framework.mts.dto.response.PageResponse;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商品查询接口。
 */
@RestController
public class ProductController {

    private final ProductMapper mapper;

    /**
     * 注入商品 Mapper。
     *
     * @param mapper 商品 Mapper
     */
    public ProductController(ProductMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * 按页查询商品。
     *
     * @param request 分页与排序条件
     * @return 分页结果
     */
    @GetMapping("/products")
    public PageResponse<Product> query(@Validated PageQueryRequest request) {
        Page<Product> page = mapper.selectPage(
                new Page<>(request.getPageNum(), request.getPageSize()),
                request.buildQueryWrapper(Product.class));
        return new PageResponse<>(page);
    }

}
```

访问 `GET /products?pageNum=1&pageSize=10`。在默认 Web 响应中，data 包含 pageNum、pageSize、total、totalPages 和 records。

### 页码与页大小

| 参数 | 默认值 | 说明 |
| --- | --- | --- |
| `pageNum` | `1` | 至少为 1 |
| `pageSize` | `10` | 校验范围为 1～2000 |

### 字段选择与排序

| 参数 | 默认值 | 说明 |
| --- | --- | --- |
| `fields` | 空，查询全部字段 | 指定字段列表，支持驼峰或下划线名称 |
| `sortFields` | 空，保持查询原有顺序 | 指定排序字段列表 |
| `sortOrder` | `DESC` | `ASC` 升序、`DESC` 降序 |

fields 和 sortFields 按实体直接声明的字段筛选，未匹配的名称会被忽略。页码、页大小约束通过接口上的 `@Validated` 执行。

已有接口直接返回 MyBatis-Plus Page 时，Web 默认会转换为 PageResponse。该行为通过 `solo.framework.web.response.wrapper-page` 控制。

## 默认功能

### 数据源与 MyBatis 配置

| 功能 | 默认行为 |
| --- | --- |
| HikariCP 数据源 | 按 spring.datasource 创建，可使用应用自己的 DataSource |
| MyBatis 配置 | 下划线转驼峰、懒加载开启，二级缓存和激进懒加载关闭，一级缓存范围为单条语句 |

### 查询与写入功能

| 功能 | 默认行为 |
| --- | --- |
| 分页 | 默认插件链启用 MySQL 分页 |
| 审计字段 | 开启 BaseEntity 创建和修改信息填充 |
| 乐观锁 | 默认插件链启用，通过实体的 `@Version` 字段使用 |
| 逻辑删除 | 默认 deleted 为 0 表示正常、1 表示删除 |

### SQL 日志与查询保护

| 功能 | 默认行为 |
| --- | --- |
| SQL 执行日志 | 默认关闭 |
| 普通查询结果限行 | 默认关闭，开启后缺少显式限制的查询最多返回 1000 行 |

## 完整配置

以下为框架配置的默认值，前缀为 `solo.framework.mts`。

```yaml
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

### 连接池

连接池参数前缀为 `solo.framework.mts.datasource`，时间单位为毫秒，配置作用于框架创建的数据源。

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `maximum-pool-size` | `20` | 最大连接数 |
| `minimum-idle` | `5` | 最小空闲连接数 |
| `idle-timeout` | `30000` | 空闲连接保留时间 |
| `connection-timeout` | `30000` | 获取连接的最长等待时间 |
| `max-lifetime` | `180000` | 连接最大生命周期 |

### 实体和全局设置

#### 审计与日志

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `enable-meta-object-handler` | `true` | 自动创建审计字段填充器 |
| `sql-log-impl` | `org.apache.ibatis.logging.slf4j.Slf4jImpl` | MyBatis 日志实现，输出由 SLF4J 级别控制 |

#### 实体映射

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `global-config.id-type` | `AUTO` | 默认使用数据库自增主键 |
| `global-config.logic-delete-field` | `deleted` | 逻辑删除字段名 |
| `global-config.logic-delete-value` | `"1"` | 已删除值 |
| `global-config.logic-not-delete-value` | `"0"` | 正常值 |
| `global-config.table-underline` | `true` | 表名使用下划线命名 |
| `global-config.banner` | `false` | 关闭 MyBatis-Plus Banner |

TenantEntity 在 BaseEntity 上增加 entId。需要按租户隔离数据时，在应用中为 entId 赋值，并配置查询条件或 MyBatis-Plus 租户插件。

### SQL 执行日志

把 `sql-execution-log.enabled` 设为 true 后，日志会记录 Mapper 标识、执行模板、耗时、返回或影响行数及执行结果。

```text
SQL执行, mapperId=example.ProductMapper.selectList, SQL=SELECT id FROM product WHERE name = ?, COST=12ms, ROWS=2, success=true
```

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `sql-execution-log.enabled` | `false` | 开启执行日志 |
| `sql-execution-log.log-sql` | `true` | 输出经过字面量遮盖的 SQL 模板 |
| `sql-execution-log.max-length` | `4000` | 模板字符数上限，非正值按 4000 处理 |
| `sql-execution-log.suppress-native-log` | `true` | 开启执行日志后，关闭 MyBatis 原生日志 |

日志中的绑定值、字符串和数字字面量会被遮盖，SQL 注释会被移除。长度在遮盖后截断。`log-sql=false` 时保留耗时、行数等信息。

### 查询结果限行

```yaml
solo:
  framework:
    mts:
      sql-security:
        enabled: true
        max-limit: 500
```

开启后，缺少显式限制的最外层 SELECT 会补充 LIMIT 500。IPage、RowBounds、已有 LIMIT / FETCH / TOP / OFFSET 沿用原查询设置。联合查询中的分支限制会保留，MySQL 可执行注释及解析失败的语句按原文执行。

`max-limit` 必须大于零。该选项限制返回行数，查询扫描范围和耗时仍由数据库执行计划决定。

## 批量读取与实体复制

PageUtils 可逐页读取结果，适合批量处理和导出。下面按每页 100 条读取，最多收集 1000 条。

```java
List<Product> products = PageUtils.abstractQueryPage(
        page -> mapper.selectPage(page, new QueryWrapper<Product>().orderByAsc("id")),
        1000,
        100);
```

查询使用固定页大小，返回空页或不足一页时结束。批量查询应使用稳定排序。

复制实体时可排除 BaseEntity 的审计、删除、版本及备注字段。

```java
Product copy = EntityCopyUtils.copyObjectIgnoreBase(source, Product.class);
List<Product> copies = EntityCopyUtils.copyListIgnoreBase(products, Product.class);
```

## 自定义 MyBatis-Plus 配置

应用提供 MybatisPlusInterceptor Bean 后，插件列表由应用配置。默认顺序为乐观锁、MySQL 分页和可选查询限行，自定义列表中可在分页插件之后添加 SqlSecurityInterceptor。

GlobalConfig、ConfigurationCustomizer 和 MetaObjectHandler 也支持使用应用提供的 Bean。

[Web 开发](web.md) · [模块总览](../modules.md) · [返回首页](../../README.md)
