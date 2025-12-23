package com.mqttpraser.codec.proto;

import cn.hutool.core.io.FileUtil;
import lombok.Getter;
import lombok.Setter;

import java.util.*;
import java.util.stream.Collectors;

@Getter
public class Proto {
    public static final int MIN_TAG_VALUE = 1;
    public static final int MAX_TAG_VALUE = (1 << 29) - 1; // 536,870,911
    public static final int RESERVED_TAG_VALUE_START = 19000;
    public static final int RESERVED_TAG_VALUE_END = 19999;

    private String filename;
    @Setter
    private String packageName;
    @Setter
    private Syntax syntax;

    private final List<String> dependencies = new ArrayList<>();
    private final List<String> publicDependencies = new ArrayList<>();
    private final List<TypeElement> types = new ArrayList<>();
    private final List<ServiceElement> services = new ArrayList<>();
    private final List<ExtendElement> extendDeclarations = new ArrayList<>();
    private final List<OptionElement> options = new ArrayList<>();

    public Proto(String filename) {
        this.filename = filename;
    }

    public String getFilename() {
        return FileUtil.getName(filename);
    }

    public void addDependency(String dependency) {
        dependencies.add(Element.checkNotNull(dependency, "dependency"));
    }

    public void addPublicDependency(String dependency) {
        publicDependencies.add(Element.checkNotNull(dependency, "dependency"));
    }

    public void addType(TypeElement type) {
        addType(type, false);
    }

    public void addType(TypeElement type, Boolean sort) {
        if (types.size() == 0) {
            types.add(type);
        } else {
            Iterator<TypeElement> it = types.iterator();
            while (it.hasNext()) {
                TypeElement typeElement = it.next();
                if (typeElement.getName().equals(type.getName())) {
                    it.remove();
                }
            }
            types.add(type);
        }
        if (sort) {
            Collections.sort(types, Comparator.comparing(typeElement -> typeElement.getClass().getSimpleName()));
        }
    }

    public Optional<TypeElement> findType(String name) {
        return types.stream().filter(element -> element.getName().equals(name)).findFirst();
    }

    public void addService(ServiceElement service) {
        services.add(Element.checkNotNull(service, "service"));
    }

    public void addExtendDeclaration(ExtendElement extend) {
        extendDeclarations.add(Element.checkNotNull(extend, "extend"));
    }

    public void addOption(OptionElement option) {
        options.add(Element.checkNotNull(option, "option"));
    }

    public List<MessageElement> getMessages() {
        return types.stream().filter(e -> e instanceof MessageElement).map(e -> (MessageElement) e).sorted(Comparator.comparingInt(MessageElement::getHitCount).reversed()).collect(Collectors.toList());
    }

    public Optional<MessageElement> getMessage(String name) {
        return types.stream().filter(e -> e instanceof MessageElement).map(e -> (MessageElement) e).filter(element -> element.getName().equals(name)).findFirst();
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("Proto {\n");
        sb.append("  filename: '").append(filename).append("'\n");
        sb.append("  packageName: '").append(packageName != null ? packageName : "(null)").append("'\n");
        sb.append("  syntax: ").append(syntax != null ? syntax : "(null)").append("\n");
        // 输出依赖
        if (!dependencies.isEmpty()) {
            sb.append("  dependencies: [\n");
            for (String dep : dependencies) {
                sb.append("    '").append(dep).append("',\n");
            }
            sb.append("  ]\n");
        } else {
            sb.append("  dependencies: []\n");
        }
        //公共依赖
        if (!publicDependencies.isEmpty()) {
            sb.append("  publicDependencies: [\n");
            for (String pubDep : publicDependencies) {
                sb.append("    '").append(pubDep).append("',\n");
            }
            sb.append("  ]\n");
        } else {
            sb.append("  publicDependencies: []\n");
        }
        // 输出类型
        if (!types.isEmpty()) {
            sb.append("  types: [\n");
            for (TypeElement type : types) {
                sb.append("    ").append(typeToString(type)).append(",\n");
            }
            sb.append("  ]\n");
        } else {
            sb.append("  types: []\n");
        }
        // 输出服务
        if (!services.isEmpty()) {
            sb.append("  services: [\n");
            for (ServiceElement service : services) {
                sb.append("    ").append(serviceToString(service)).append(",\n");
            }
            sb.append("  ]\n");
        } else {
            sb.append("  services: []\n");
        }
        // 输出扩展声明
        if (!extendDeclarations.isEmpty()) {
            sb.append("  extendDeclarations: [\n");
            for (ExtendElement extend : extendDeclarations) {
                sb.append("    ").append(extendToString(extend)).append(",\n");
            }
            sb.append("  ]\n");
        } else {
            sb.append("  extendDeclarations: []\n");
        }
        // 输出选项
        if (!options.isEmpty()) {
            sb.append("  options: [\n");
            for (OptionElement option : options) {
                sb.append("    ").append(optionToString(option)).append(",\n");
            }
            sb.append("  ]\n");
        } else {
            sb.append("  options: []\n");
        }
        sb.append("}");
        return sb.toString();
    }

    private String typeToString(TypeElement type) {
        if (type instanceof MessageElement) {
            MessageElement msg = (MessageElement) type;
            StringBuilder sb = new StringBuilder();
            sb.append("MessageElement{name='").append(msg.getName()).append("'");
            sb.append(", fields=").append(msg.getFields().size());
            sb.append(", nestedElements=").append(msg.getNestedElements().size());
            sb.append(", hitCount=").append(msg.getHitCount());
            sb.append("}");
            return sb.toString();
        } else if (type instanceof EnumElement) {
            EnumElement enumElem = (EnumElement) type;
            StringBuilder sb = new StringBuilder();
            sb.append("EnumElement{name='").append(enumElem.getName()).append("'");
            sb.append(", constants=").append(enumElem.getConstants().size());
            if (enumElem.getConstants().isEmpty()) {
                sb.append(" (EMPTY!)");
            }
            sb.append("}");
            return sb.toString();
        } else {
            return type.getClass().getSimpleName() + "{name='" + type.getName() + "'}";
        }
    }

    private String serviceToString(ServiceElement service) {
        StringBuilder sb = new StringBuilder();
        sb.append("ServiceElement{name='").append(service.getName()).append("'");
        sb.append(", rpcs=").append(service.getRpcs().size());  // 使用 getRpcs() 而不是 getMethods()
        sb.append("}");
        return sb.toString();
    }

    private String extendToString(ExtendElement extend) {
        StringBuilder sb = new StringBuilder();
        sb.append("ExtendElement{name='").append(extend.getName()).append("'");
        sb.append(", fields=").append(extend.getFields().size());
        sb.append("}");
        return sb.toString();
    }

    private String optionToString(OptionElement option) {
        StringBuilder sb = new StringBuilder();
        sb.append("OptionElement{name='").append(option.getName()).append("'");
        sb.append(", value=").append(option.getValue());
        sb.append("}");
        return sb.toString();
    }
}
