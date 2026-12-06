package com.bandybus.topolib.adapter.forge.v1_7_10.stack;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import java.util.*;
public final class InventoryStackStorageView implements StackStorage {
 private final IInventory inventory;
 public InventoryStackStorageView(IInventory inventory){ if(inventory==null) throw new NullPointerException("inventory"); this.inventory=inventory; }
 public List<ResourceStack> contents(){ Map<String,ResourceStack> m=new LinkedHashMap<String,ResourceStack>(); for(int i=0;i<inventory.getSizeInventory();i++){ ItemStack s=inventory.getStackInSlot(i); if(s==null||s.stackSize<=0) continue; ResourceKey k=keyOf(s); String id=k.id().namespace()+":"+k.id().path(); ResourceStack old=m.get(id); m.put(id,new ResourceStack(k,"",(old==null?0:old.amount())+s.stackSize)); } return new ArrayList<ResourceStack>(m.values()); }
 private static ResourceKey keyOf(ItemStack s){ String n=Item.itemRegistry.getNameForObject(s.getItem()); if(n==null) n="unknown"; int p=n.indexOf(58); String ns=p<0?"forge":n.substring(0,p); String path=p<0?n:n.substring(p+1); return ResourceKey.of(ns,path); }
 public long insert(ResourceStack stack, boolean simulate){ Item item=(Item)Item.itemRegistry.getObject(stack.key().id().namespace()+":"+stack.key().id().path()); if(item==null) return 0; int need=(int)Math.min(stack.amount(),Integer.MAX_VALUE); int moved=0; for(int i=0;i<inventory.getSizeInventory()&&moved<need;i++){ ItemStack s=inventory.getStackInSlot(i); if(s!=null&&s.getItem()==item&&s.stackSize<64){ int n=Math.min(need-moved,64-s.stackSize); if(!simulate){ s.stackSize+=n; inventory.markDirty(); } moved+=n; } else if(s==null){ int n=Math.min(need-moved,64); if(!simulate){ inventory.setInventorySlotContents(i,new ItemStack(item,n)); inventory.markDirty(); } moved+=n; } } return moved; }
 public ResourceStack extract(ResourceKey key,String variant,long max,boolean simulate){ int need=(int)Math.min(max,Integer.MAX_VALUE); int moved=0; for(int i=0;i<inventory.getSizeInventory()&&moved<need;i++){ ItemStack s=inventory.getStackInSlot(i); if(s==null) continue; ResourceKey k=keyOf(s); if(!k.equals(key)) continue; int n=Math.min(need-moved,s.stackSize); if(!simulate){ inventory.decrStackSize(i,n); inventory.markDirty(); } moved+=n; } return new ResourceStack(key,variant==null?"":variant,moved); }
 public boolean valid(){ return true; } public LocalizedText label(){ return LocalizedText.literal("inventory"); }
}