package dev.hudinfo.hud;

import com.mojang.blaze3d.platform.cursor.CursorType;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.PointerOptions;
import dev.hudinfo.mixin.CursorTypeAccess;
import dev.hudinfo.ui.ConfigScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLPixels;
import org.lwjgl.sdl.SDLSurface;
import org.lwjgl.system.MemoryStack;

/** Window-local cursor presentation only. Native input coordinates and dispatch are untouched. */
public final class MenuCursor {
    public static final boolean FOREIGN = java.util.stream.Stream.of("customcursor", "custom_cursor")
        .anyMatch(FabricLoader.getInstance()::isModLoaded);
    private CursorType transparent;
    private long handle;
    private boolean selected, pressed;
    private com.google.gson.JsonObject draftSnapshot;
    private PointerOptions draftView;
    public void pressed(boolean value) { pressed=value; }

    public static boolean supported(Screen screen, HudInfoClient app) {
        if(screen==null)return false;
        if(screen instanceof ConfigScreen||screen instanceof dev.hudinfo.ui.StudioScaleOwner)return true;
        if(screen.getClass()==net.minecraft.client.gui.screens.TitleScreen.class
                ||screen.getClass()==net.minecraft.client.gui.screens.PauseScreen.class
                ||screen.getClass()==net.minecraft.client.gui.screens.ConfirmScreen.class)return true;
        return app.inventoryInfo()!=null&&app.inventoryInfo().supports(screen);
    }
    private boolean allowed(Minecraft client,HudInfoClient app) {
        var screen=client.gui==null?null:client.gui.screen();
        if(FOREIGN||!client.getWindow().isFocused()||!app.configs().current().enabled||!supported(screen,app))return false;
        // Carried stacks, including JEI/native drag, keep the original cursor and item overlay.
        if(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> c&&!c.getMenu().getCarried().isEmpty())return false;
        return true;
    }
    private PointerOptions view(Minecraft client,HudInfoClient app) {
        var screen=client.gui.screen();
        var draft=screen instanceof dev.hudinfo.ui.StudioScaleOwner owner?owner.studioDraft():screen instanceof ConfigScreen config?config.draft():null;
        if(draft!=null){
            var section=PointerOptions.section(draft,PointerOptions.CURSOR);
            if(draftView==null||!java.util.Objects.equals(draftSnapshot,section)){
                draftSnapshot=section==null?null:section.deepCopy();draftView=PointerOptions.read(draft,PointerOptions.CURSOR);
            }
            return draftView;
        }
        return app.menuPointer(client);
    }
    public CursorType resolve(CursorType original,Minecraft client,HudInfoClient app) {
        if((original!=CursorType.DEFAULT&&original!=com.mojang.blaze3d.platform.cursor.CursorTypes.ARROW&&original!=com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND)||!allowed(client,app)){selected=false;return original;}
        var o=view(client,app);
        if(o.shape()==PointerOptions.Shape.VANILLA&&o.visible()){selected=false;return original;}
        if(transparent==null)create();
        selected=transparent!=null;
        return selected?transparent:original;
    }
    private void create(){
        try(var memory=MemoryStack.stackPush()){
            var pixels=memory.calloc(4);
            var surface=SDLSurface.SDL_CreateSurfaceFrom(1,1,SDLPixels.SDL_PIXELFORMAT_RGBA32,pixels,4);
            if(surface==null)return;
            try{handle=SDLMouse.SDL_CreateColorCursor(surface,0,0);}finally{SDLSurface.SDL_DestroySurface(surface);}
            if(handle!=0)transparent=CursorTypeAccess.hudinfo$create("ArchUI window cursor",handle);
        }
    }
    public void tick(Minecraft client,HudInfoClient app){if(!allowed(client,app)||(view(client,app).shape()==PointerOptions.Shape.VANILLA&&view(client,app).visible()))restore();}
    public void restore(){if(handle!=0&&SDLMouse.SDL_GetCursor()==handle)CursorType.DEFAULT.select();selected=false;pressed=false;}
    public void close(){restore();if(handle!=0)SDLMouse.SDL_DestroyCursor(handle);handle=0;transparent=null;draftView=null;draftSnapshot=null;}
    public long handle(){return handle;}
    public boolean selected(){return selected;}
    public void draw(Minecraft client,HudInfoClient app,Screen screen,GuiGraphicsExtractor g,int mx,int my){
        if(!selected||!allowed(client,app)||client.gui.screen()!=screen)return;
        var o=view(client,app);if(!o.visible()||o.shape()==PointerOptions.Shape.VANILLA)return;
        boolean hover=screen.children().stream().anyMatch(v->v.isMouseOver(mx,my));
        sample(g,mx,my,o,pressed?o.pressed():hover?o.hover():o.color());
    }
    public static int hotspot(PointerOptions.Shape shape,int size){return shape==PointerOptions.Shape.ARROW?0:size/2;}
    public static int mask(PointerOptions.Shape shape,int x,int y,int size){
        if(shape==PointerOptions.Shape.ARROW){int edge=Math.min(y,size-y-1);if(x>edge||y>=size-1)return 0;return x==0||x==edge?1:2;}
        int dx=x-size/2,dy=y-size/2,r=size/2-1;
        if(shape==PointerOptions.Shape.DIAMOND){int d=Math.abs(dx)+Math.abs(dy);return d>r?0:d>=r-1?1:2;}
        if(shape==PointerOptions.Shape.DOT){int d=dx*dx+dy*dy,rad=Math.max(2,size/6);return d>rad*rad?0:d>(rad-1)*(rad-1)?1:2;}
        int d=dx*dx+dy*dy;return d>r*r||d<(r-3)*(r-3)?0:d>(r-1)*(r-1)?1:2;
    }
    public static void sample(GuiGraphicsExtractor g,int x,int y,PointerOptions o){sample(g,x,y,o,o.color());}
    public static void sample(GuiGraphicsExtractor g,int x,int y,PointerOptions o,String color){
        if(o.shape()==PointerOptions.Shape.VANILLA)return;
        int size=(int)Math.round(16*o.size()),hot=hotspot(o.shape(),size);
        int fill=dev.hudinfo.theme.ThemeStyle.argb(color,o.opacity()),edge=dev.hudinfo.theme.ThemeStyle.argb("16141C",o.opacity());
        // Coalesce horizontal runs; no texture allocation or native cursor recreation per frame.
        for(int dy=0;dy<size;dy++){int dx=0;while(dx<size){int v=mask(o.shape(),dx,dy,size),start=dx++;while(dx<size&&mask(o.shape(),dx,dy,size)==v)dx++;if(v!=0)g.fill(x+start-hot,y+dy-hot,x+dx-hot,y+dy-hot+1,v==1&&o.outline()?edge:fill);}}
    }
}
