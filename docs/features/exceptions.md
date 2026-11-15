# 全局异常处理

Web Starter 自动处理参数、路由、业务及其他异常。应用可定义自己的业务错误码、错误提示和异常日志级别。

## 内置异常映射

### 请求与参数异常

| 异常 | 业务码 | 默认日志级别 |
| --- | --- | --- |
| `IErrorHttpNoFoundException` | `-3` | WARN |
| `HttpRequestMethodNotSupportedException` | `-4` | 未指定精确类型时使用 ERROR |
| `MethodArgumentNotValidException` | `-5` | WARN |
| `ConstraintViolationException` | `-5` | 未指定精确类型时使用 ERROR |
| `MissingServletRequestParameterException` | `-6` | 未指定精确类型时使用 ERROR |
| `HttpMessageNotReadableException` | `-6` | WARN |

### 业务与系统异常

| 异常 | 业务码 | 默认日志级别 |
| --- | --- | --- |
| `IErrorException` | 异常携带的业务码 | WARN |
| 其他 Throwable | `-1` | ERROR |

日志级别映射按异常的精确 Class 查询，应用可配置额外类型。

## 内置业务码

### 通用结果

| 枚举 | 业务码 | 默认提示 |
| --- | --- | --- |
| `SUCCESS` | `0` | 请求成功 |
| `ERROR` | `-1` | 服务器错误, 请联系运维人员处理 |
| `ERROR_REQUEST_REPEAT` | `-2` | 服务器繁忙, 请稍后重试 |

### 接口与参数错误

| 枚举 | 业务码 | 默认提示 |
| --- | --- | --- |
| `ERROR_REQUEST_URI_INVALID` | `-3` | 请求地址无效 |
| `ERROR_REQUEST_WAY_INVALID` | `-4` | 请求方式错误 |
| `ERROR_REQUEST_PARAMS_INVALID` | `-5` | 请求参数缺失或无效 |
| `ERROR_REQUEST_PARAMS_FORMAT_INVALID` | `-6` | 请求参数格式不符合要求 |

### 远程调用错误

| 枚举 | 业务码 | 默认提示 |
| --- | --- | --- |
| `ERROR_REQUEST_REQUEST_FAIL` | `-7` | 请求远程调用失败 |
| `ERROR_REQUEST_NETWORK_CONNECTION_FAIL` | `-8` | 请求网络连接失败 |

`ErrorCodeEnums.getByCode(code)` 返回对应枚举，未匹配时返回 null。启用国际化后，错误契约按消息键解析。

## 自定义业务异常

实现 `IErrorCode` 定义应用自己的错误码。

```java
import com.solo.framework.web.enums.IErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 示例业务错误契约。
 */
@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements IErrorCode {

    USER_NOT_FOUND(-1001, "用户不存在"),
    USER_ALREADY_EXISTS(-1002, "用户已存在");

    private final Integer code;
    private final String message;

}
```

在业务方法中抛出异常。

```java
if (user == null) {
    throw new IErrorException(UserErrorCode.USER_NOT_FOUND);
}
```

响应示例如下，null 字段的输出按 JSON 配置处理。

```json
{
  "code": -1001,
  "message": "用户不存在",
  "traceId": "abc-123-def-456",
  "timestamp": 1735200000000,
  "exceptionClass": "com.solo.framework.web.exception.IErrorException"
}
```

IErrorException 支持直接传入 code/message、IErrorCode、原因异常以及消息占位参数。传入消息参数的重载使用 MessageFormat。

## HTTP 状态与校验提示

```yaml
solo:
  framework:
    web:
      response:
        api-not-found-code: 404
        api-bad-request-code: 400
        api-error-code: 500
        show-valid-fail-field: true
```

上述配置选择语义化 HTTP 状态，默认值均为 200。校验字段展示开启后，消息追加字段路径，例如 `用户名不能为空:[userName]`。

## 扩展异常日志

```java
import com.solo.framework.common.enumeration.SoloFrameworkLoggingEnum;
import com.solo.framework.web.handle.ApiResponseAdvice;
import javax.validation.ConstraintViolationException;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 自定义校验异常的日志级别。
 */
@RestControllerAdvice
public class CustomApiResponseAdvice extends ApiResponseAdvice {

    /**
     * 将集合校验异常映射为 WARN 日志。
     */
    public CustomApiResponseAdvice() {
        putExceptionLogLevel(ConstraintViolationException.class, SoloFrameworkLoggingEnum.WARN);
    }

}
```

应用可重写异常处理或日志方法。加解密请求的正文转换及校验错误使用固定公开消息，框架日志仅记录异常类型，协议说明见 [crypto 模块](../modules/crypto.md)。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
