package com.bandybus.topolib.adapter.forge.v1_7_10.stack;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;

import java.util.ArrayList;
import java.util.List;

/** 同一个方块实体上同时存在物品与流体 capability 时，把两个视图合成一个。 */
public final class CombinedStackStorage implements StackStorage {

    private final StackStorage items;
    private final StackStorage fluids;
    private final LocalizedText label;

    public CombinedStackStorage(StackStorage items, StackStorage fluids, LocalizedText label) {
        this.items = items;
        this.fluids = fluids;
        this.label = label == null ? LocalizedText.literal("container") : label;
    }

    @Override
    public List<ResourceStack> contents() {
        List<ResourceStack> result = new ArrayList<ResourceStack>();
        if (items != null) {
            result.addAll(items.contents());
        }
        if (fluids != null) {
            result.addAll(fluids.contents());
        }
        return result;
    }

    @Override
    public long insert(ResourceStack stack, boolean simulate) {
        if (items != null) {
            long accepted = items.insert(stack, simulate);
            if (accepted > 0L) {
                return accepted;
            }
        }
        return fluids == null ? 0L : fluids.insert(stack, simulate);
    }

    @Override
    public ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate) {
        if (items != null) {
            ResourceStack taken = items.extract(key, variant, maxAmount, simulate);
            if (taken.amount() > 0L) {
                return taken;
            }
        }
        return fluids == null
                ? new ResourceStack(key, variant, 0L)
                : fluids.extract(key, variant, maxAmount, simulate);
    }

    @Override
    public boolean valid() {
        return (items == null || items.valid()) && (fluids == null || fluids.valid());
    }

    @Override
    public LocalizedText label() {
        return label;
    }
}
