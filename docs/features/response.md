# 统一响应

Web Starter 默认把 Controller 返回值放入 ApiResponse 的 data 字段，并填写业务码、提示、TraceId 和时间戳。接口可以返回普通对象，也可以直接构建 ApiResponse。

## 响应格式

普通业务对象对应的响应如下，traceId 和 timestamp 按请求生成。

```json
{
  "code": 0,
  "message": "请求成功",
  "data": {"userName": "张三"},
  "traceId": "example-trace-id",
  "timestamp": 1735200000000
}
```

| 字段 | 说明 |
|------|------|
| `code` | 业务状态码，0 表示成功 |
| `message` | 公开提示，开启国际化后可按消息键解析 |
| `data` | Controller 返回的业务数据 |
| `traceId` | 当前请求的链路标识 |
| `timestamp` | 构建响应时的毫秒时间戳 |
| `exceptionClass` | 异常响应中的异常类型 |

原始异常消息和 Throwable 已设置为忽略序列化。空字段是否输出由 JSON 配置决定。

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

配置前缀为 `solo.framework.web.response`。

### 响应包装

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `true`，开启 | 包装正常返回值，设置 false 后按接口返回值输出 |
| `wrapper-page` | `true`，开启 | 把 MyBatis-Plus Page 转为 PageResponse，需要同时引入 mts |

### 错误响应

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `show-valid-fail-field` | `false`，关闭 | 校验错误提示中追加字段路径 |
| `api-not-found-code` | `200` | 请求地址或请求方法错误时的 HTTP 状态 |
| `api-bad-request-code` | `200` | 参数错误时的 HTTP 状态 |
| `api-error-code` | `200` | 业务及其他异常时的 HTTP 状态 |

错误的业务码保存在响应 code 中。异常处理使用上述 HTTP 状态配置，enabled 控制正常返回值的包装。

## 包装规则

| 响应类型 | 处理说明 |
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

业务中也可以直接构建统一响应。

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

应用可以继承 `ApiResponse` 添加业务字段，并在自定义 `ApiResponseAdvice.beforeBodyWrite` 中生成对应模型。自定义 ApiResponseAbstract 子类会直接输出，保留应用填写的状态、数据和其他字段。

自定义 Advice 使用 `@RestControllerAdvice` 注册，默认自动配置按 `ApiResponseAdvice` 类型检查并使用应用实例。分页模型说明见 [mts 模块](../modules/mts.md)，失败响应说明见 [全局异常处理](exceptions.md)。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
