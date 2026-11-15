# 通用基础工具

`common` 提供对象复制、集合、时间、百分数、反射、日志及编解码工具。工具通过静态方法调用，所需参数在 Java 代码中传入。

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-common</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

common 可独立引用，工具按调用参数执行。模块依赖 Hutool、Commons Lang、Spring Beans 等基础库，提供以下入口。

### 对象、集合与函数

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| 对象复制 | `BeanCopyUtils` | 同名属性浅复制，支持排除属性 |
| 集合转换与排序 | `FunctionUtils` | 转 Map、分组、排序，默认重复键保留首项 |
| 无参函数 | `NoArgConsumer`、`NoArgSupplier` | 分别用于执行动作和提供结果 |

### 日志、反射与计算

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| 日志输出 | `LogUtil` | 按 SoloFrameworkLoggingEnum 输出消息和异常，支持 TRACE、DEBUG、INFO、WARN、ERROR |
| 属性与注解访问 | `ReflectionUtils` | 读取字段注解及多级 getter/setter，支持 child.name 路径 |
| 百分数计算 | `RateUtils.calculatePercent` | 返回分子 ÷ 分母 × 100 的数值 |
| 日期时间 | `TimeUtils` | 日期格式化与秒级时间差，时间戳使用 Unix 秒 |

### 编解码工具

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| AES-GCM | `AesGcmUtils` | Base64 密钥和带认证标签的文本加解密 |
| Protostuff | `ProtostuffUtil` | 对象、列表及 Base64 编解码，解码时指定目标类型 |

## 开始使用

先定义一个具有无参构造器和访问器的对象。

```java
import lombok.Data;

/**
 * 用户资料。
 */
@Data
public class UserProfile {

    private Long id;
    private String userName;

}
```

在业务方法中创建副本，并排除主键。

```java
UserProfile source = new UserProfile();
source.setId(1L);
source.setUserName("Solo");

UserProfile copy = BeanCopyUtils.copyObject(source, UserProfile.class, "id");
```

`copy.getUserName()` 为 `Solo`，`copy.getId()` 为 null。该方法按同名属性浅复制，集合等引用属性保留原引用。

## 默认行为和参数

### 复制与集合参数

| 功能 | 默认行为 | 调用参数 |
| --- | --- | --- |
| 对象复制 | 空源对象生成新的目标对象，空列表返回可变空列表 | 目标类型、排除的属性名 |
| List 转 Map | 重复键保留首项 | 键和值的提取函数、合并函数、排序器 |

### 日期、比例与日志参数

| 功能 | 默认行为 | 调用参数 |
| --- | --- | --- |
| 百分数 | 分母为空或不大于零时返回 0，空分子按 0 计算 | 分子、分母和小数位数 |
| 日期时间 | 格式为 `yyyy-MM-dd HH:mm:ss`，空日期返回空字符串 | 日期或 Unix 秒级时间戳 |
| 日志 | 使用应用的 SLF4J 日志级别 | 提示、日志级别、占位参数或异常 |

### 编解码参数

| 功能 | 默认行为 | 调用参数 |
| --- | --- | --- |
| AES-GCM | 每次加密生成随机 nonce | 文本、Base64 密钥 |
| Protostuff | 单对象按单元素列表格式编码 | 对象或同类型列表、解码目标类型 |

## 对象与集合

`BeanCopyUtils.copyObject(source, Target.class, ignoreProperties)` 创建目标对象后复制属性。目标类型需要可访问的无参构造器。源对象为空时仍创建目标对象，空列表返回新的可变列表，列表元素按原顺序复制。

目标模型可以与源模型不同。下面的 `Source`、`Target` 代表应用中的两种模型。

```java
// 创建独立目标对象，排除主键及创建时间。
Target target = BeanCopyUtils.copyObject(source, Target.class, "id", "createdAt");

// 列表按原顺序逐个创建目标对象。
List<Target> copies = BeanCopyUtils.copyList(sources, Target.class, "id");
```

`FunctionUtils` 的 List 和 Stream 转 Map 重载支持键映射、值映射、合并函数以及排序规则。带排序的转 Map 和分组入口使用保持顺序的结果集合。

```java
// 重复长度保留首项。
Map<Integer, String> first = FunctionUtils.listToMap(
        Arrays.asList("one", "two", "four"), String::length);

// 指定合并函数，重复长度保留后项。
Map<Integer, String> last = FunctionUtils.listToMap(
        Arrays.asList("one", "two", "four"),
        String::length,
        (BinaryOperator<String>) (left, right) -> right);
```

`listGroupByMap` 支持普通分组、排序分组和下游 Collector。`listGroupByMapAndSortByKey` 对组内元素排序，`groupAndSort` 对组内排序后按聚合值倒序排列分组，`listGroupByMapAndSortByGroup` 按各组首项提取的属性排列分组。

## 时间与比率

```java
// 结果为 25.00，分母为空或小于等于零时返回零。
BigDecimal percent = RateUtils.calculatePercent(1, 4, 2);

// 输出 yyyy-MM-dd HH:mm:ss，空日期返回空字符串。
String time = TimeUtils.formatDateTime(LocalDateTime.now());

// 绝对间隔始终非负，带符号间隔在目标时间位于过去时为正。
long absolute = TimeUtils.diffCurrentTimeSeconds(timestampSeconds);
long signed = TimeUtils.diffCurrentTimeSecondsSigned(timestampSeconds);
```

## 日志与反射

```java
LogUtil.log("查询完成，数量 {}", SoloFrameworkLoggingEnum.INFO, count);
LogUtil.log("执行失败", SoloFrameworkLoggingEnum.ERROR, exception);

Map<String, Object> attributes = ReflectionUtils.getFieldAnnotationsAttributes(
        Request.class, "name");
String value = ReflectionUtils.invokeGetter(model, "child.name");
ReflectionUtils.invokeSetter(model, "child.name", "updated");
```

日志使用应用的 SLF4J 配置。字段不存在时，注解属性查询返回空 Map。多级属性访问要求路径中间对象及相应访问器可用。

## AES-GCM

`AesGcmUtils.encrypt` 和 `decrypt` 接收 Base64 编码的 16、24 或 32 字节 AES 密钥。每次加密生成 12 字节随机 nonce，输出为 `Base64(nonce + ciphertext + authenticationTag)`，认证标签为 128 位。

```java
// base64Key 由应用的密钥管理组件提供。
String ciphertext = AesGcmUtils.encrypt("example", base64Key);
String plaintext = AesGcmUtils.decrypt(ciphertext, base64Key);
```

解密会校验密文格式和认证标签，失败抛出 `IllegalStateException`。应用管理密钥及其生命周期。HTTP 接口的自动加解密见 [crypto 模块](crypto.md)。

## Protostuff 编解码

使用 `ProtostuffUtil` 时，在应用中添加以下依赖。

```xml
<dependencies>
    <dependency>
        <groupId>io.protostuff</groupId>
        <artifactId>protostuff-runtime</artifactId>
        <version>1.6.0</version>
    </dependency>
    <dependency>
        <groupId>io.protostuff</groupId>
        <artifactId>protostuff-core</artifactId>
        <version>1.6.0</version>
    </dependency>
</dependencies>
```

| 功能 | 使用入口 |
| --- | --- |
| 单对象二进制往返 | `serialize`、`deserialize` |
| 单对象 Base64 往返 | `serializeToBase64`、`deserializeFromBase64` |
| 列表二进制往返 | `serializeList`、`deserializeList` |

单对象采用单元素列表的二进制格式。编码列表需要非空、元素非空且类型一致，单对象解码要求恰好一个元素。解码目标类型由调用方提供，处理失败使用固定异常提示。

[快速开始](../quick-start.md) · [模块总览](../modules.md) · [功能导航](../features.md) · [返回主文档](../../README.md)
