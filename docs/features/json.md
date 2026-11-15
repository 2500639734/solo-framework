# JSON 与字段脱敏

Web Starter 默认使用 FastJSON2 读写 JSON。日期格式、字符集和空字段输出可在配置文件中调整，字符串脱敏通过字段或 getter 上的注解选择。

## 默认配置

配置前缀为 `solo.framework.web.fastjson`。

null 字段默认省略。需要输出 null 时，在 writer-features 中添加 writeNulls。

```yaml
solo:
  framework:
    web:
      fastjson:
        http-chart-set: UTF-8
        chart-set: UTF-8
        supported-media-types:
          - application/json
        date-format: yyyy-MM-dd HH:mm:ss
        writer-features:
          - prettyFormat
        reader-features:
          - fieldBased
          - supportArrayToBean
```

`http-chart-set` 和 `chart-set` 为框架现有配置字段名。未配置或集合为空时使用默认值。特性名称首字母转换为大写后，对应 FastJSON2 的 Feature 枚举项。

### 字符集与媒体类型

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `http-chart-set` | `UTF-8` | HTTP 消息默认字符集 |
| `chart-set` | `UTF-8` | JSON 编解码字符集 |
| `supported-media-types` | `[application/json]` | 转换器支持的媒体类型 |

### 日期与读写特性

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `date-format` | `yyyy-MM-dd HH:mm:ss` | 默认日期格式 |
| `writer-features` | `[prettyFormat]` | 写出 JSON 时的特性集合 |
| `reader-features` | `[fieldBased, supportArrayToBean]` | 读取 JSON 时的特性集合 |

## 自定义读写策略

需要输出 null 字段时，将 `writeNulls` 加入 writer-features。日期格式和媒体类型按应用协议设置。

```yaml
solo:
  framework:
    web:
      fastjson:
        date-format: yyyy-MM-dd
        writer-features:
          - writeNulls
          - prettyFormat
```

应用可以提供 `FastJsonConfig` Bean 自定义配置，或提供 `FastJsonHttpMessageConverter` 接管转换器。框架创建转换器时，保留应用的其他过滤器，并将当前生效的 ContextValueFilter 与 SensitiveFormatFilter 组合。

## 字段脱敏

`@SensitiveFormat` 可放在字符串字段或 getter 上，指定前后保留的字符数和遮盖字符。

```java
import com.solo.framework.web.annotation.SensitiveFormat;
import lombok.Data;

/**
 * 带有字段脱敏规则的示例响应。
 */
@Data
public class AccountResponse {

    @SensitiveFormat(prefixKeep = 2, suffixKeep = 2, maskChar = '*')
    private String accountReference;

}
```

输入 `1234567890` 输出为 `12******90`。默认保留前后各四个字符，保留长度之和大于等于文本长度时全部遮盖。长度按 Unicode 码点计算，负保留长度在创建规则时拒绝。

默认 FastJSON 转换器使用 SensitiveFormatFilter，Jackson 根据注解使用 SensitiveFormatSerializer。直接调用 FastJSON API 时可选择过滤器。

```java
String text = JSON.toJSONString(response, new SensitiveFormatFilter());
```

## 多格式日期读取

`FlexibleLocalDateTimeDeserializer` 可通过字段注解启用，支持以下输入格式。

- `yyyy-MM-dd HH:mm:ss`
- `yyyy-MM-dd HH:mm:ss.SSS`
- `yyyy-MM-dd HH:mm:ss:SSS`

```java
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.solo.framework.web.serializer.FlexibleLocalDateTimeDeserializer;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 接受多种日期时间文本的请求模型。
 */
@Data
public class TimeRequest {

    @JSONField(deserializeUsing = FlexibleLocalDateTimeDeserializer.class)
    @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class)
    private LocalDateTime time;

}
```

该读取器按声明格式解析，格式均不匹配时报告时间格式错误。HTTP 日志中的字段排除见 [请求日志](request-logging.md)。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
