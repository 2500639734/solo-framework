# 接口文档

Web Starter 默认开启 Swagger UI 和 Knife4j。启动应用后，可以直接访问接口列表，也可以配置扫描包、标题和联系人。

## 访问接口文档

| 页面 | 默认地址 |
|------|----------|
| Swagger UI | `http://localhost:8080/swagger-ui/index.html` |
| Knife4j | `http://localhost:8080/doc.html` |

端口和 context-path 使用应用自己的配置。

## 默认配置

```yaml
solo:
  framework:
    web:
      swagger:
        enabled: true
        title: API Documentation
        version: v1.0.0
```

配置前缀为 `solo.framework.web.swagger`。

### 启用与扫描范围

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `true`，开启 | 控制框架接口文档以及 Springfox、Knife4j 的启用配置 |
| `base-packages` | 应用扫描包 | 指定接口所在的包，可配置多个 |

### 文档信息

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `title` | `API Documentation` | 文档标题 |
| `description` | 未设置 | 文档描述 |
| `version` | `v1.0.0` | 文档中展示的 API 版本 |
| `terms-of-service-url` | 未设置 | 服务条款链接 |

### 联系人信息

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `concat.name` | 未设置 | 联系人姓名 |
| `concat.email` | 未设置 | 联系邮箱 |
| `concat.url` | 未设置 | 联系人链接 |

需要关闭文档时，将 enabled 设置为 false。框架 Docket、Springfox 和 Knife4j 文档组件停用，Swagger UI、Knife4j 页面及文档数据接口返回 404。普通业务接口继续使用原有配置。

## 自定义配置

```yaml
solo:
  framework:
    web:
      swagger:
        enabled: true
        title: Example API
        description: 示例应用接口
        version: v1.0.0
        terms-of-service-url: https://example.com/terms
        base-packages:
          - com.example.demo.controller
        concat:
          name: Example Team
          email: team@example.com
          url: https://example.com
```

`concat` 为框架联系人配置字段名。`enabled` 同时控制框架 Docket 和 Springfox、Knife4j 的启用配置。

## 常用注解

| 功能 | 注解 | 使用位置 |
| --- | --- | --- |
| 接口分组 | `@Api(tags = "用户接口")` | Controller |
| 接口名称与说明 | `@ApiOperation("查询用户")` | 方法 |
| 参数描述 | `@ApiParam` | 参数 |
| 模型名称及说明 | `@ApiModel` | 数据模型 |
| 字段描述、示例及必填信息 | `@ApiModelProperty` | 模型字段 |

```java
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.web.bind.annotation.*;

/**
 * 展示接口文档注解的示例控制器。
 */
@Api(tags = "示例接口")
@RestController
public class ExampleController {

    /**
     * 查询指定名称。
     *
     * @param name 名称
     * @return 名称
     */
    @ApiOperation("查询名称")
    @GetMapping("/example")
    public String query(@RequestParam String name) {
        return name;
    }

}
```

## 扩展方式

应用提供 `Docket` Bean 时使用应用实例，可自行配置 API 筛选和分组。按环境设置 `solo.framework.web.swagger.enabled` 可控制文档装配。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
