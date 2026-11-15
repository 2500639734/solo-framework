# Excel 与 HTTP 工具

Web 模块提供 Excel 导入导出、模板复制、Cookie 和响应头读取工具。在业务方法中调用即可，使用 Excel 前需要添加 EasyExcel 依赖。

## Excel 依赖

使用 ExcelUtils 时添加 EasyExcel。

```xml
<dependency>
    <groupId>com.alibaba</groupId>
    <artifactId>easyexcel</artifactId>
    <version>3.3.4</version>
</dependency>
```

## 模型与导入导出

```java
import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 示例导入导出行。
 */
@Data
public class UserExcelRow {

    @ExcelProperty("用户名")
    private String userName;

}
```

| 功能 | 使用入口 |
| --- | --- |
| 读取第一个工作表，按模型返回列表 | `importExcel(input, type)` |
| 按模型表头导出 | `export(output, type, rows)` |
| 按页查询并写入一个工作表 | `exportBatch(output, type, pageSize, query)` |
| 使用动态多级表头写入行数据 | `exportDynamicHead(output, head, rows)` |
| 复制模板流内容 | `copyTemplate(input, output)` |

```java
List<UserExcelRow> rows = ExcelUtils.importExcel(input, UserExcelRow.class);
ExcelUtils.export(output, UserExcelRow.class, rows);
```

输入输出流由调用方管理。模板复制保留原字节内容，模型字段映射使用 EasyExcel 注解。

## 分页导出

```java
ExcelUtils.exportBatch(
        output,
        UserExcelRow.class,
        500,
        (pageNum, pageSize) -> userService.queryExportRows(pageNum, pageSize));
```

页码从一开始，页大小需要大于零。回调返回 null、空页或不足一页时结束，返回满页或更大批次时继续查询。回调按稳定排序和约定页大小读取数据。

## HTTP 下载

Controller 可设置响应头并将文件写入响应流，使用 `@NoApiResponse` 选择文件协议。

```java
/**
 * 下载用户 Excel 文件。
 *
 * @param response 当前 HTTP 响应
 * @throws IOException 输出流写入失败时抛出
 */
@NoApiResponse
@GetMapping("/users/export")
public void export(HttpServletResponse response) throws IOException {
    response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    response.setHeader("Content-Disposition", "attachment; filename=users.xlsx");

    // userService 由应用提供导出数据。
    ExcelUtils.export(response.getOutputStream(), UserExcelRow.class, userService.exportRows());
}
```

示例片段中的 userService 为应用业务服务。响应结束时由 Servlet 容器管理流的关闭。

## Cookie 与响应头

```java
String value = CookieUtils.getValue(request, "session-id");
String requestId = HttpResponseUtils.getFirstHeader(headers, "X-Request-Id");
```

CookieUtils 返回第一个同名 Cookie 的值，未匹配时返回 null。HttpResponseUtils 忽略大小写匹配响应头，并返回匹配集合的首值，名称或集合不可用时返回 null。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
