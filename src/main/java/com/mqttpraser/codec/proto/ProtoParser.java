package com.mqttpraser.codec.proto;

import cn.hutool.core.io.FileUtil;

import java.io.File;
import java.util.*;

import static com.mqttpraser.codec.proto.OptionElement.Kind;
import static com.mqttpraser.codec.proto.OptionElement.of;
import static com.mqttpraser.codec.proto.Syntax.PROTO2;
import static com.mqttpraser.codec.proto.Syntax.PROTO3;

public final class ProtoParser {
    private final String filename;
    private final char[] data;
    private final Proto proto;
    private int pos;
    private int line;
    private int lineStart;
    private String packageName;
    private String prefix = "";

    public ProtoParser(String filename, char[] data) {
        this.filename = filename;
        this.data = data;
        this.proto = new Proto(filename);
    }

    public static Proto parse(String file) {
        return parse(new File(file));
    }

    public static Proto parse(File file) {
        return new ProtoParser(file.getName(), FileUtil.readUtf8String(file).toCharArray()).readProtoFile();
    }

    public Proto readProtoFile() {
        // 第一阶段：收集所有类型定义
        while (true) {
            String documentation = readDocumentation();
            if (pos == data.length) {
                break;
            }
            // 只收集消息和枚举定义，不解析字段
            if (peekChar() == ';') {
                pos++;
                continue;
            }
            String label = readWord();
            if ("message".equals(label)) {
                String name = readName();
                MessageElement messageElement = MessageElement.of(name, prefix + name, documentation);
                proto.addType(messageElement);  // 提前注册消息类型
                if (readChar() != '{') {
                    throw unexpected("expected '{'");
                }
                // 跳过整个消息体
                int braceCount = 1;
                while (braceCount > 0 && pos < data.length) {
                    char c = data[pos++];
                    if (c == '{') {
                        braceCount++;
                    } else if (c == '}') {
                        braceCount--;
                    } else if (c == '\n') {
                        newline();
                    }
                }
            } else if ("enum".equals(label)) {
                String name = readName();
                EnumElement enumElement = EnumElement.of(name, prefix + name, documentation);
                proto.addType(enumElement);  // 提前注册枚举类型
                if (readChar() != '{') {
                    throw unexpected("expected '{'");
                }
                // 跳过整个枚举体
                int braceCount = 1;
                while (braceCount > 0 && pos < data.length) {
                    char c = data[pos++];
                    if (c == '{') {
                        braceCount++;
                    } else if (c == '}') {
                        braceCount--;
                    } else if (c == '\n') {
                        newline();
                    }
                }
            } else {
                // 跳过其他声明
                skipDeclaration();
            }
        }
        // 重置位置，开始第二阶段解析
        pos = 0;
        line = 0;
        lineStart = 0;
        // 第二阶段：完整解析
        while (true) {
            String documentation = readDocumentation();
            if (pos == data.length) {
                return proto;
            }
            Object declaration = readDeclaration(documentation, Context.FILE);
            if (declaration instanceof TypeElement) {
                proto.addType((TypeElement) declaration);
            } else if (declaration instanceof ServiceElement) {
                proto.addService((ServiceElement) declaration);
            } else if (declaration instanceof OptionElement) {
                proto.addOption((OptionElement) declaration);
            } else if (declaration instanceof ExtendElement) {
                proto.addExtendDeclaration((ExtendElement) declaration);
            }
        }
    }

    private void skipDeclaration() {
        // 跳过当前声明直到分号或大括号结束
        while (pos < data.length) {
            char c = data[pos++];
            if (c == ';') {
                break;
            } else if (c == '{') {
                // 跳过代码块
                int braceCount = 1;
                while (braceCount > 0 && pos < data.length) {
                    c = data[pos++];
                    if (c == '{') {
                        braceCount++;
                    } else if (c == '}') {
                        braceCount--;
                    } else if (c == '\n') {
                        newline();
                    }
                }
                break;
            } else if (c == '\n') {
                newline();
            }
        }
    }

    private Object readDeclaration(String documentation, Context context) {
        if (peekChar() == ';') {
            pos++;
            return null;
        }
        String label = readWord();
        if ("package".equals(label)) {
            if (!context.permitsPackage()) {
                throw unexpected("'package' in " + context);
            }
            if (packageName != null) {
                throw unexpected("too many package names");
            }
            packageName = readName();
            proto.setPackageName(packageName);
            prefix = packageName + ".";
            if (readChar() != ';') {
                throw unexpected("expected ';'");
            }
            return null;
        } else if ("import".equals(label)) {
            if (!context.permitsImport()) {
                throw unexpected("'import' in " + context);
            }
            String importString = readString();
            if ("public".equals(importString)) {
                proto.addPublicDependency(readString());
            } else {
                proto.addDependency(importString);
            }
            if (readChar() != ';') {
                throw unexpected("expected ';'");
            }
            return null;
        } else if ("syntax".equals(label)) {
            if (!context.permitsSyntax()) {
                throw unexpected("'syntax' in " + context);
            }
            if (readChar() != '=') {
                throw unexpected("expected '='");
            }
            String syntax = readQuotedString();
            if ("proto2".equals(syntax)) {
                proto.setSyntax(PROTO2);
            } else if ("proto3".equals(syntax)) {
                proto.setSyntax(PROTO3);
            } else {
                throw unexpected("'syntax' must be 'proto2' or 'proto3'. Found: " + syntax);
            }
            if (readChar() != ';') {
                throw unexpected("expected ';'");
            }
            return null;
        } else if ("option".equals(label)) {
            OptionElement result = readOption('=');
            if (readChar() != ';') {
                throw unexpected("expected ';'");
            }
            return result;
        } else if ("message".equals(label)) {
            return readMessage(documentation);
        } else if ("enum".equals(label)) {
            return readEnumElement(documentation);
        } else if ("service".equals(label)) {
            return readService(documentation);
        } else if ("extend".equals(label)) {
            return readExtend(documentation);
        } else if ("rpc".equals(label)) {
            if (!context.permitsRpc()) {
                throw unexpected("'rpc' in " + context);
            }
            return readRpc(documentation);
        } else if ("required".equals(label) || "optional".equals(label) || "repeated".equals(label)) {
            if (!context.permitsField()) {
                throw unexpected("fields must be nested");
            }
            FieldElement.Label labelEnum = FieldElement.Label.valueOf(label.toUpperCase(Locale.US));
            return readField(documentation, labelEnum, null);
        } else if ("oneof".equals(label)) {
            if (!context.permitsOneOf()) {
                throw unexpected("'oneof' must be nested in message");
            }
            return readOneOf(documentation);
        } else if ("extensions".equals(label)) {
            if (!context.permitsExtensions()) {
                throw unexpected("'extensions' must be nested");
            }
            return readExtensions(documentation);
        } else if (context == Context.ENUM) {
            if (readChar() != '=') {
                throw unexpected("expected '='");
            }
            EnumConstantElement enumConstantElement = EnumConstantElement.of(label, readInt(), tryAppendTrailingDocumentation(documentation));
            if (peekChar() == '[') {
                readChar();
                while (true) {
                    enumConstantElement.addOption(readOption('='));
                    char c = readChar();
                    if (c == ']') {
                        break;
                    }
                    if (c != ',') {
                        throw unexpected("Expected ',' or ']");
                    }
                }
            }
            if (readChar() != ';') {
                throw unexpected("expected ';'");
            }
            return enumConstantElement.validate();
        } else if (context == Context.MESSAGE && isDataType(label)) {
            FieldElement.Label labelEnum = FieldElement.Label.OPTIONAL;
            return readField(documentation, labelEnum, label);
        } else {
            throw unexpected("unexpected label: " + label);
        }
    }

    private MessageElement readMessage(String documentation) {
        String name = readName();
        MessageElement messageElement = MessageElement.of(name, prefix + name, documentation);
        // 关键修复：在解析消息体之前先注册消息类型
        // 这样嵌套类型可以被引用
        proto.addType(messageElement);
        String previousPrefix = prefix;
        prefix = prefix + name + ".";
        if (readChar() != '{') {
            throw unexpected("expected '{'");
        }
        while (true) {
            String nestedDocumentation = readDocumentation();
            if (peekChar() == '}') {
                pos++;
                break;
            }
            Object declared = readDeclaration(nestedDocumentation, Context.MESSAGE);
            if (declared instanceof FieldElement) {
                messageElement.addField((FieldElement) declared);
            } else if (declared instanceof OneOfElement) {
                messageElement.addOneOf((OneOfElement) declared);
            } else if (declared instanceof TypeElement) {
                messageElement.addType((TypeElement) declared);
            } else if (declared instanceof ExtensionsElement) {
                messageElement.addExtensions((ExtensionsElement) declared);
            } else if (declared instanceof OptionElement) {
                messageElement.addOption((OptionElement) declared);
            } else if (declared instanceof ExtendElement) {
                proto.addExtendDeclaration((ExtendElement) declared);
            }
        }
        prefix = previousPrefix;
        return messageElement.validate();
    }

    private ExtendElement readExtend(String documentation) {
        String name = readName();
        String qualifiedName = name;
        if (!name.contains(".") && packageName != null) {
            qualifiedName = packageName + "." + name;
        }
        ExtendElement extendElement = ExtendElement.of(name, qualifiedName, documentation);
        if (readChar() != '{') {
            throw unexpected("expected '{'");
        }
        while (true) {
            String nestedDocumentation = readDocumentation();
            if (peekChar() == '}') {
                pos++;
                break;
            }
            Object declared = readDeclaration(nestedDocumentation, Context.EXTEND);
            if (declared instanceof FieldElement) {
                extendElement.addField((FieldElement) declared);
            }
        }
        return extendElement.validate();
    }

    private ServiceElement readService(String documentation) {
        String name = readName();
        ServiceElement element = ServiceElement.of(name, prefix + name, documentation);
        if (readChar() != '{') {
            throw unexpected("expected '{'");
        }
        while (true) {
            String rpcDocumentation = readDocumentation();
            if (peekChar() == '}') {
                pos++;
                break;
            }
            Object declared = readDeclaration(rpcDocumentation, Context.SERVICE);
            if (declared instanceof RpcElement) {
                element.addRpc((RpcElement) declared);
            } else if (declared instanceof OptionElement) {
                element.addOption((OptionElement) declared);
            }
        }
        return element.validate();
    }

    private EnumElement readEnumElement(String documentation) {
        String name = readName();
        EnumElement enumElement = EnumElement.of(name, prefix + name, documentation);
        // 同样在解析枚举体之前先注册枚举类型
        proto.addType(enumElement);
        if (readChar() != '{') {
            throw unexpected("expected '{'");
        }
        while (true) {
            String valueDocumentation = readDocumentation();
            if (peekChar() == '}') {
                pos++;
                break;
            }
            Object declared = readDeclaration(valueDocumentation, Context.ENUM);
            if (declared instanceof EnumConstantElement) {
                enumElement.addConstant((EnumConstantElement) declared);
            } else if (declared instanceof OptionElement) {
                enumElement.addOption((OptionElement) declared);
            }
        }
        return enumElement.validate();
    }

    private FieldElement readField(String documentation, FieldElement.Label label, String type) {
        DataType dataType;
        if (type == null) {
            dataType = readDataType();
        } else {
            dataType = toDataType(type);
        }
        String name = readName();
        if (readChar() != '=') {
            throw unexpected("expected '='");
        }
        int tag = readInt();
        FieldElement fieldElement = FieldElement.of(label, dataType, name, tag, tryAppendTrailingDocumentation(documentation));
        if (peekChar() == '[') {
            pos++;
            while (true) {
                fieldElement.addOption(readOption('='));
                char c = peekChar();
                if (c == ']') {
                    pos++;
                    break;
                } else if (c == ',') {
                    pos++;
                }
            }
        }
        if (readChar() != ';') {
            throw unexpected("expected ';'");
        }
        return fieldElement.validate();
    }

    private OneOfElement readOneOf(String documentation) {
        String name = readName();
        OneOfElement oneOfElement = OneOfElement.of(name, documentation);
        if (readChar() != '{') {
            throw unexpected("expected '{'");
        }
        while (true) {
            String nestedDocumentation = readDocumentation();
            if (peekChar() == '}') {
                pos++;
                break;
            }
            oneOfElement.addField(readField(nestedDocumentation, FieldElement.Label.ONE_OF, null));
        }
        return oneOfElement.validate();
    }

    private ExtensionsElement readExtensions(String documentation) {
        int start = readInt();
        int end = start;
        if (peekChar() != ';') {
            if (!"to".equals(readWord())) {
                throw unexpected("expected ';' or 'to'");
            }
            String s = readWord();
            if ("max".equals(s)) {
                end = Proto.MAX_TAG_VALUE;
            } else {
                end = Integer.parseInt(s);
            }
        }
        if (readChar() != ';') {
            throw unexpected("expected ';'");
        }
        return ExtensionsElement.of(start, end, documentation);
    }

    private OptionElement readOption(char keyValueSeparator) {
        boolean isExtension = (peekChar() == '[');
        boolean isParenthesized = (peekChar() == '(');
        String name = readName();
        if (isExtension) {
            name = "[" + name + "]";
        }
        String subName = null;
        char c = readChar();
        if (c == '.') {
            subName = readName();
            c = readChar();
        }
        if (c != keyValueSeparator) {
            throw unexpected("expected '" + keyValueSeparator + "' in option");
        }
        OptionKindAndValue kindAndValue = readKindAndValue();
        Kind kind = kindAndValue.kind();
        Object value = kindAndValue.value();
        if (subName != null) {
            value = of(subName, kind, value);
            kind = Kind.OPTION;
        }
        return of(name, kind, value, isParenthesized);
    }

    public static class OptionKindAndValue {
        private final Kind kind;
        private final Object value;

        public OptionKindAndValue(Kind kind, Object value) {
            this.kind = kind;
            this.value = value;
        }

        static OptionKindAndValue of(Kind kind, Object value) {
            return new OptionKindAndValue(kind, value);
        }

        public Kind kind() {
            return kind;
        }

        public Object value() {
            return value;
        }
    }

    private OptionKindAndValue readKindAndValue() {
        char peeked = peekChar();
        if (peeked == '{') {
            return OptionKindAndValue.of(Kind.MAP, readMap('{', '}', ':'));
        } else if (peeked == '[') {
            return OptionKindAndValue.of(Kind.LIST, readList());
        } else if (peeked == '"') {
            return OptionKindAndValue.of(Kind.STRING, readString());
        } else {
            if (Character.isDigit(peeked) || peeked == '-') {
                return OptionKindAndValue.of(Kind.NUMBER, readWord());
            }
            String word = readWord();
            if ("true".equals(word)) {
                return OptionKindAndValue.of(Kind.BOOLEAN, "true");
            } else if ("false".equals(word)) {
                return OptionKindAndValue.of(Kind.BOOLEAN, "false");
            } else {
                return OptionKindAndValue.of(Kind.ENUM, word);
            }
        }
    }

    private Map<String, Object> readMap(char openBrace, char closeBrace, char keyValueSeparator) {
        if (readChar() != openBrace) {
            throw new AssertionError();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        while (true) {
            if (peekChar() == closeBrace) {
                pos++;
                return result;
            }
            OptionElement option = readOption(keyValueSeparator);
            String name = option.getName();
            Object value = option.getValue();
            if (value instanceof OptionElement) {
                Map<String, Object> nested = (Map<String, Object>) result.get(name);
                if (nested == null) {
                    nested = new LinkedHashMap<>();
                    result.put(name, nested);
                }
                OptionElement valueOption = (OptionElement) value;
                nested.put(valueOption.getName(), valueOption.getValue());
            } else {
                Object previous = result.get(name);
                if (previous == null) {
                    result.put(name, value);
                } else if (previous instanceof List) {
                    addToList((List<Object>) previous, value);
                } else {
                    List<Object> newList = new ArrayList<>();
                    newList.add(previous);
                    addToList(newList, value);
                    result.put(name, newList);
                }
            }
            if (peekChar() == ',') {
                pos++;
            }
        }
    }

    private void addToList(List<Object> list, Object value) {
        if (value instanceof List) {
            list.addAll((List<?>) value);
        } else {
            list.add(value);
        }
    }

    private List<Object> readList() {
        if (readChar() != '[') {
            throw new AssertionError();
        }
        List<Object> result = new ArrayList<>();
        while (true) {
            if (peekChar() == ']') {
                pos++;
                return result;
            }
            result.add(readKindAndValue().value());
            char c = peekChar();
            if (c == ',') {
                pos++;
            } else if (c != ']') {
                throw unexpected("expected ',' or ']'");
            }
        }
    }

    private RpcElement readRpc(String documentation) {
        RpcElement rpcElement = RpcElement.of(readName(), documentation);
        if (readChar() != '(') {
            throw unexpected("expected '('");
        }
        DataType requestType = readDataType();
        if (!(requestType instanceof DataType.NamedType)) {
            throw unexpected("expected message but was " + requestType);
        }
        rpcElement.setRequestType((DataType.NamedType) requestType);
        if (readChar() != ')') {
            throw unexpected("expected ')'");
        }
        if (!"returns".equals(readWord())) {
            throw unexpected("expected 'returns'");
        }
        if (readChar() != '(') {
            throw unexpected("expected '('");
        }
        DataType responseType = readDataType();
        if (!(responseType instanceof DataType.NamedType)) {
            throw unexpected("expected message but was " + responseType);
        }
        rpcElement.setResponseType((DataType.NamedType) responseType);
        if (readChar() != ')') {
            throw unexpected("expected ')'");
        }
        if (peekChar() == '{') {
            pos++;
            while (true) {
                String rpcDocumentation = readDocumentation();
                if (peekChar() == '}') {
                    pos++;
                    break;
                }
                Object declared = readDeclaration(rpcDocumentation, Context.RPC);
                if (declared instanceof OptionElement) {
                    rpcElement.addOption((OptionElement) declared);
                }
            }
        } else if (readChar() != ';') {
            throw unexpected("expected ';'");
        }
        return rpcElement.validate();
    }

    private char readChar() {
        char result = peekChar();
        pos++;
        return result;
    }

    private char peekChar() {
        skipWhitespace(true);
        if (pos == data.length) {
            throw unexpected("unexpected end of file");
        }
        return data[pos];
    }

    private String readString() {
        skipWhitespace(true);
        return peekChar() == '"' ? readQuotedString() : readWord();
    }

    private String readQuotedString() {
        if (readChar() != '"') {
            throw new AssertionError();
        }
        StringBuilder result = new StringBuilder();
        while (pos < data.length) {
            char c = data[pos++];
            if (c == '"') {
                return result.toString();
            }
            if (c == '\\') {
                if (pos == data.length) {
                    throw unexpected("unexpected end of file");
                }
                c = data[pos++];
                switch (c) {
                    case 'a':
                        c = 0x7;
                        break;
                    case 'b':
                        c = '\b';
                        break;
                    case 'f':
                        c = '\f';
                        break;
                    case 'n':
                        c = '\n';
                        break;
                    case 'r':
                        c = '\r';
                        break;
                    case 't':
                        c = '\t';
                        break;
                    case 'v':
                        c = 0xb;
                        break;
                    case 'x':
                    case 'X':
                        c = readNumericEscape(16, 2);
                        break;
                    case '0':
                    case '1':
                    case '2':
                    case '3':
                    case '4':
                    case '5':
                    case '6':
                    case '7':
                        --pos;
                        c = readNumericEscape(8, 3);
                        break;
                    default:
                        // do nothing
                        break;
                }
            }
            result.append(c);
            if (c == '\n') {
                newline();
            }
        }
        throw unexpected("unterminated string");
    }

    private char readNumericEscape(int radix, int len) {
        int value = -1;
        for (int endPos = Math.min(pos + len, data.length); pos < endPos; pos++) {
            int digit = hexDigit(data[pos]);
            if (digit == -1 || digit >= radix) {
                break;
            }
            if (value < 0) {
                value = digit;
            } else {
                value = value * radix + digit;
            }
        }
        if (value < 0) {
            throw unexpected("expected a digit after \\x or \\X");
        }
        return (char) value;
    }

    private int hexDigit(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        } else if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        } else if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        } else {
            return -1;
        }
    }

    private String readName() {
        String optionName;
        char c = peekChar();
        if (c == '(') {
            pos++;
            optionName = readWord();
            if (readChar() != ')') {
                throw unexpected("expected ')'");
            }
        } else if (c == '[') {
            pos++;
            optionName = readWord();
            if (readChar() != ']') {
                throw unexpected("expected ']'");
            }
        } else {
            optionName = readWord();
        }
        return optionName;
    }

    private DataType readDataType() {
        return toDataType(readWord());
    }

    private DataType toDataType(String name) {
        if ("map".equals(name)) {
            if (readChar() != '<') {
                throw unexpected("expected '<'");
            }
            DataType keyType = readDataType();
            if (readChar() != ',') {
                throw unexpected("expected ','");
            }
            DataType valueType = readDataType();
            if (readChar() != '>') {
                throw unexpected("expected '>'");
            }
            return DataType.MapType.create(keyType, valueType);
        } else if ("any".equals(name)) {
            return DataType.ScalarType.ANY;
        } else if ("bool".equals(name)) {
            return DataType.ScalarType.BOOL;
        } else if ("bytes".equals(name)) {
            return DataType.ScalarType.BYTES;
        } else if ("double".equals(name)) {
            return DataType.ScalarType.DOUBLE;
        } else if ("float".equals(name)) {
            return DataType.ScalarType.FLOAT;
        } else if ("fixed32".equals(name)) {
            return DataType.ScalarType.FIXED32;
        } else if ("fixed64".equals(name)) {
            return DataType.ScalarType.FIXED64;
        } else if ("int32".equals(name)) {
            return DataType.ScalarType.INT32;
        } else if ("int64".equals(name)) {
            return DataType.ScalarType.INT64;
        } else if ("sfixed32".equals(name)) {
            return DataType.ScalarType.SFIXED32;
        } else if ("sfixed64".equals(name)) {
            return DataType.ScalarType.SFIXED64;
        } else if ("sint32".equals(name)) {
            return DataType.ScalarType.SINT32;
        } else if ("sint64".equals(name)) {
            return DataType.ScalarType.SINT64;
        } else if ("string".equals(name)) {
            return DataType.ScalarType.STRING;
        } else if ("uint32".equals(name)) {
            return DataType.ScalarType.UINT32;
        } else if ("uint64".equals(name)) {
            return DataType.ScalarType.UINT64;
        } else {
            return DataType.NamedType.create(name);
        }
    }

    private boolean isDataType(String label) {
        // 检查基本数据类型
        if ("map".equals(label) || "any".equals(label) || "bool".equals(label) || "bytes".equals(label) ||
            "double".equals(label) || "float".equals(label) || "fixed32".equals(label) || "fixed64".equals(label) ||
            "int32".equals(label) || "int64".equals(label) || "sfixed32".equals(label) || "sfixed64".equals(label) ||
            "sint32".equals(label) || "sint64".equals(label) || "string".equals(label) || "uint32".equals(label) ||
            "uint64".equals(label)) {
            return true;
        } else {
            // 检查全局类型
            if (proto.findType(label).isPresent()) {
                return true;
            }
            // 检查当前消息中的嵌套类型（需要添加这个逻辑）
            // 由于当前消息已经注册，proto.findType 应该能找到它
            return false;
        }
    }

    private String readWord() {
        skipWhitespace(true);
        int start = pos;
        while (pos < data.length) {
            char c = data[pos];
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || (c == '_') || (c == '-') || (c == '.')) {
                pos++;
            } else {
                break;
            }
        }
        if (start == pos) {
            throw unexpected("expected a word");
        }
        return new String(data, start, pos - start);
    }

    private int readInt() {
        String tag = readWord();
        try {
            int radix = 10;
            if (tag.startsWith("0x") || tag.startsWith("0X")) {
                tag = tag.substring("0x".length());
                radix = 16;
            }
            return Integer.valueOf(tag, radix);
        } catch (Exception e) {
            throw unexpected("expected an integer but was " + tag);
        }
    }

    private String readDocumentation() {
        String result = null;
        while (true) {
            skipWhitespace(false);
            if (pos == data.length || data[pos] != '/') {
                return result != null ? result : "";
            }
            String comment = readComment();
            result = (result == null) ? comment : (result + "\n" + comment);
        }
    }

    private String readComment() {
        if (pos == data.length || data[pos] != '/') {
            throw new AssertionError();
        }
        pos++;
        int commentType = pos < data.length ? data[pos++] : -1;
        if (commentType == '*') {
            StringBuilder result = new StringBuilder();
            boolean startOfLine = true;
            for (; pos + 1 < data.length; pos++) {
                char c = data[pos];
                if (c == '*' && data[pos + 1] == '/') {
                    pos += 2;
                    return result.toString().trim();
                }
                if (c == '\n') {
                    result.append('\n');
                    newline();
                    startOfLine = true;
                } else if (!startOfLine) {
                    result.append(c);
                } else if (c == '*') {
                    if (data[pos + 1] == ' ') {
                        pos += 1;
                    }
                    startOfLine = false;
                } else if (!Character.isWhitespace(c)) {
                    result.append(c);
                    startOfLine = false;
                }
            }
            throw unexpected("unterminated comment");
        } else if (commentType == '/') {
            if (pos < data.length && data[pos] == ' ') {
                pos += 1;
            }
            int start = pos;
            while (pos < data.length) {
                char c = data[pos++];
                if (c == '\n') {
                    newline();
                    break;
                }
            }
            return new String(data, start, pos - 1 - start);
        } else {
            throw unexpected("unexpected '/'");
        }
    }

    private String tryAppendTrailingDocumentation(String documentation) {
        while (pos < data.length) {
            char c = data[pos];
            if (c == ' ' || c == '\t') {
                pos++;
            } else if (c == '/') {
                pos++;
                break;
            } else {
                return documentation;
            }
        }
        if (pos == data.length || (data[pos] != '/' && data[pos] != '*')) {
            pos--;
            throw unexpected("expected '//' or '/*'");
        }
        boolean isStar = data[pos] == '*';
        pos++;
        if (pos < data.length && data[pos] == ' ') {
            pos++;
        }
        int start = pos;
        int end;
        if (isStar) {
            while (true) {
                if (pos == data.length || data[pos] == '\n') {
                    throw unexpected("trailing comment must be closed on the same line");
                }
                if (data[pos] == '*' && pos + 1 < data.length && data[pos + 1] == '/') {
                    end = pos - 1;
                    pos += 2;
                    break;
                }
                pos++;
            }
            while (pos < data.length) {
                char c = data[pos++];
                if (c == '\n') {
                    newline();
                    break;
                }
                if (c != ' ' && c != '\t') {
                    throw unexpected("no syntax may follow trailing comment");
                }
            }
        } else {
            while (true) {
                if (pos == data.length) {
                    end = pos - 1;
                    break;
                }
                char c = data[pos++];
                if (c == '\n') {
                    newline();
                    end = pos - 2;
                    break;
                }
            }
        }
        while (end > start && (data[end] == ' ' || data[end] == '\t')) {
            end--;
        }
        if (end == start) {
            return documentation;
        }
        String trailingDocumentation = new String(data, start, end - start + 1);
        if (documentation.isEmpty()) {
            return trailingDocumentation;
        }
        return documentation + '\n' + trailingDocumentation;
    }

    private void skipWhitespace(boolean skipComments) {
        while (pos < data.length) {
            char c = data[pos];
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                pos++;
                if (c == '\n') {
                    newline();
                }
            } else if (skipComments && c == '/') {
                readComment();
            } else {
                break;
            }
        }
    }

    private void newline() {
        line++;
        lineStart = pos;
    }

    private int column() {
        return pos - lineStart + 1;
    }

    private int line() {
        return line + 1;
    }

    private ProtoParseException unexpected(String message) {
        throw new ProtoParseException(String.format("Syntax error in %s at %d:%d: %s", filename, line(), column(), message));
    }

    enum Context {
        FILE, MESSAGE, ENUM, RPC, EXTEND, SERVICE;

        public boolean permitsPackage() {
            return this == FILE;
        }

        public boolean permitsSyntax() {
            return this == FILE;
        }

        public boolean permitsImport() {
            return this == FILE;
        }

        public boolean permitsField() {
            return this == MESSAGE || this == EXTEND;
        }

        public boolean permitsExtensions() {
            return this != FILE;
        }

        public boolean permitsRpc() {
            return this == SERVICE;
        }

        public boolean permitsOneOf() {
            return this == MESSAGE;
        }
    }
}
