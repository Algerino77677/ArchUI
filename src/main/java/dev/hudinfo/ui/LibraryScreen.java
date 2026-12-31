package dev.hudinfo.ui;

import com.google.gson.*;
import dev.hudinfo.config.*;
import dev.hudinfo.studio.*;
import dev.hudinfo.theme.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import java.io.IOException;
import java.util.*;

/** Selection, preview and file commands hosted by Studio. The root draft is the only editor. */
final class LibraryScreen {
    private final StudioScreen studio;
    private String kind="theme",selected,filter="",message="";
    private boolean typing,editor,preview,advanced,problems;
    private int offset,actionOffset,maximum,actionMax;
    private int x1,x2,x3,x4,y1,y2,y3;
    private String commandKind,commandId;
    private HudConfig sample;
    private enum Group{ALL,DARK,LIGHT,FAVORITES,CUSTOM}
    private Group group=Group.ALL;

    LibraryScreen(StudioScreen studio){this.studio=studio;}
    private ContentLibrary library(){return studio.app.library();}
    private HudConfig draft(){return studio.draft;}
    private Component label(String key,Object... args){return Component.translatable("hudinfo.content."+key,args);}
    Component entryName(ContentLibrary.Entry e){
        if(e==null)return label("no_choice");
        if(e.id().equals("builtin:vanilla"))return Component.translatable(ThemeId.VANILLA.translationKey());
        if(e.id().equals("builtin:modern"))return Component.translatable(ThemeId.MODERN.translationKey());
        if(e.id().equals("archui:standard")&&"Standard".equals(e.name()))return label("standard_name");
        for(var p:ApprovedPalettes.ALL)if(e.id().equals("builtin:"+p.id()))return Component.translatable(p.nameKey());
        return Component.literal(e.name());
    }
    Component origin(ContentLibrary.Entry e){
        return label("origin."+e.origin().toLowerCase(Locale.ROOT));
    }
    private Component description(ContentLibrary.Entry e){
        for(var p:ApprovedPalettes.ALL)if(e.id().equals("builtin:"+p.id()))return Component.translatable(p.descriptionKey());
        if(e.id().equals("builtin:vanilla")||e.id().equals("builtin:modern")||
                 e.id().equals("archui:standard")&&e.description().equals("ArchUI Standard"))return label("standard_help");
        return Component.literal(e.description());
    }
    private InterfacePalette palette(ContentLibrary.Entry e){
        if(!e.kind().equals("theme"))return null;
        var p=e.data().getAsJsonObject("palette");
        return new InterfacePalette(p.get("background").getAsString(),p.get("surface").getAsString(),p.get("accent").getAsString(),
            p.get("text").getAsString(),p.get("muted").getAsString(),p.get("line").getAsString());
    }
    boolean editing(){return editor;}
    void editing(boolean value){editor=value;preview=false;typing=false;sample=null;advanced=false;actionOffset=0;}
    boolean previewing(){return preview&&sample!=null;}
    HudConfig sample(){return sample;}
    void invalidate(){sample=null;}
    void chooseKind(String value){
        if(!value.equals(kind)){kind=value;selected=null;filter="";group=Group.ALL;offset=0;}
        editing(false);problems=false;message="";
    }
    private void select(ContentLibrary.Entry e){
        selected=e.id();editing(false);preview=true;problems=false;message="";
        studio.catalogSelect();
    }
    private boolean favorite(String id){
        if(!(draft().uiStudio instanceof JsonObject j)||!(j.get("themeFavorites") instanceof JsonArray a))return false;
        return a.asList().stream().anyMatch(v->v.isJsonPrimitive()&&v.getAsString().equals(id));
    }
    private void toggleFavorite(String id)throws IOException{
        var next=ConfigStore.copy(draft());
        ContentLibrary.favorite(next,id,!favorite(id));
        commit(next,PreviewSession.Intent.EDIT);
    }
    private String active(HudConfig c){
        String ref=ContentLibrary.reference(c,kind);
        if(ref!=null||!kind.equals("theme"))return ref;
        if(InterfacePalette.configured(c)){
            int index=StudioAppearance.presetIndex(c);
            if(index>=0&&index<ApprovedPalettes.ALL.size()){
                var p=ApprovedPalettes.ALL.get(index);
                if(new Gson().toJsonTree(c.customStyle).equals(new Gson().toJsonTree(p.style())))return "builtin:"+p.id();
            }
            return null;
        }
        return c.theme==ThemeId.VANILLA?"builtin:vanilla":c.theme==ThemeId.MODERN?"builtin:modern":null;
    }
    // Editing the menu palette must name the applied theme, even while
    // another entry or a different kind of content is being previewed.
    String appliedThemeName(HudConfig c) {
        String id = ContentLibrary.reference(c, "theme");
        if (id == null || library() == null) return null;
        var entry = library().choice(c, "theme", id);
        return entry == null ? null : entryName(entry).getString();
    }
    private Component current(HudConfig c){
        var id=active(c);
        if(id==null)return Component.translatable(ThemeId.CUSTOM.translationKey());
        var entry=library().choice(c,kind,id);
        return entry==null?label("source_missing"):entryName(entry);
    }
    private boolean matches(ContentLibrary.Entry e){
        if(!entryName(e).getString().toLowerCase(Locale.ROOT).contains(filter.strip().toLowerCase(Locale.ROOT)))return false;
        if(!"theme".equals(kind)||group==Group.ALL)return true;
        if(group==Group.FAVORITES)return favorite(e.id());
        if(group==Group.CUSTOM)return !e.origin().equals("BUILT_IN");
        var p=palette(e);boolean light=(Integer.parseInt(p.background(),16)>>16)>180;
        return group==Group.LIGHT?light:!light;
    }
    private Button button(String key,int x,int y,int w,Component text,Runnable run){
        var b=key.startsWith("row.")?studio.catalogRow(x,y,w,text,run):studio.viewButton(x,y,w,text,run);
        b.setTooltip(Tooltip.create(text));studio.profileControl("content."+key,b);return b;
    }
    void mountThemes(boolean left,boolean right,int x,int top,int w,int rx,int ry,int rw,int bottom){
        x1=x;x2=left?x+w:x;y1=top;y2=bottom;
        String now=active(draft());
        var values=library().choices(draft(),kind).stream().filter(this::matches)
            .sorted(Comparator.comparingInt((ContentLibrary.Entry e)->switch(e.origin()){case "DRAFT"->0;case "LOCAL"->1;default->2;}))
            .toList();
        var e=library().choice(draft(),kind,selected);
        if(e==null||!matches(e)){
            var pick=values.stream().filter(p->p.id().equals(now)).findFirst()
                    .orElse(null);
            selected=pick==null?null:pick.id();
            e=library().choice(draft(),kind,selected);preview=false;sample=null;
        }
        if(preview&&e!=null&&sample==null)try{sample=applied(e);}catch(IOException|RuntimeException ex){failed(ex);}
        if(left){
            int split=(w-3)/2;
            for(int n=0;n<2;n++){
                String tab=n==0?"theme":"style";
                var b=button(tab,x+n*(split+3),top,split,label("tab_"+tab),()->{chooseKind(tab);studio.catalogList();});
                StudioChrome.mark(b,StudioChrome.Role.TAB,kind.equals(tab));
            }
            top+=23;
            var box=studio.studioInput(x,top,w,label("search"));
            box.setHint(label("search"));box.setValue(filter);box.setMaxLength(64);
            box.setResponder(text->{filter=text;offset=0;typing=true;studio.catalogFilter();});
            studio.inspectorWidget(box);studio.profileControl("content.filter",box);
            if(typing){box.moveCursorToEnd(false);studio.focusInspector(box);typing=false;}
            top+=23;
            if(kind.equals("theme")){
                var groupText=Component.translatable("hudinfo.palette.group."+group.name().toLowerCase(Locale.ROOT));
                var b=button("group",x,top,w,groupText,()->{group=Group.values()[(group.ordinal()+1)%Group.values().length];offset=0;studio.catalogList();});
                StudioChrome.mark(b,StudioChrome.Role.SELECT,false);
                top+=23;
            }
            int rh=Math.max(29,dev.hudinfo.theme.NativeTypography.lineHeight(studio.inspectorFont())*2+7);
            int capacity=Math.max(1,(bottom-top)/rh);
            if(values.size()>capacity)capacity=Math.max(1,(bottom-top-22)/rh);
            maximum=Math.max(0,values.size()-capacity);
            offset=Math.clamp(offset,0,maximum);
            if(values.isEmpty())button("none",x,top,w,label("no_choice"),()->{}).active=false;
            for(int i=0;i<capacity&&offset+i<values.size();i++){
                var item=values.get(offset+i);
                var title=entryName(item);
                var badge=origin(item).copy();
                if(favorite(item.id()))badge.append(" ★");
                if(item.id().equals(now))badge.append(" · ").append(label("active_short"));
                var b=button("row."+item.id(),x,top+i*rh,w,title,()->select(item));
                b.setHeight(rh-2);StudioChrome.mark(b,StudioChrome.Role.ROW,item.id().equals(selected));
                StudioChrome.catalog(b,badge,palette(item));
                b.setTooltip(Tooltip.create(title.copy().append(" · ").append(badge).append("\n").append(description(item))));
            }
            if(maximum>0)arrows(false,x,bottom-21,w,offset,maximum);
        }
        if(right&&!editor)actions(e,kind,rx,ry,rw,bottom,true);
        else x3=x4=0;
    }
    private void arrows(boolean right,int x,int y,int w,int position,int max){
        int half=(w-4)/2;
        for(int i=0;i<2;i++){
            boolean up=i==0;
            var b=button((right?"files.":"")+(up?"up":"down"),x+i*(half+4),y,half,
                Component.literal(up?"↑":"↓"),()->shift(right,up?-1:1));
            b.active=up?position>0:position<max;
            b.setTooltip(Tooltip.create(Component.translatable(up?"hudinfo.studio.tree_earlier":"hudinfo.studio.tree_later")));
        }
    }
    private void shift(boolean right,int by){
        if(right)actionOffset=Math.clamp(actionOffset+by,0,actionMax);
        else offset=Math.clamp(offset+by,0,maximum);
        studio.refreshInspector();
    }
    boolean scroll(boolean themes,double x,double y,double amount){
        if(amount==0)return false;
        boolean right=x>=x3&&x<x4&&y>=y3&&y<y2;
        if(!right&&(!themes||x<x1||x>=x2||y<y1||y>=y2))return false;
        if((right?actionMax:maximum)>0)shift(right,amount>0?-1:1);
        return true;
    }
    void beginFiles(String kind,String id){
        commandKind=kind;commandId=id;advanced=true;problems=false;actionOffset=0;message="";
    }
    void endFiles(){commandKind=commandId=null;advanced=problems=false;actionOffset=0;message="";x3=x4=0;}
    boolean files(String which){return which.equals(commandKind);}
    void mountFiles(String which,int x,int y,int w,int bottom){
        y2=bottom;
        actions(library().choice(draft(),which,commandId),which,x,y,w,bottom,false);
    }
    private record Command(String key,Component title,Component hint,boolean enabled,Runnable run){}
    private void add(List<Command> actions,String key,boolean enabled,Runnable run){
        actions.add(new Command(key,label(key),label(key),enabled,run));
    }
    private void status(List<Command> actions,String key,Component title,Component tip){
        actions.add(new Command(key,title,tip,false,()->{}));
    }
    private void actions(ContentLibrary.Entry e,String k,int x,int y,int w,int bottom,boolean choices){
        x3=x;x4=x+w;y3=y;
        var ops=new ArrayList<Command>();
        if(!choices)add(ops,"back",true,()->{endFiles();studio.refreshInspector();});
        if(!message.isBlank())status(ops,"notice",Component.literal(message),Component.literal(message));
        if(choices){
            if(e==null)status(ops,"choose",label("choose"),label("draft_help"));
            if(e!=null)status(ops,"source",entryName(e).copy().append(" · ").append(origin(e)),description(e));
            status(ops,"active",label("active",current(draft())),label("saved_source",current(studio.app.configs().current())));
            if(e!=null)add(ops,preview?"view_working":"preview",true,()->{
                preview=!preview;sample=null;studio.catalogPreview();
            });
            if(e!=null)add(ops,"apply",true,()->perform(()->{
                var next=applied(e);
                commit(next,PreviewSession.Intent.APPLY);
                preview=false;sample=null;message=label("applied_draft").getString();
            }));
            if(k.equals("theme")){
                add(ops,"hud_colors",true,()->studio.catalogEdit(false));
                add(ops,"menu_colors",true,()->studio.catalogEdit(true));
                if(e!=null)add(ops,favorite(e.id())?"unfavorite":"favorite",e!=null,()->perform(()->toggleFavorite(e.id())));
            }
            int moreAt=ops.size();
            add(ops,advanced?"less":"files",true,()->{advanced=!advanced;problems=false;actionOffset=advanced?moreAt:0;studio.refreshInspector();});
        }
        if(advanced||!choices){
            boolean writable=e!=null&&e.path()!=null;
            if(!choices&&e!=null)status(ops,"source",entryName(e).copy().append(" · ").append(origin(e)),description(e));
            if(k.equals("widget")){
                add(ops,"create",true,()->{endFiles();studio.widgetCreate(0);});
                if(e!=null)add(ops,"edit",true,()->editWidget(e));
            }else{
                add(ops,"save_as",true,()->fileEditor(k,null,false));
                add(ops,"edit",writable,()->fileEditor(k,e,true));
            }
            if(e!=null){
                add(ops,"duplicate",true,()->fileEditor(k,e,false));
                add(ops,"export",true,()->fileEditor(k,e,false));
            }
            add(ops,"refresh",true,this::refresh);
            add(ops,"folder",true,()->perform(()->{
                if(!java.awt.Desktop.isDesktopSupported())throw new IOException(label("folder_unavailable").getString());
                java.awt.Desktop.getDesktop().open(library().root().toFile());
            }));
            if(!library().snapshot().problems().isEmpty()){
                add(ops,"problems",true,()->{problems=!problems;studio.refreshInspector();});
                if(problems)for(var problem:library().snapshot().problems()){
                    status(ops,"issue."+ops.size(),Component.literal(problem.path()),Component.literal(problem.message()));
                }
            }
            if(k.equals("widget"))add(ops,"restore_widgets",true,()->confirm(label("restore_widgets"),label("restore_widgets_help"),
                ()->perform(()->commit(library().restoreWidgets(draft()),PreviewSession.Intent.RESET))));
            else add(ops,"restore_standard",true,()->confirm(label("restore_standard"),label("restore_standard_help"),
                ()->perform(()->commit(library().stageStandards(draft()),PreviewSession.Intent.RESET))));
            if(writable)add(ops,"delete",true,()->confirm(label("delete"),entryName(e).copy().append(" · "+e.path().getFileName()),
                ()->perform(()->commit(library().stageDelete(draft(),e),PreviewSession.Intent.APPLY))));
        }
        int capacity=Math.max(1,(bottom-y)/24);
        if(ops.size()>capacity)capacity=Math.max(1,(bottom-y-22)/24);
        actionMax=Math.max(0,ops.size()-capacity);
        actionOffset=Math.clamp(actionOffset,0,actionMax);
        for(int i=0;i<capacity&&actionOffset+i<ops.size();i++){
            var op=ops.get(actionOffset+i);
            var b=button(op.key(),x,y+i*24,w,op.title(),op.run());b.active=op.enabled();
            b.setTooltip(Tooltip.create(op.title().copy().append(op.title().equals(op.hint())?"":"\n"+op.hint().getString())));
            if(!b.active)StudioChrome.mark(b,StudioChrome.Role.STATUS,false);
            else if(op.key().equals("apply"))StudioChrome.mark(b,StudioChrome.Role.PRIMARY,false);
        }
        if(actionMax>0)arrows(true,x,bottom-21,w,actionOffset,actionMax);
    }
    private void editWidget(ContentLibrary.Entry entry){
        endFiles();
        studio.widgetFromFile(entry);
    }
    @FunctionalInterface private interface Operation{void run()throws IOException;}
    private void perform(Operation run){
        message="";
        try{run.run();}catch(IOException|RuntimeException ex){failed(ex);}
        studio.refreshInspector();
    }
    static String conflictKey(ContentLibrary.ConflictException error, boolean staged) {
        return switch (error.reason()) {
            case CHANGED -> staged ? "hudinfo.error.library_changed" : "hudinfo.content.changed";
            case TAKEN -> "hudinfo.content.taken";
            case DUPLICATE_ID -> "hudinfo.content.id_taken";
            case PENDING -> "hudinfo.content.staged_twice";
            case FILENAME -> "hudinfo.content.filename_format";
        };
    }
    private String actionError(Exception ex) {
        if (ex instanceof ContentLibrary.ConflictException conflict)
            return Component.translatable(conflictKey(conflict, false)).getString();
        if (ex instanceof java.nio.file.FileSystemException || ex instanceof SecurityException)
            return label("cannot_access").getString();
        return label("operation_failed",Objects.toString(ex.getMessage(),ex.getClass().getSimpleName())).getString();
    }
    private void failed(Exception ex){
        message=actionError(ex);
        preview=false;sample=null;actionOffset=0;
    }
    private void commit(HudConfig next,PreviewSession.Intent intent)throws IOException{
        studio.edit(intent,()->studio.draft=next);
        studio.flushEdits();sample=null;actionOffset=0;
    }
    static ProfileManager.Scope scope(ContentLibrary.Entry e){
        if(e.kind().equals("widget"))return ProfileManager.Scope.FULL;
        if(e.kind().equals("theme")||e.kind().equals("style"))return ProfileManager.Scope.THEME;
        return ProfileManager.Scope.valueOf(e.data().get("scope").getAsString());
    }
    HudConfig applied(ContentLibrary.Entry e)throws IOException{return library().apply(draft(),e,scope(e));}
    private void refresh(){
        Runnable reload=()->perform(()->{
            library().refresh();studio.app.configs().externalContentChanged();studio.app.themes().resourcesReloaded();
            sample=null;message=label("refreshed").getString();actionOffset=0;
        });
        if(studio.hasDraftChanges())confirm(label("refresh"),label("refresh_dirty"),reload);else reload.run();
    }
    private void confirm(Component title,Component message,Runnable yes){
        var mc=net.minecraft.client.Minecraft.getInstance();
        mc.gui.setScreen(ConfigScreen.studioDialog(new ConfirmScreen(accepted->{mc.gui.setScreen(studio);if(accepted)yes.run();},title,message)));
    }
    private void fileEditor(String kind,ContentLibrary.Entry entry,boolean replace){
        try{
            studio.flushEdits();
            net.minecraft.client.Minecraft.getInstance().gui.setScreen(new ContentEntryScreen(kind,entry,replace));
        }catch(IOException|RuntimeException ex){failed(ex);studio.refreshInspector();}
    }
    private void acceptFile(String k,JsonObject data,String filename,ContentLibrary.Entry original)throws IOException{
        var next=original==null?library().stage(draft(),k,filename,data,false):library().stageEdit(draft(),original,filename,data);
        commit(next,PreviewSession.Intent.APPLY);
        message=label("staged").getString();offset=0;preview=false;
        if(k.equals(kind)){selected=data.get("id").getAsString();filter="";group=Group.ALL;}
        if(k.equals("profile"))studio.selectExternalProfile(data.get("id").getAsString());
        if(k.equals(commandKind))commandId=data.get("id").getAsString();
    }
    private final class ContentEntryScreen extends ConfigScreen implements StudioScaleOwner {
        private final String kind;private final JsonObject value;private String filename;private int offset;private String message="";private StudioChrome style;
        private final LinkedHashMap<String,String> fields=new LinkedHashMap<>();private final ContentLibrary.Entry original;
        ContentEntryScreen(String kind,ContentLibrary.Entry entry,boolean replace)throws IOException{
            super("hudinfo.content.edit_file",studio.app,studio,studio.draft,null);this.kind=kind;this.original=replace?entry:null;
            value=entry==null?library().capture(kind,"local:"+UUID.randomUUID().toString(),"Custom",studio.draft):entry.data();
            if(!replace){value.addProperty("id","local:"+UUID.randomUUID());value.addProperty("displayName",entry==null?label("custom").getString():entryName(entry).getString()+" "+label("copy").getString());}
            filename=replace?entry.path().getFileName().toString():"custom-"+UUID.randomUUID().toString().substring(0,8)+".json";
            for(String k:List.of("displayName","description","author","id"))fields.put(k,value.has(k)?value.get(k).getAsString():"");fields.put("filename",filename);
            if(kind.equals("theme")){for(String k:ContentLibrary.PALETTE)fields.put("palette."+k,value.getAsJsonObject("palette").get(k).getAsString());for(String k:List.of("background","text","accent","border"))fields.put("style."+k,value.getAsJsonObject("style").get(k).getAsString());}
            else if(!kind.equals("widget"))fields.put("scope",value.get("scope").getAsString());rememberDraft(draftState());
        }
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event,boolean twice){return super.mouseClicked(StudioCoordinates.event(event),twice);}
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event){return super.mouseReleased(StudioCoordinates.event(event));}
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event,double dx,double dy){return super.mouseDragged(StudioCoordinates.event(event),StudioCoordinates.logical(dx),StudioCoordinates.logical(dy));}
    @Override public boolean mouseScrolled(double x,double y,double h,double v){if(v==0)return false;
            int visible=Math.max(1,(height-130)/33);
            offset=Math.clamp(offset+(v>0?-1:1),0,Math.max(0,fields.size()-visible));
            rebuildWidgets();return true;}
        @Override protected JsonElement draftState(){var j=new JsonObject();if(fields!=null)fields.forEach(j::addProperty);return j;}
        @Override protected boolean appliesToParent(){return true;}
        @Override protected boolean submitUnchanged(){return original==null;}
        @Override protected void init(){style=new StudioChrome(font,draft,app.themes());int w=Math.min(480,width-20),x=(width-w)/2,top=32,visible=Math.max(1,(height-98-top)/33);var keys=new ArrayList<>(fields.keySet());offset=Math.clamp(offset,0,Math.max(0,keys.size()-visible));for(int i=0;i<visible&&offset+i<keys.size();i++){String k=keys.get(offset+i);int y=top+i*33;var field=new EditBox(font,x,y+12,w,18,Component.translatable("hudinfo.content.field."+k));field.setMaxLength(k.equals("description")?512:128);field.setValue(fields.get(k));if(original!=null&&(k.equals("id")||k.equals("filename")))field.setEditable(false);editText(field,v->{fields.put(k,v);message="";});addRenderableWidget(field);}
            int y=height-81;if(keys.size()>visible){button(x,y,(w-4)/2,Component.literal("↑"),()->{offset=Math.max(0,offset-visible);rebuildWidgets();});button(x+(w-4)/2+4,y,w-(w-4)/2-4,Component.literal("↓"),()->{offset+=visible;rebuildWidgets();});}
            if(!kind.equals("theme")&&!kind.equals("widget"))button(x,height-56,w,label("capture"),()->{try{var state=ProfileState.read(value.getAsJsonObject("state")).updated(studio.draft);value.add("state",state.json());message=label("captured").getString();}catch(IOException ex){message=actionError(ex);}});
            footer();}
        @Override protected void save(){try{requireCurrentDraft();var j=value.deepCopy();for(var f:fields.entrySet()){String k=f.getKey();if(k.equals("filename"))continue;if(k.startsWith("palette."))j.getAsJsonObject("palette").addProperty(k.substring(8),f.getValue());else if(k.startsWith("style."))j.getAsJsonObject("style").addProperty(k.substring(6),f.getValue());else if(k.equals("author")&&f.getValue().isBlank())j.remove("author");else j.addProperty(k,f.getValue());}LibraryScreen.this.acceptFile(kind,library().validate(j,kind),fields.get("filename"),original);leave();}catch(IOException|RuntimeException ex){message=actionError(ex);}}
        private String statusText="";private int statusWidth;private java.util.List<net.minecraft.util.FormattedCharSequence> statusLines=java.util.List.of();
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){style.workspace(g,width,height);super.extractRenderState(g,mx,my,dt);g.text(font,label("edit_file"),10,8,style.text,false);int w=Math.min(480,width-20),x=(width-w)/2,visible=Math.max(1,(height-130)/33);var keys=new ArrayList<>(fields.keySet());for(int i=0;i<visible&&offset+i<keys.size();i++)g.text(font,Component.translatable("hudinfo.content.field."+keys.get(offset+i)),x,32+i*33,style.muted,false);if(!message.isBlank())g.text(font,Component.literal(font.plainSubstrByWidth(message,width-20)),10,20,style.warning,false);}
    }
}


