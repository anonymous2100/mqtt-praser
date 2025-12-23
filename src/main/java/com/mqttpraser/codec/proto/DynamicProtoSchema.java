package com.mqttpraser.codec.proto;

import com.google.protobuf.Descriptors;
import com.google.protobuf.Descriptors.DescriptorValidationException;
import com.google.protobuf.DynamicMessage;
import com.google.protobuf.InvalidProtocolBufferException;
import com.mqttpraser.exception.SchemaLoadException;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

/**
 * @author ptma
 */
@Slf4j
public class DynamicProtoSchema {
    private final DynamicSchema dynamicSchema;
    private final Proto proto;

    public DynamicProtoSchema(String protoFilePath) throws SchemaLoadException {
        try {
            proto = ProtoParser.parse(protoFilePath);
            dynamicSchema = getDynamicSchema(proto);
        } catch (Exception e) {
            throw new SchemaLoadException(e.getMessage(), e);
        }
    }

    public String getFilename() {
        return proto.getFilename();
    }

    public DynamicMessage parse(byte[] binary, String messageName) throws ProtoParseException {
        DynamicMessage dynamicMessage = null;
        MessageElement messageElement = null;
        if (messageName != null) {
            try {
                Optional<MessageElement> optionalElement = proto.getMessage(messageName);
                if (optionalElement.isPresent()) {
                    dynamicMessage = tryBuildMessage(messageName, binary);
                    messageElement = optionalElement.get();
                    if (dynamicMessage != null && dynamicMessage.getUnknownFields().asMap().isEmpty()) {
                        messageElement.incrementHitCount();
                    }
                }
            } catch (InvalidProtocolBufferException ignore) {
            }
        }
        if (dynamicMessage == null) {
            for (MessageElement type : proto.getMessages()) {
                try {
                    dynamicMessage = tryBuildMessage(type.getName(), binary);
                    messageElement = type;
                    if (dynamicMessage != null && dynamicMessage.getUnknownFields().asMap().isEmpty()) {
                        messageElement.incrementHitCount();
                        break;
                    }
                } catch (InvalidProtocolBufferException ignore) {
                }
            }
            if (dynamicMessage == null) {
                throw new ProtoParseException("Cannot find proper schema for this protocol buffer message, maybe provide worng schema file");
            }
        }
        return dynamicMessage;
        //Map<String, Object> objectMap = new HashMap<>();
        //dynamicMessage.getAllFields().forEach((k, v) -> {
        //    if (v instanceof ByteString) {
        //        objectMap.put(k.getName(), ((ByteString) v).toByteArray());
        //    } else {
        //        objectMap.put(k.getName(), v);
        //    }
        //});
        //if (dynamicMessage.getAllFields().size() < messageElement.getFields().size()) {
        //    Set<String> fieldSet = dynamicMessage.getAllFields()
        //        .keySet()
        //        .stream()
        //        .map(Descriptors.FieldDescriptor::getName)
        //        .collect(Collectors.toSet());
        //    messageElement.getFields().stream()
        //        .filter(field -> !fieldSet.contains(field.getName()) && field.hasDefault())
        //        .forEach(field -> {
        //            objectMap.put(field.getName(), field.getDefault().convertValue());
        //        });
        //}
        ////清洗：移除所有 Protobuf 内部对象, 确保传给返回的数据里不再包含 Protobuf 内部类型，而是干净的java对象
        //Map<String, Object> cleanMap = (Map<String, Object>) sanitizeProtoObject(objectMap);
        //return cleanMap;
    }

    private DynamicMessage tryBuildMessage(String testName, byte[] binary) throws InvalidProtocolBufferException {
        DynamicMessage.Builder testBuilder = dynamicSchema.newMessageBuilder(testName);
        if (testBuilder == null) {
            return null;
        }
        testBuilder.mergeFrom(binary);
        return testBuilder.build();
    }

    private DynamicSchema getDynamicSchema(Proto proto) throws DescriptorValidationException {
        DynamicSchema.Builder schemaBuilder = DynamicSchema.newBuilder();
        schemaBuilder.setName(proto.getFilename());
        // 安全地设置 package
        String packageName = proto.getPackageName();
        if (packageName != null && !packageName.isEmpty()) {
            schemaBuilder.setPackage(packageName);
        }
        if (!proto.getTypes().isEmpty()) {
            // 使用 LinkedHashMap 保持顺序并去重
            Map<String, MessageElement> uniqueMessages = new LinkedHashMap<>();
            Map<String, EnumElement> uniqueEnums = new LinkedHashMap<>();
            // 收集所有类型，去重
            collectUniqueTypes(proto.getTypes(), uniqueMessages, uniqueEnums, "");
            // 添加所有枚举（过滤空枚举）
            for (EnumElement enumElement : uniqueEnums.values()) {
                try {
                    // 检查枚举是否有值
                    if (enumElement.getConstants() == null || enumElement.getConstants().isEmpty()) {
                        log.warn("Skipping empty enum: {}", enumElement.getName());
                        continue;
                    }
                    schemaBuilder.addEnumDefinition(getEnumDefinition(enumElement));
                } catch (Exception e) {
                    log.warn("Failed to add enum definition: {}", enumElement.getName(), e);
                }
            }
            // 添加所有消息
            for (MessageElement messageElement : uniqueMessages.values()) {
                try {
                    schemaBuilder.addMessageDefinition(getSimpleMessageDefinition(messageElement));
                } catch (Exception e) {
                    log.warn("Failed to add message definition: {}", messageElement.getName(), e);
                }
            }
        }
        return schemaBuilder.build();
    }

    private void collectUniqueTypes(List<TypeElement> types, Map<String, MessageElement> uniqueMessages,
                                    Map<String, EnumElement> uniqueEnums, String parentPath) {
        for (TypeElement element : types) {
            //String fullName = parentPath.isEmpty() ? element.getName() : parentPath + "." + element.getName();
            //这里直接用getName，不用全名，否则会报重复解析错误
            String fullName = element.getName();
            if (element instanceof MessageElement) {
                MessageElement message = (MessageElement) element;
                // 如果已经存在，跳过
                if (!uniqueMessages.containsKey(fullName)) {
                    uniqueMessages.put(fullName, message);
                    // 递归收集嵌套类型
                    if (!message.getNestedElements().isEmpty()) {
                        collectUniqueTypes(message.getNestedElements(), uniqueMessages, uniqueEnums, fullName);
                    }
                }
            } else if (element instanceof EnumElement) {
                // 如果已经存在，跳过
                if (!uniqueEnums.containsKey(fullName)) {
                    uniqueEnums.put(fullName, (EnumElement) element);
                }
            }
        }
    }

    private MessageDefinition getSimpleMessageDefinition(MessageElement message) {
        MessageDefinition.Builder builder = MessageDefinition.newBuilder(message.getName());
        for (FieldElement field : message.getFields()) {
            if (!field.getOptions().isEmpty()) {
                Object defaultValue = OptionElement.findByName(field.getOptions(), "default").getValue();
                String defaultString = getDefault(defaultValue);
                builder.addField(
                    field.getLabel().toString().toLowerCase(Locale.US),
                    field.getType().toString(),
                    field.getName(),
                    field.getTag(),
                    defaultString
                );
            } else {
                builder.addField(
                    field.getLabel().toString().toLowerCase(Locale.US),
                    field.getType().toString(),
                    field.getName(),
                    field.getTag()
                );
            }
        }
        return builder.build();
    }

    private String getDefault(Object defaultValue) {
        String defaultString;
        if (defaultValue instanceof EnumConstantElement) {
            defaultString = ((EnumConstantElement) defaultValue).getName();
        } else {
            defaultString = (String) defaultValue;
        }
        return defaultString;
    }

    private EnumDefinition getEnumDefinition(EnumElement enumType) {
        EnumDefinition.Builder enumBuilder = EnumDefinition.newBuilder(enumType.getName());
        for (EnumConstantElement element : enumType.getConstants()) {
            enumBuilder.addValue(element.getName(), element.getTag());
        }
        return enumBuilder.build();
    }

    public Object convertDynamicMessage(Object obj) {
        if (obj instanceof DynamicMessage) {
            DynamicMessage dm = (DynamicMessage) obj;
            Map<String, Object> map = new LinkedHashMap<>();
            for (Map.Entry<Descriptors.FieldDescriptor, Object> entry : dm.getAllFields().entrySet()) {
                Descriptors.FieldDescriptor fd = entry.getKey();
                Object value = entry.getValue();

                if (fd.isRepeated()) {
                    List<Object> list = new ArrayList<>();
                    if (value instanceof List<?>) {
                        for (Object item : (List<?>) value) {
                            list.add(convertDynamicMessage(item));
                        }
                    }
                    map.put(fd.getName(), list);
                } else {
                    map.put(fd.getName(), convertDynamicMessage(value));
                }
            }
            return map;
        } else if (obj instanceof List<?>) {
            List<Object> newList = new ArrayList<>();
            for (Object item : (List<?>) obj) {
                newList.add(convertDynamicMessage(item));
            }
            return newList;
        } else {
            // 基本类型直接返回
            return obj;
        }
    }

    public Object sanitizeProtoObject(Object obj) {
        if (obj == null) {
            return null;
        }
        // 如果是 DynamicMessage，转为 Map
        if (obj instanceof DynamicMessage) {
            DynamicMessage message = (DynamicMessage) obj;
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<Descriptors.FieldDescriptor, Object> entry : message.getAllFields().entrySet()) {
                Descriptors.FieldDescriptor field = entry.getKey();
                Object value = entry.getValue();
                if (field.isRepeated()) {
                    // repeated 字段：转为 List
                    List<Object> list = new ArrayList<>();
                    if (value instanceof List<?>) {
                        for (Object item : (List<?>) value) {
                            list.add(sanitizeProtoObject(item));
                        }
                    }
                    result.put(field.getName(), list);
                } else {
                    // 单值字段
                    result.put(field.getName(), sanitizeProtoObject(value));
                }
            }
            return result;
        }
        // 如果是 List，递归处理每个元素
        if (obj instanceof List<?>) {
            List<?> list = (List<?>) obj;
            List<Object> newList = new ArrayList<>(list.size());
            for (Object item : list) {
                newList.add(sanitizeProtoObject(item));
            }
            return newList;
        }
        // 其他类型（String, Integer, Long, Boolean, byte[], etc.）直接返回
        return obj;
    }
}
