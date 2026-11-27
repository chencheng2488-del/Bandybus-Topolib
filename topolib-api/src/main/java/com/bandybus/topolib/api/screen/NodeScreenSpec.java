package com.bandybus.topolib.api.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一种节点在界面上暴露的表单规格。
 *
 * <p>节点类型自己声明，通用界面按声明渲染——加一种节点不用再写一个 Screen。
 * 这条是从两个附属里各 491 行的重复界面推出来的：那两个文件方法级完全同构，
 * 差别只有格式化函数的名字。</p>
 */
public final class NodeScreenSpec {

    /** 空规格：只显示运行状态页，没有设置页。 */
    public static final NodeScreenSpec EMPTY = builder().build();

    private final List<FieldSpec> fields;
    private final ScreenSkin skin;

    private NodeScreenSpec(List<FieldSpec> fields, ScreenSkin skin) {
        this.fields = fields;
        this.skin = skin;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 皮肤；未配置时是 {@link ScreenSkin#DEFAULT}（纯色面板）。 */
    public ScreenSkin skin() {
        return skin;
    }

    public List<FieldSpec> fields() {
        return fields;
    }

    public boolean isEmpty() {
        return fields.isEmpty();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof NodeScreenSpec
                && fields.equals(((NodeScreenSpec) other).fields)
                && skin.equals(((NodeScreenSpec) other).skin);
    }

    @Override
    public int hashCode() {
        return 31 * fields.hashCode() + skin.hashCode();
    }

    @Override
    public String toString() {
        return "NodeScreenSpec" + fields;
    }

    /** 构造器。字段顺序就是界面上的显示顺序。 */
    public static final class Builder {

        private final List<FieldSpec> fields = new ArrayList<FieldSpec>();
        private ScreenSkin skin = ScreenSkin.DEFAULT;

        private Builder() {
        }

        public Builder field(FieldSpec field) {
            if (field == null) {
                throw new NullPointerException("field 不能为 null");
            }
            // 三连字段会展开成三个键，重复检查要按展开后的键做，
            // 否则 rangeX 与 triple("range") 会同时存在而没人发现。
            for (int i = 0; i < fields.size(); i++) {
                for (String existing : fields.get(i).keys()) {
                    if (field.keys().contains(existing)) {
                        throw new IllegalArgumentException("字段 key 重复：" + existing);
                    }
                }
            }
            fields.add(field);
            return this;
        }

        public Builder fields(FieldSpec... specs) {
            for (int i = 0; i < specs.length; i++) {
                field(specs[i]);
            }
            return this;
        }

        public Builder skin(ScreenSkin value) {
            if (value == null) {
                throw new NullPointerException("skin 不能为 null");
            }
            this.skin = value;
            return this;
        }

        public NodeScreenSpec build() {
            return new NodeScreenSpec(Collections.unmodifiableList(
                    new ArrayList<FieldSpec>(fields)), skin);
        }
    }
}
