package com.mqttpraser.codec.impl;

import com.google.protobuf.DynamicMessage;
import com.google.protobuf.util.JsonFormat;
import com.mqttpraser.codec.DynamicCodecSupport;
import com.mqttpraser.codec.proto.DynamicProtoSchema;
import com.mqttpraser.codec.proto.MappingField;
import com.mqttpraser.exception.CodecException;
import com.mqttpraser.exception.SchemaLoadException;
import com.mqttpraser.util.TopicUtil;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * @author ptma
 */
@Slf4j
public class ProtobufCodecSupport extends JsonCodecSupport implements DynamicCodecSupport {

    private final static String[] SCHEMA_FILE_EXTENSIONS = new String[]{"proto"};
    private static final List<MappingField> MAPPING_FIELDS = Arrays.asList(
        MappingField.of("topic", "MappingFieldTopic", 70),
        MappingField.of("name", "ProtobufMessageName", 30)
    );

    private final String name;
    private final boolean instantiated;
    private final List<Map<String, String>> mappings;
    private String protoFile = null;
    private DynamicProtoSchema dynamicProtoSchema;

    public ProtobufCodecSupport() {
        this.name = "Protobuf";
        this.mappings = Collections.emptyList();
        this.instantiated = false;
    }

    ProtobufCodecSupport(String name, String protoFile, List<Map<String, String>> mappings) throws SchemaLoadException {
        this.name = name;
        this.protoFile = protoFile;
        this.mappings = mappings;
        this.dynamicProtoSchema = new DynamicProtoSchema(this.protoFile);
        this.instantiated = true;
    }

    @Override
    public ProtobufCodecSupport newDynamicInstance(String name, String schemaFile, List<Map<String, String>> mappings) throws SchemaLoadException {
        return new ProtobufCodecSupport(name, schemaFile, mappings);
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public boolean isInstantiated() {
        return instantiated;
    }

    @Override
    public String getSchemaFile() {
        return protoFile;
    }

    @Override
    public String[] getSchemaFileExtensions() {
        return SCHEMA_FILE_EXTENSIONS;
    }

    @Override
    public boolean mappable() {
        return true;
    }

    @Override
    public List<MappingField> getMappings() {
        return MAPPING_FIELDS;
    }

    @Override
    public String toString(String topic, byte[] payload) {
        try {
            DynamicMessage dynamicMessage;
            if (mappings != null && !mappings.isEmpty()) {
                String mappingMessage = mappings.stream().filter(map -> TopicUtil.match(map.get("topic"), topic))
                    .map(map -> map.get("name"))
                    .findFirst()
                    .orElse(null);
                dynamicMessage = dynamicProtoSchema.parse(payload, mappingMessage);
            } else {
                dynamicMessage = dynamicProtoSchema.parse(payload, null);
            }
            return JsonFormat.printer().print(dynamicMessage);
        } catch (Exception e) {
            log.error(e.getMessage());
            return new String(payload, StandardCharsets.UTF_8);
        }
    }

    @Override
    public byte[] toPayload(String topic, String json) throws CodecException {
        throw new CodecException("Protobuf encoding is not supported.");
    }
}
