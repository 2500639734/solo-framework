package com.solo.framework.web.util;

import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.introspect.AnnotatedField;
import com.fasterxml.jackson.databind.introspect.AnnotatedMember;
import com.fasterxml.jackson.databind.introspect.AnnotatedMethod;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.BeanPropertyWriter;
import com.fasterxml.jackson.databind.ser.BeanSerializerBuilder;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.solo.framework.web.annotation.NoRequestLoggingField;
import com.solo.framework.web.annotation.SensitiveFormat;
import java.beans.Introspector;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.Charset;
import java.util.*;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.InputStreamSource;
import org.springframework.http.HttpEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * HTTP 日志副本的字段排除、脱敏和长度限制。
 */
public final class RequestLogFormatter {

    private static final Set<String> SENSITIVE_NAMES =
            new HashSet<>(
                    Arrays.asList(
                            "password",
                            "passwd",
                            "pwd",
                            "token",
                            "accesstoken",
                            "refreshtoken",
                            "authorization",
                            "cookie",
                            "secret",
                            "secretkey",
                            "privatekey",
                            "signature",
                            "sign",
                            "sessionkey",
                            "code",
                            "cdk",
                            "accesskey",
                            "apikey",
                            "sessionid",
                            "credential",
                            "credentials",
                            "secretaccesskey",
                            "cdkcode",
                            "jwt",
                            "jwttoken",
                            "encryptdata",
                            "encrypteddata",
                            "ciphertext"));
    private final ObjectMapper mapper;

    /**
     * 创建当前数据模型的无参实例。
     */
    public RequestLogFormatter() {
        // 创建独立日志映射器，避免日志规则修改应用消息转换器。
        mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        SimpleModule module = new SimpleModule();
        module.setSerializerModifier(
                new BeanSerializerModifier() {

                    /**
                     * 补充日志序列化器的动态属性排除规则。
                     *
                     * @param config 应用配置
                     * @param bean 对象的序列化元信息
                     * @param builder 序列化器构建器
                     * @return 应用动态属性排除规则后的序列化构建器
                     */
                    @Override
                    public BeanSerializerBuilder updateBuilder(
                            SerializationConfig config,
                            BeanDescription bean,
                            BeanSerializerBuilder builder) {
                        if (bean.findAnyGetter() != null
                                && inspect(bean.findAnyGetter(), new HashSet<>())) {
                            builder.setAnyGetter(null);
                        }

                        return builder;
                    }

                    /**
                     * 过滤日志字段并安装按本次调用属性判断的序列化规则。
                     *
                     * @param config 应用配置
                     * @param bean 对象的序列化元信息
                     * @param properties 模块配置
                     * @return 安装按请求排除逻辑后的属性写入器列表
                     */
                    @Override
                    public List<BeanPropertyWriter> changeProperties(
                            SerializationConfig config,
                            BeanDescription bean,
                            List<BeanPropertyWriter> properties) {
                        // 按属性元信息收集名称和别名，先剔除明确隐藏字段。
                        List<BeanPropertyWriter> result = new ArrayList<>();

                        for (BeanPropertyWriter property : properties) {
                            Set<String> names =
                                    new HashSet<>(Collections.singleton(property.getName()));
                            boolean hidden =
                                    property.getAnnotation(NoRequestLoggingField.class) != null;
                            for (BeanPropertyDefinition definition : bean.findProperties()) {
                                if (definition.getName().equals(property.getName())) {
                                    names.add(definition.getInternalName());
                                    hidden |=
                                            inspect(definition.getField(), names)
                                                    || inspect(definition.getGetter(), names);
                                }
                            }
                            if (hidden
                                    || names.stream()
                                            .anyMatch(RequestLogFormatter::isSensitiveName)) {
                                continue;
                            }
                            result.add(
                                    new BeanPropertyWriter(property) {

                                        /**
                                         * 按本次日志排除配置决定是否写出当前属性。
                                         *
                                         * @param value 待处理的值
                                         * @param generator JSON 输出器
                                         * @param provider 当前序列化上下文
                                         * @throws Exception 当前操作无法完成时抛出
                                         */
                                        @Override
                                        public void serializeAsField(
                                                Object value,
                                                JsonGenerator generator,
                                                SerializerProvider provider)
                                                throws Exception {
                                            // 每次序列化从当前上下文读取排除名称，避免并发请求串用缓存。
                                            List<String> excluded =
                                                    (List<String>)
                                                            provider.getAttribute("excludedNames");
                                            boolean omit =
                                                    excluded != null
                                                            && names.stream()
                                                                    .anyMatch(
                                                                            name ->
                                                                                    excluded.stream()
                                                                                            .anyMatch(
                                                                                                    name
                                                                                                            ::equalsIgnoreCase));

                                            if (! omit) {
                                                super.serializeAsField(value, generator, provider);
                                            }
                                        }

                                    });
                        }

                        return result;
                    }

                });

        // 对文件、流和二进制值统一安装隐藏标记规则。
        hide(module, InputStream.class);
        hide(module, Reader.class);
        hide(module, InputStreamSource.class);
        hide(module, MultipartFile.class);
        hide(module, ServletRequest.class);
        hide(module, ServletResponse.class);
        hide(module, StreamingResponseBody.class);
        hide(module, ResponseBodyEmitter.class);
        hide(module, byte[].class);
        mapper.registerModule(module);
    }

    /**
     * 生成日志文本，根字符串及无法序列化的对象使用固定标记。
     *
     * @param value 待记录对象
     * @param excludedNames 需要排除的字段名称
     * @param maxLength 输出长度上限
     * @return 日志副本
     */
    public String format(Object value, List<String> excludedNames, int maxLength) {
        // 根文本缺少字段语义，使用整体隐藏标记。
        if (value instanceof CharSequence || value instanceof Character) {
            return "[文本内容已隐藏]";
        }

        // 仅处理序列化副本，失败时返回固定标记。
        try {
            JsonNode tree =
                    mapper.readTree(
                            mapper.writer()
                                    .withAttribute("excludedNames", excludedNames)
                                    .writeValueAsString(value));
            if (tree.isTextual()) {
                return "[文本内容已隐藏]";
            }
            removeFields(tree, excludedNames);
            String text = mapper.writeValueAsString(tree).replaceAll("[\\r\\n\\t]+", " ");
            int limit = maxLength > 0 ? maxLength : 20000;
            return text.length() > limit ? text.substring(0, limit) + "...[已截断]" : text;
        } catch (Exception | StackOverflowError e) {
            return "[内容无法记录]";
        }
    }

    /**
     * 判断字段名是否属于默认排除的凭证字段。
     *
     * @param name 目标名称
     * @return 满足上述条件时返回 true，否则返回 false
     */
    public static boolean isSensitiveName(String name) {
        return name != null
                && SENSITIVE_NAMES.contains(
                        name.replace("-", "").replace("_", "").toLowerCase(Locale.ROOT));
    }

    /**
     * 格式化绑定失败后的缓存 JSON，按类型元信息排除字段，避免再次构造业务对象。
     *
     * @param data 已缓存的完整 JSON
     * @param charset 请求字符集
     * @param handler MVC 原始处理方法
     * @param excludedNames 配置排除字段
     * @param maxLength 日志长度上限
     * @return 经过过滤的日志副本或固定标记
     */
    public String formatCachedJson(
            byte[] data,
            Charset charset,
            Object handler,
            List<String> excludedNames,
            int maxLength) {
        // 未解析到 MVC 处理方法时，避免记录无法判定字段语义的正文。
        if (! (handler instanceof HandlerMethod)) {
            return "[请求类型未知]";
        }

        // 从声明类型收集排除名称，避免再次构造业务对象。
        try {
            Set<String> excluded = new HashSet<>();
            if (excludedNames != null) {
                excluded.addAll(excludedNames);
            }
            Set<JavaType> visited = new HashSet<>();
            boolean known = false;
            for (MethodParameter parameter : ((HandlerMethod) handler).getMethodParameters()) {
                if (parameter.hasParameterAnnotation(RequestBody.class)
                        || HttpEntity.class.isAssignableFrom(parameter.getParameterType())) {
                    known = true;
                    JavaType type = mapper.constructType(parameter.getGenericParameterType());
                    if (HttpEntity.class.isAssignableFrom(parameter.getParameterType())) {
                        type = type.containedType(0);
                    }
                    collectExcluded(type, excluded, visited);
                }
            }
            if (! known) {
                return "[请求类型未知]";
            }
            return formatCachedJson(data, charset, new ArrayList<>(excluded), maxLength);
        } catch (Exception | StackOverflowError e) {
            return "[请求体无法记录]";
        }
    }

    /**
     * 格式化完整的 JSON 副本，按通用敏感字段与应用排除名单进行过滤。
     *
     * @param data 已缓存的完整 JSON
     * @param charset 请求字符集
     * @param excludedNames 配置排除字段
     * @param maxLength 日志长度上限
     * @return 经过过滤的日志副本或固定标记
     */
    public String formatCachedJson(
            byte[] data, Charset charset, List<String> excludedNames, int maxLength) {
        try {
            return format(mapper.readTree(new String(data, charset)), excludedNames, maxLength);
        } catch (Exception | StackOverflowError e) {
            return "[请求体无法记录]";
        }
    }

    /**
     * 收集处理方法全部输入类型声明的日志排除名称。
     *
     * @param handler 原始 MVC 方法
     * @param configured 配置排除名称
     * @return 本次请求的排除名称副本
     */
    public List<String> exclusionsForHandler(Object handler, List<String> configured) {
        // 为当前请求创建独立排除集合，再叠加输入类型声明。
        Set<String> excluded = new HashSet<>();

        if (configured != null) {
            excluded.addAll(configured);
        }

        if (handler instanceof HandlerMethod) {
            Set<JavaType> visited = new HashSet<>();
            for (MethodParameter parameter : ((HandlerMethod) handler).getMethodParameters()) {
                collectExcluded(
                        mapper.constructType(parameter.getGenericParameterType()),
                        excluded,
                        visited);
            }
        }

        return new ArrayList<>(excluded);
    }

    /**
     * 收集本请求类型图中的排除名称和别名，缓存副本对敏感注解字段整体排除。
     *
     * @param type 请求类型
     * @param excluded 排除字段集合
     * @param visited 已访问类型
     */
    private void collectExcluded(JavaType type, Set<String> excluded, Set<JavaType> visited) {
        if (type == null || ! visited.add(type)) {
            return;
        }

        if (type.isContainerType()) {
            collectExcluded(type.getContentType(), excluded, visited);
            return;
        }

        Class<?> raw = type.getRawClass();

        if (raw.getName().startsWith("java.") || raw.getName().startsWith("org.springframework.")) {
            return;
        }

        BeanDescription bean = mapper.getDeserializationConfig().introspect(type);
        JsonIgnoreProperties ignoredProperties =
                bean.getClassInfo().getAnnotation(JsonIgnoreProperties.class);

        if (ignoredProperties != null) {
            excluded.addAll(Arrays.asList(ignoredProperties.value()));
        }

        Map<String, Set<String>> names = new HashMap<>();
        Set<String> hidden = new HashSet<>();

        // 同一属性的字段、getter、setter 及构造参数共用排除名称集合。
        for (BeanPropertyDefinition property : bean.findProperties()) {
            String key = property.getInternalName();
            Set<String> aliases = names.computeIfAbsent(key, ignored -> new HashSet<>());
            aliases.add(key);
            aliases.add(property.getName());
            for (AnnotatedMember member :
                    Arrays.asList(
                            property.getField(),
                            property.getGetter(),
                            property.getSetter(),
                            property.getConstructorParameter())) {
                if (inputHidden(member, aliases)) {
                    hidden.add(key);
                }
            }
            collectExcluded(property.getPrimaryType(), excluded, visited);
        }

        // 被 Jackson 完全忽略的成员可能不在属性列表中，仍需检查其名称和输入别名。
        for (AnnotatedField field : bean.getClassInfo().fields()) {
            Set<String> aliases =
                    names.computeIfAbsent(field.getName(), ignored -> new HashSet<>());
            aliases.add(field.getName());
            if (inputHidden(field, aliases)) {
                hidden.add(field.getName());
            }
        }

        for (AnnotatedMethod method : bean.getClassInfo().memberMethods()) {
            String key = method.getName();
            if ((key.startsWith("get") || key.startsWith("set")) && key.length() > 3) {
                key = Introspector.decapitalize(key.substring(3));
            } else if (key.startsWith("is") && key.length() > 2) {
                key = Introspector.decapitalize(key.substring(2));
            }
            Set<String> aliases = names.computeIfAbsent(key, ignored -> new HashSet<>());
            aliases.add(key);
            if (inputHidden(method, aliases)) {
                if (method.hasAnnotation(JsonAnyGetter.class)) {
                    throw new IllegalArgumentException("动态敏感字段无法确定");
                }
                hidden.add(key);
            }
        }

        names.forEach(
                (key, aliases) -> {
                    if (hidden.contains(key)
                            || aliases.stream().anyMatch(RequestLogFormatter::isSensitiveName)) {
                        excluded.addAll(aliases);
                    }
                });

        // 显式输入名称可能把字段与构造参数连接到不同属性定义，传播相交别名的排除规则。
        boolean changed;

        do {
            changed = false;
            for (Set<String> aliases : names.values()) {
                if (aliases.stream().anyMatch(excluded::contains)) {
                    changed |= excluded.addAll(aliases);
                }
            }
        } while (changed);
    }

    /**
     * 检查输入字段的隐藏规则，扁平化模型无法安全还原时使用上层固定标记。
     *
     * @param member 字段或访问方法元信息
     * @param names 属性及输入别名
     * @return 是否需要整体排除属性
     */
    private boolean inputHidden(AnnotatedMember member, Set<String> names) {
        if (member == null) {
            return false;
        }

        JsonUnwrapped unwrapped = member.getAnnotation(JsonUnwrapped.class);
        JSONField json = member.getAnnotation(JSONField.class);

        if (unwrapped != null && unwrapped.enabled() || json != null && json.unwrapped()) {
            throw new IllegalArgumentException("扁平化字段无法安全映射");
        }

        JsonIgnoreProperties contextual = member.getAnnotation(JsonIgnoreProperties.class);

        // 属性级忽略会改变子对象的序列化视图，缓存回退整体隐藏该属性。
        return inspect(member, names)
                || member.hasAnnotation(SensitiveFormat.class)
                || contextual != null && contextual.value().length > 0;
    }

    /**
     * 同时识别字段、getter 以及 FastJSON 的序列化约定。
     *
     * @param member 集合成员
     * @param names 属性名称和序列化别名集合
     * @return 满足上述条件时返回 true，否则返回 false
     */
    private boolean inspect(AnnotatedMember member, Set<String> names) {
        // 字段、getter 和输入别名共用名称集合，隐藏规则按成员声明合并。
        if (member == null) {
            return false;
        }

        JSONField annotation = member.getAnnotation(JSONField.class);

        if (annotation != null && ! annotation.name().isEmpty()) {
            names.add(annotation.name());
        }

        if (annotation != null) {
            names.addAll(Arrays.asList(annotation.alternateNames()));
        }

        JsonAlias aliases = member.getAnnotation(JsonAlias.class);

        if (aliases != null) {
            names.addAll(Arrays.asList(aliases.value()));
        }

        JsonProperty property = member.getAnnotation(JsonProperty.class);

        if (property != null && ! property.value().isEmpty()) {
            names.add(property.value());
        }

        JsonIgnore ignored = member.getAnnotation(JsonIgnore.class);
        return member.getAnnotation(NoRequestLoggingField.class) != null
                || annotation != null && ! annotation.serialize()
                || ignored != null && ignored.value()
                || property != null && property.access() == JsonProperty.Access.WRITE_ONLY;
    }

    /**
     * 遍历日志树并删除配置名称和凭证字段。
     *
     * @param node 待过滤的日志 JSON 节点
     * @param excludedNames 日志排除字段名称
     */
    private void removeFields(JsonNode node, List<String> excludedNames) {
        // 递归过滤对象字段和列表元素，保留其他日志值。
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                boolean excluded =
                        excludedNames != null
                                && excludedNames
                                        .stream()
                                        .anyMatch(name -> field.getKey().equalsIgnoreCase(name));
                if (excluded || isSensitiveName(field.getKey())) {
                    fields.remove();
                } else {
                    removeFields(field.getValue(), excludedNames);
                }
            }
        } else if (node.isArray()) {
            node.forEach(child -> removeFields(child, excludedNames));
        }
    }

    /**
     * 对文件和流仅写入标记，避免读取内容。
     *
     * @param <T> 数据类型
     * @param module 日志 JSON 序列化模块
     * @param type 目标类型
     */
    private <T> void hide(SimpleModule module, Class<T> type) {
        // 为指定资源类型安装固定标记序列化器。
        module.addSerializer(
                type,
                new JsonSerializer<T>() {

                    /**
                     * 使用固定标记替代文件或流内容。
                     *
                     * @param value 待处理的值
                     * @param generator JSON 输出器
                     * @param serializers 当前序列化提供者
                     * @throws IOException 当前操作无法完成时抛出
                     */
                    @Override
                    public void serialize(
                            T value, JsonGenerator generator, SerializerProvider serializers)
                            throws IOException {
                        generator.writeString("[文件或流内容已隐藏]");
                    }

                });
    }

}
