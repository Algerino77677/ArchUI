package dev.hudinfo.block;
import java.util.*;import net.minecraft.network.chat.Component;import net.minecraft.tags.BlockTags;import net.minecraft.world.item.*;import net.minecraft.world.level.block.state.BlockState;import net.minecraft.world.level.GameType;
/** Uses synchronized tags and current native Tool rules. Never promises actual loot or mining speed. */
public final class ToolRequirements {
 private ToolRequirements(){}
 private static net.minecraft.network.chat.MutableComponent text(String key,Object...args){return Component.translatable("hudinfo.block.tool."+key,args);}
 public static List<Component> rows(BlockState state,ItemStack main,GameType mode,boolean playerCorrect,boolean restricted){
  if(!state.requiresCorrectToolForDrops())return List.of();var rows=new ArrayList<Component>();
  String tool=state.is(BlockTags.MINEABLE_WITH_PICKAXE)?"pickaxe":state.is(BlockTags.MINEABLE_WITH_AXE)?"axe":state.is(BlockTags.MINEABLE_WITH_SHOVEL)?"shovel":state.is(BlockTags.MINEABLE_WITH_HOE)?"hoe":null;
  // A verified minimum already includes the tool type.
  if("pickaxe".equals(tool)){
   Item minimum=state.is(BlockTags.NEEDS_DIAMOND_TOOL)?Items.DIAMOND_PICKAXE:state.is(BlockTags.NEEDS_IRON_TOOL)?Items.IRON_PICKAXE:state.is(BlockTags.NEEDS_STONE_TOOL)?Items.STONE_PICKAXE:null;
   List<Item> standard=List.of(Items.WOODEN_PICKAXE,Items.GOLDEN_PICKAXE,Items.STONE_PICKAXE,Items.COPPER_PICKAXE,Items.IRON_PICKAXE,Items.DIAMOND_PICKAXE,Items.NETHERITE_PICKAXE);
   if(minimum!=null){int index=standard.indexOf(minimum);boolean coherent=true;for(int i=0;i<standard.size();i++)coherent&=new ItemStack(standard.get(i)).isCorrectToolForDrops(state)==(i>=index);if(coherent)rows.add(text("standard",new ItemStack(minimum).getHoverName()));}
  }
  if(tool!=null&&rows.isEmpty())rows.add(text("type",text(tool)));
  if(mode==GameType.CREATIVE)rows.add(text("creative"));else if(mode==GameType.SPECTATOR)rows.add(text("spectator"));else if(restricted)rows.add(text("restricted"));else{
   boolean correct=playerCorrect&&main.isCorrectToolForDrops(state);
   rows.add(text(correct?"correct":main.isEmpty()?"empty":"incorrect").withColor(correct?0x7ee787:0xffab66));
  }
  return List.copyOf(rows);
 }
}
