package com.bandybus.topolib.forge.v1_19_2.fluid;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 1.20.1 的多流体容器视图。key 默认取流体注册名，variant 取 NBT 字符串。 */
public final class FluidStackStorageView implements StackStorage {

    private final IFluidHandler handler;
    private final Map<String, FluidStack> prototypes = new LinkedHashMap<String, FluidStack>();
    private final Map<String, ResourceKey> prototypeKeys = new LinkedHashMap<String, ResourceKey>();
    private final LocalizedText label;

    public FluidStackStorageView(IFluidHandler handler) {
        this(handler, LocalizedText.literal("fluid container"));
    }

    public FluidStackStorageView(IFluidHandler handler, LocalizedText label) {
        if (handler == null) {
            throw new NullPointerException("handler 不能为 null");
        }
        this.handler = handler;
        this.label = label == null ? LocalizedText.literal("fluid container") : label;
    }

    @Override
    public List<ResourceStack> contents() {
        Map<String, ResourceStack> merged = new LinkedHashMap<String, ResourceStack>();
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack fluid = handler.getFluidInTank(tank);
            if (fluid.isEmpty()) {
                continue;
            }
            ResourceKey key = keyOf(fluid);
            String variant = variantOf(fluid);
            prototypes.put(variant, fluid.copy());
            prototypeKeys.put(variant, key);
            String id = key + "\u0000" + variant;
            ResourceStack previous = merged.get(id);
            merged.put(id, previous == null
                    ? new ResourceStack(key, variant, fluid.getAmount())
                    : previous.withAmount(previous.amount() + fluid.getAmount()));
        }
        return new ArrayList<ResourceStack>(merged.values());
    }

    @Override
    public long insert(ResourceStack stack, boolean simulate) {
        if (stack == null || stack.amount() <= 0L) {
            return 0L;
        }
        FluidStack prototype = prototypes.get(stack.variant());
        if (prototype == null || !stack.key().equals(prototypeKeys.get(stack.variant()))) {
            prototype = materialize(stack);
            if (prototype == null) {
                return 0L;
            }
        }
        FluidStack toInsert = prototype.copy();
        toInsert.setAmount((int) Math.min(stack.amount(), Integer.MAX_VALUE));
        int filled = handler.fill(toInsert, simulate
                ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE);
        return filled;
    }

    @Override
    public ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate) {
        if (key == null || maxAmount <= 0L) {
            return new ResourceStack(key == null ? ResourceKey.of("topolib", "empty") : key,
                    variant == null ? "" : variant, 0L);
        }
        long remaining = maxAmount;
        long extracted = 0L;
        for (int tank = 0; tank < handler.getTanks() && remaining > 0L; tank++) {
            FluidStack fluid = handler.getFluidInTank(tank);
            if (fluid.isEmpty() || !key.equals(keyOf(fluid))
                    || !variantOf(fluid).equals(variant == null ? "" : variant)) {
                continue;
            }
            FluidStack request = fluid.copy();
            request.setAmount((int) Math.min(remaining, Integer.MAX_VALUE));
            FluidStack drained = handler.drain(request, simulate
                    ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE);
            extracted += drained.getAmount();
            remaining -= drained.getAmount();
        }
        return new ResourceStack(key, variant == null ? "" : variant, extracted);
    }

    @Override
    public boolean valid() {
        return true;
    }

    @Override
    public LocalizedText label() {
        return label;
    }

    private static FluidStack materialize(ResourceStack stack) {
        net.minecraft.resources.ResourceLocation id =
                net.minecraft.resources.ResourceLocation.tryParse(stack.key().toString());
        if (id == null) {
            return null;
        }
        Fluid fluid = ForgeRegistries.FLUIDS.getValue(id);
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) {
            return null;
        }
        FluidStack result = new FluidStack(fluid, 1);
        if (!stack.variant().isEmpty()) {
            try {
                result.setTag(net.minecraft.nbt.TagParser.parseTag(stack.variant()));
            } catch (Exception exception) {
                return null;
            }
        }
        return result;
    }

    private static ResourceKey keyOf(FluidStack fluid) {
        var id = ForgeRegistries.FLUIDS.getKey(fluid.getFluid());
        return ResourceKey.of(id.getNamespace(), id.getPath());
    }

    private static String variantOf(FluidStack fluid) {
        CompoundTag tag = fluid.getTag();
        return tag == null ? "" : tag.toString();
    }
}
