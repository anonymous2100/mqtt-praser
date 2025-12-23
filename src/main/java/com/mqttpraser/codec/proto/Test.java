package com.mqttpraser.codec.proto;

import com.google.protobuf.DynamicMessage;
import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.util.JsonFormat;

/**
 * @author lh2
 * @version 1.0
 * @description:
 * @date 2025-12-03 11:57
 */
public class Test {
    public static void main(String[] args) throws InvalidProtocolBufferException {
        String protoFile = "D:\\0_WorkFiles\\proto\\CamData.proto";
        String hexString = "080112023031185F20DF93ECFDC2322A0B43542D4B5A512D30322D32320B43542D4B5A512D30322D323A0C0893C3899501109EC7F7C3044A3B08DEDA0110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C08F2C0899501109AE7F7C30458E4A8017A0808B40110C203182288010A4A3A08B5DF0110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C08A1BE8995011085E8F7C304588E387A0808B40110C203182288010A4A3B0894E00110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C08DDC289950110CFE8F7C3045892B6017A0808B40110C203182288010A4A3A0883E10110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C0882AE89950110F1AEF7C30458D5267A0808B40110C203182288010A4A3A089FE10110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C08FAAF89950110B9AEF7C30458F7227A0808AC0210E80718388801194A3A08B9E10110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C0883AA89950110DEABF7C30458AA247A0808B40110C203182288010A4A3E08D2E10110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C08B3B4899501108BB1F7C30450E30258BA93017A0808B40110C203182288010A4A3A08FEE10110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C08B6C08995011085EEF7C30458A4537A0808B40110C203182288010A4A3E088FE20110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C08F8C489950110B6EFF7C30450CD0158B5BD017A0808B40110C203182288010A4A3B0891E20110011806220B43542D4B5A512D30322D3228DF93ECFDC2323A0C08BFC289950110EBEEF7C30458FCAC017A0808B40110C203182288010A";
        byte[] data = parseHex(hexString);
        //Proto proto = ProtoParser.parse(protoFile);
        DynamicProtoSchema dynamicSchema = new DynamicProtoSchema(protoFile);
        DynamicMessage dynamicMessage = dynamicSchema.parse(data, "payload");
        String json = JsonFormat.printer().print(dynamicMessage);
        System.out.println(json);
    }

    // 将字节数组转换为十六进制字符串的工具方法
    public static String bytesToHex(byte[] bytes, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(bytes.length, length); i++) {
            sb.append(String.format("%02X ", bytes[i]));
            if ((i + 1) % 100 == 0) {
                sb.append("\n");
            }
        }
        return sb.toString();
    }

    public static byte[] parseHex(String hexString) {
        int length = hexString.length();
        if (length % 2 != 0) {
            throw new IllegalArgumentException("Invalid hexadecimal string: length must be even");
        }
        byte[] data = new byte[length / 2];
        for (int i = 0; i < length; i += 2) {
            data[i / 2] = (byte) (((hexCharToValue(hexString.charAt(i)) & 0xFF) << 4) | (hexCharToValue(hexString.charAt(i + 1)) & 0xFF));
        }
        return data;
    }

    private static int hexCharToValue(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        } else if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        } else if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        } else {
            throw new IllegalArgumentException("Invalid hexadecimal character: " + c);
        }
    }

}
