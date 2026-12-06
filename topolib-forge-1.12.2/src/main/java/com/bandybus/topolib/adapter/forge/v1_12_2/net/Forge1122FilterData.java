package com.bandybus.topolib.adapter.forge.v1_12_2.net;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 过滤规则的网络文本格式：每项逗号分隔。 */
public final class Forge1122FilterData {

    public final String allowTypes;
    public final String denyTypes;
    public final String allowResources;
    public final String denyResources;
    public final String allowDimensions;
    public final String denyDimensions;
    public final String allowOwners;
    public final String denyOwners;

    public Forge1122FilterData(String allowTypes, String denyTypes,
                               String allowResources, String denyResources,
                               String allowDimensions, String denyDimensions,
                               String allowOwners, String denyOwners) {
        this.allowTypes = safe(allowTypes);
        this.denyTypes = safe(denyTypes);
        this.allowResources = safe(allowResources);
        this.denyResources = safe(denyResources);
        this.allowDimensions = safe(allowDimensions);
        this.denyDimensions = safe(denyDimensions);
        this.allowOwners = safe(allowOwners);
        this.denyOwners = safe(denyOwners);
    }

    public static Forge1122FilterData fromSpec(NodeFilterSpec spec) {
        return new Forge1122FilterData(
                join(spec.allowTypes()), join(spec.denyTypes()),
                join(spec.allowResources()), join(spec.denyResources()),
                join(spec.allowDimensions()), join(spec.denyDimensions()),
                join(spec.allowOwners()), join(spec.denyOwners()));
    }

    /** 解析失败返回 null；服务端不能把坏规则写进存档。 */
    public NodeFilterSpec toSpec() {
        try {
            NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
            for (String value : split(allowTypes)) {
                builder.allowType(TypeId.parse(value));
            }
            for (String value : split(denyTypes)) {
                builder.denyType(TypeId.parse(value));
            }
            for (String value : split(allowResources)) {
                builder.allowResource(ResourceKey.of(TypeId.parse(value)));
            }
            for (String value : split(denyResources)) {
                builder.denyResource(ResourceKey.of(TypeId.parse(value)));
            }
            for (String value : split(allowDimensions)) {
                builder.allowDimension(TypeId.parse(value));
            }
            for (String value : split(denyDimensions)) {
                builder.denyDimension(TypeId.parse(value));
            }
            for (String value : split(allowOwners)) {
                builder.allowOwner(UUID.fromString(value));
            }
            for (String value : split(denyOwners)) {
                builder.denyOwner(UUID.fromString(value));
            }
            return builder.build();
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String join(Iterable<?> values) {
        StringBuilder builder = new StringBuilder();
        for (Object value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static List<String> split(String text) {
        List<String> result = new ArrayList<String>();
        for (String part : text.split(",")) {
            String value = part.trim();
            if (!value.isEmpty()) {
                result.add(value);
            }
        }
        return result;
    }
}
