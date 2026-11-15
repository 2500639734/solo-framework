# 接口文档

> 整合 Swagger UI 和 Knife4j，支持自定义扫描范围和文档信息。

---


## 功能说明

web 模块集成 Swagger 2 文档和双 UI 页面，启动应用后可访问以下地址。

| 页面 | 默认地址 |
|------|----------|
| Swagger UI | `http://localhost:8080/swagger-ui/index.html` |
| Knife4j UI | `http://localhost:8080/doc.html` |

服务端口和 context-path 按应用配置变化。框架启动日志显示对应文档地址。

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

`description`、`terms-of-service-url`、`base-packages` 和联系人信息可由应用配置。扫描范围缺省时使用 core 推导的应用扫描包。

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

| 注解 | 位置 | 用途 |
|------|------|------|
| `@Api(tags = "用户接口")` | Controller | 接口分组 |
| `@ApiOperation("查询用户")` | 方法 | 接口名称与说明 |
| `@ApiParam` | 参数 | 参数描述 |
| `@ApiModel` | 数据模型 | 模型名称及说明 |
| `@ApiModelProperty` | 模型字段 | 字段描述、示例及必填信息 |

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


---

## 相关文档

- [Web 模块](../modules/web.md)
- [功能导航](../features.md)
- [快速开始](../quick-start.md)
- [返回主文档](../../README.md)
