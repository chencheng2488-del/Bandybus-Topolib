package com.bandybus.topolib.adapter.forge.v1_7_10.stack;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraftforge.fluids.*;
import net.minecraftforge.common.util.ForgeDirection;
import java.util.*;
public final class FluidStackStorageView implements StackStorage {
 private final IFluidHandler handler;
 public FluidStackStorageView(IFluidHandler handler){ if(handler==null) throw new NullPointerException("handler"); this.handler=handler; }
 public List<ResourceStack> contents(){ List<ResourceStack> out=new ArrayList<ResourceStack>(); FluidTankInfo[] infos=handler.getTankInfo(ForgeDirection.UNKNOWN); if(infos==null) return out; for(FluidTankInfo i:infos){ if(i.fluid!=null&&i.fluid.amount>0) out.add(new ResourceStack(keyOf(i.fluid.getFluid()),"",i.fluid.amount)); } return out; }
 private static ResourceKey keyOf(Fluid f){ return ResourceKey.of("forge",f.getName()); }
 public long insert(ResourceStack stack, boolean simulate){ Fluid f=FluidRegistry.getFluid(stack.key().id().path()); if(f==null) return 0; int n=(int)Math.min(stack.amount(),Integer.MAX_VALUE); return handler.fill(ForgeDirection.UNKNOWN,new FluidStack(f,n),!simulate); }
 public ResourceStack extract(ResourceKey key,String variant,long max,boolean simulate){ Fluid f=FluidRegistry.getFluid(key.id().path()); if(f==null) return new ResourceStack(key,variant==null?"":variant,0); int n=(int)Math.min(max,Integer.MAX_VALUE); FluidStack d=handler.drain(ForgeDirection.UNKNOWN,new FluidStack(f,n),!simulate); return new ResourceStack(key,variant==null?"":variant,d==null?0:d.amount); }
 public boolean valid(){ return true; } public LocalizedText label(){ return LocalizedText.literal("fluid tank"); }
}