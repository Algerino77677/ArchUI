package dev.hudinfo.mixin;

import dev.hudinfo.vanilla.StatusRenderTransaction;
import java.util.*;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.*;

/** Atomic composition is absent from the public GUI API. Only used by opted-in status callbacks. */
@Mixin(GuiRenderState.class)
public abstract class StatusRenderStateMixin implements StatusRenderTransaction {
    @Shadow @Final private List<Object> strata;
    @Shadow private ScreenRectangle lastElementBounds;
    @Shadow @Final private Set<Object> itemModelIdentities;
    @Shadow public abstract void nextStratum();
    public List<?> hudinfo$strata(){return strata;}
    public void hudinfo$append(GuiRenderState prepared){hudinfo$commit(prepared,false);}
    public void hudinfo$appendItems(GuiRenderState prepared){hudinfo$commit(prepared,true);}
    @Unique private void hudinfo$commit(GuiRenderState prepared,boolean items){
        if(prepared==(Object)this)throw new IllegalArgumentException("Cannot append a state to itself");
        // Item strata require the native model identity set as well. Picture renderers retain native ownership.
        if(!items)prepared.forEachItem(v->{throw new IllegalArgumentException("Item state is unsupported");});
        prepared.forEachPictureInPicture(v->{throw new IllegalArgumentException("Picture state is unsupported");});
        var nodes=List.copyOf(((StatusRenderTransaction)prepared).hudinfo$strata());
        Set<Object> added=Set.of();if(items&&!prepared.getItemModelIdentities().isEmpty()){added=new HashSet<>(prepared.getItemModelIdentities());added.removeAll(itemModelIdentities);}
        int start=strata.size();nextStratum();Object tail=strata.removeLast();
        try{itemModelIdentities.addAll(added);strata.addAll(nodes);}catch(RuntimeException ex){while(strata.size()>start)strata.removeLast();itemModelIdentities.removeAll(added);throw ex;}
        finally{strata.add(tail);lastElementBounds=null;}
        // current still points at this empty tail: later vanilla draws remain above the committed group.
    }
}
