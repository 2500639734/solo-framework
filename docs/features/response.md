# 统一响应

> 说明接口返回值的自动包装规则，以及怎样返回分页数据或自定义结构。

---


## 功能说明

`ApiResponseAdvice` 将 Controller 返回值包装为统一响应，通过业务码、提示、数据、链路标识和时间戳表达请求结果。

```json
{
  "code": 0,
  "message": "请求成功",
  "data": {
    "userName": "张三"
  },
  "traceId": "abc-123-def-456",
  "timestamp": 1735200000000
}
```

| 字段 | 含义 |
|------|------|
| `code` | 业务状态码，0 表示成功 |
| `message` | 公开提示，支持国际化 |
| `data` | 业务数据 |
| `traceId` | 当前线程链路标识 |
| `timestamp` | 响应构建时的毫秒时间戳 |
| `exceptionClass` | 关联异常的类型，异常响应按模型提供 |

模型中的原始异常消息和 Throwable 使用 Jackson/FastJSON 注解排除序列化。null 字段输出遵守应用 JSON 配置。

## 默认配置

```yaml
solo:
  framework:
    web:
      response:
        enabled: true
        wrapper-page: true
        show-valid-fail-field: false
        api-not-found-code: 200
        api-bad-request-code: 200
        api-error-code: 200
```

`enabled` 控制正常返回值的统一包装。异常处理的 HTTP 状态通过后三项独立配置，错误业务码仍保存在响应 `code` 中。

## 包装规则

| 返回类型 | 处理方式 |
|----------|----------|
| 普通对象或 null | 构建成功 ApiResponse |
| String | 包装后编码为 JSON 字符串，以匹配 String 消息转换器 |
| `ApiResponseAbstract` 子类 | 返回原响应对象 |
| MyBatis-Plus Page | `wrapper-page=true` 时转换为 PageResponse 后包装 |
| 使用 `@NoApiResponse` 的方法或类型 | 按原声明返回 |
| Springfox / Knife4j 文档接口 | 使用文档接口自己的返回结构 |

## 使用示例

```java
import java.util.Collections;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/**
 * 返回普通业务对象的示例接口。
 */
@RestController
public class UserController {

    /**
     * 查询示例用户。
     *
     * @return 用户数据
     */
    @GetMapping("/user")
    public Map<String, String> getUser() {
        return Collections.singletonMap("userName", "张三");
    }

}
```

需要显式构建统一响应时使用工厂方法。

```java
ApiResponse<String> success = ApiResponse.success("value");
ApiResponse<Void> failure = ApiResponse.error(-1001, "用户不存在", null);
```

## 排除自动包装

`@NoApiResponse` 支持类、方法及组合注解。

```java
import com.solo.framework.web.annotation.NoApiResponse;
import java.util.Collections;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/**
 * 返回接口自身协议的示例。
 */
@RestController
public class RawController {

    /**
     * 返回原始状态结构。
     *
     * @return 状态对象
     */
    @NoApiResponse
    @GetMapping("/raw")
    public Map<String, String> raw() {
        return Collections.singletonMap("status", "ok");
    }

}
```

## 扩展方式

应用可以继承 `ApiResponse` 添加业务字段，并在自定义 `ApiResponseAdvice.beforeBodyWrite` 中生成对应模型。返回自定义 ApiResponseAbstract 子类时沿用原对象，可保留业务构建的状态、数据和元信息。

自定义 Advice 使用 `@RestControllerAdvice` 注册，默认自动配置按 `ApiResponseAdvice` 类型检查并使用应用实例。分页模型说明见 [mts 模块](../modules/mts.md)，失败响应说明见 [全局异常处理](exceptions.md)。


---

## 相关文档

- [Web 模块](../modules/web.md)
- [功能导航](../features.md)
- [快速开始](../quick-start.md)
- [返回主文档](../../README.md)
