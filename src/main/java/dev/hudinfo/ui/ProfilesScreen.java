package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import dev.hudinfo.studio.ProfileManager;
import dev.hudinfo.studio.BuiltinPresets;
import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A small transactional catalog editor, not a second HUD editor. */
public final class ProfilesScreen extends ConfigScreen {
    private ProfileManager.Session session;
    private final Consumer<HudConfig> saved;
    private String selected=ProfileManager.VANILLA,nameText="",fileText="",notice;
    private String activeLabel="";
    private boolean workingModified;
    private int page;
    private boolean previewWorking;
    private int actionOffset;
    private int filter;
    private String pendingCapture;
    private String errorReason;
    @FunctionalInterface private interface Action {void run()throws IOException;}
    public ProfilesScreen(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> saved){
        super("hudinfo.profiles",app,parent,initial,saved);this.saved=saved;
        try{session=initial==null?app.profiles().edit():app.profiles().edit(initial);if(session.activeId()!=null)selected=session.activeId();select(selected);rememberDraft(draftState());}
        catch(IOException|RuntimeException ex){errorKey="hudinfo.profile.error";HudInfoClient.LOG.warn("Profile catalog unavailable; current settings preserved",ex);}
    }
    private void act(Action action){pendingCapture=null;try{action.run();errorKey=null;errorReason=null;notice="hudinfo.profile.pending";rebuildWidgets();}catch(IOException|RuntimeException ex){errorKey="hudinfo.profile.error";errorReason=ex.getMessage();HudInfoClient.LOG.warn("Profile operation rejected; live settings unchanged",ex);}}
    private Component description(){return BuiltinPresets.find(selected).map(p->Component.translatable(p.descriptionKey())).orElseGet(()->Component.translatable("hudinfo.preset.user_description"));}
    private String displayName(String id,String fallback){return BuiltinPresets.find(id).map(p->Component.translatable(p.nameKey()).getString()).orElse(fallback);}
    private void scope(ProfileManager.Scope scope) {
        try {
            var before = session.draft();
            var proposal = app.profiles().edit(before);
            proposal.apply(selected, scope);
            String id = selected;
            var changes = new dev.hudinfo.config.PreviewSession(app.configs(), before)
                .reconcile(ConfigDocument.write(before), ConfigDocument.write(proposal.draft()),
                    ConfigDocument.write(before), dev.hudinfo.config.PreviewSession.Intent.PROFILE).changes()
                .stream().filter(change -> change.domain() != dev.hudinfo.config.PreviewSession.Domain.PROFILE).toList();
            var summary = Component.translatable("hudinfo.studio.profile_diff", changes.size());
            for (var owner : changes.stream().map(dev.hudinfo.config.PreviewSession.Change::owner).distinct().limit(5).toList()) {
                if (before.modules.containsKey(owner)) summary.append("\n").append(Component.translatable("hudinfo.module." + owner));
            }
            minecraft.gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(approved -> {
                if (approved) edit(dev.hudinfo.config.PreviewSession.Intent.PROFILE, () -> act(() -> session.apply(id, scope)));
                minecraft.gui.setScreen(this);
            }, Component.translatable("hudinfo.profile.apply"), summary,
                Component.translatable("hudinfo.draft.apply"), Component.translatable("gui.cancel")));
        } catch (IOException | RuntimeException ex) {
            errorKey = "hudinfo.profile.error";
            errorReason = ex.getMessage();
        }
    }
    private void preview(boolean inventory){try{var data=previewWorking?session.current():session.preview(selected);minecraft.gui.setScreen(inventory?new InventoryLayoutEditor(app,this,data,null,true):new PresetHudPreview(app,this,data));}catch(IOException ex){errorKey="hudinfo.profile.error";errorReason=ex.getMessage();}}
    private java.util.List<ProfileManager.Summary> profiles(){return session.list().stream().filter(p->filter==0||p.builtin()==(filter==1)).toList();}
    private void select(String id){pendingCapture=null;selected=id;if(profiles().stream().noneMatch(p->p.id().equals(id)))filter=BuiltinPresets.contains(id)?1:2;var list=profiles();for(int i=0;i<list.size();i++)if(list.get(i).id().equals(id)){page=i;nameText=displayName(id,list.get(i).name());}}
    private void capture(){if(!selected.equals(pendingCapture)){pendingCapture=selected;rebuildWidgets();return;}act(()->session.saveCurrent(selected));}
    void focusProperty(String key, int row) {
        actionOffset = Math.clamp(row, 0, 12 - actionRows());
        rebuildWidgets();
        focusSetting(key);
    }
    private int actionRows(){return Math.max(1,Math.min(12,(height-104)/23));}

    private void scrollActions(int delta){
        int offset=Math.clamp(actionOffset+delta,0,12-actionRows());
        if(offset!=actionOffset){actionOffset=offset;rebuildWidgets();}
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(y>=46 && y<height-56 && vertical!=0 && session!=null){
            int delta=vertical>0?-1:1;
            if(x>=width/2)scrollActions(delta);
            else {page=Math.clamp(page+delta,0,Math.max(0,profiles().size()-1));rebuildWidgets();}
            return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }

    @Override protected void init(){
        if(session==null){footer();return;}
        int w=Math.min(640,width-16),x=(width-w)/2,left=Math.min(204,w/3),right=x+left+6;
        int actionWidth=w-left-6,half=(actionWidth-4)/2;
        String active=session.activeId();
        activeLabel=session.list().stream().filter(p->p.id().equals(active)).map(p->displayName(p.id(),p.name()))
            .findFirst().orElse(Component.translatable("hudinfo.profile.unassigned").getString());
        try{workingModified=session.modified();}catch(IOException ex){errorKey="hudinfo.profile.error";}
        var list=profiles();
        int count=Math.min(Math.max(1,(height-126)/23),list.size());
        page=Math.clamp(page,0,Math.max(0,list.size()-count));
        var filterButton=button(x,46,left,Component.translatable("hudinfo.library.filter",Component.translatable("hudinfo.library.filter."+filter)),()->{
            pendingCapture=null;filter=(filter+1)%3;page=0;
            var filtered=profiles();
            if(!filtered.isEmpty())select(filtered.getFirst().id());
            rebuildWidgets();
        });
        tooltip(filterButton,"hudinfo.library.filter_help");
        for(int row=0;row<count;row++){
            var p=list.get(page+row);
            String label=(p.id().equals(selected)?"> ":"")+(p.id().equals(active)?"• ":"")+displayName(p.id(),p.name());
            var control=button(x,69+row*23,left,Component.literal(font.plainSubstrByWidth(label,left-12)),()->{
                int offset=page;
                select(p.id());
                page=offset;
                rebuildWidgets();
            });
            control.setTooltip(Tooltip.create(BuiltinPresets.find(p.id()).map(v->Component.translatable(v.descriptionKey()))
                .orElseGet(()->Component.literal(p.name()))));
        }
        int nav=height-59;
        if(list.size()>count){
            button(x,nav,left/2-2,Component.literal("↑"),()->{page--;rebuildWidgets();}).active=page>0;
            button(x+left/2+2,nav,left/2-2,Component.literal("↓"),()->{page++;rebuildWidgets();}).active=page+count<list.size();
        }
        actionOffset=Math.clamp(actionOffset,0,12-actionRows());
        boolean user=!BuiltinPresets.contains(selected);
        int x2=right+half+4;
        for(int row=actionOffset;row<actionOffset+actionRows();row++){
            int y=46+(row-actionOffset)*23;
            switch(row){
                case 0 -> profileText(right,y,actionWidth,"hudinfo.profile.name",nameText,48,v->nameText=v);
                case 1 -> {
                    tooltip(button(right,y,half,Component.translatable("hudinfo.profile.apply"),()->scope(ProfileManager.Scope.FULL)),"hudinfo.library.full_help");
                    tooltip(button(x2,y,half,Component.translatable("hudinfo.preset.theme"),()->scope(ProfileManager.Scope.THEME)),"hudinfo.library.theme_help");
                }
                case 2 -> {
                    tooltip(button(right,y,half,Component.translatable("hudinfo.preset.layout"),()->scope(ProfileManager.Scope.LAYOUT)),"hudinfo.library.layout_help");
                    tooltip(button(x2,y,half,Component.translatable("hudinfo.preset.behavior"),()->scope(ProfileManager.Scope.BEHAVIOR)),"hudinfo.library.behavior_help");
                }
                case 3 -> {
                    button(right,y,half,Component.translatable("hudinfo.preset.hud_preview"),()->preview(false));
                    button(x2,y,half,Component.translatable("hudinfo.preset.inventory_preview"),()->preview(true));
                }
                case 4 -> {
                    button(right,y,half,Component.translatable(previewWorking?"hudinfo.preset.working":"hudinfo.preset.selected"),()->{previewWorking=!previewWorking;rebuildWidgets();});
                    button(x2,y,half,Component.translatable("hudinfo.profile.restore"),()->act(session::restorePrevious)).active=session.canRestore();
                }
                case 5 -> {
                    button(right,y,half,Component.translatable("hudinfo.profile.create"),()->act(()->select(session.create(nameText))));
                    button(x2,y,half,Component.translatable("hudinfo.profile.duplicate"),()->act(()->select(session.duplicate(selected,nameText))));
                }
                case 6 -> {
                    button(right,y,half,Component.translatable("hudinfo.profile.rename"),()->act(()->session.rename(selected,nameText))).active=user;
                    button(x2,y,half,Component.translatable("hudinfo.profile.delete"),()->act(()->{session.delete(selected);select(ProfileManager.VANILLA);})).active=user;
                }
                case 7 -> {
                    var control=button(right,y,actionWidth,Component.translatable(selected.equals(pendingCapture)?"hudinfo.library.confirm_capture":"hudinfo.profile.capture"),this::capture);
                    control.active=user;tooltip(control,"hudinfo.library.capture_help");
                }
                case 8 -> profileText(right,y,actionWidth,"hudinfo.profile.filename",fileText,101,v->fileText=v);
                case 9 -> {
                    tooltip(button(right,y,half,Component.translatable("hudinfo.profile.import"),()->act(()->select(session.importFile(fileText)))),"hudinfo.library.import_help");
                    tooltip(button(x2,y,half,Component.translatable("hudinfo.profile.export"),()->{act(()->fileText=session.exportFile(selected));if(errorKey==null)notice="hudinfo.profile.exported";}),"hudinfo.library.export_help");
                }
                case 10 -> button(right,y,actionWidth,Component.translatable("hudinfo.profile.vanilla"),()->act(()->{session.apply(ProfileManager.VANILLA);select(ProfileManager.VANILLA);}));
                case 11 -> button(right,y,actionWidth,Component.translatable("hudinfo.unified.package"),()->act(()->minecraft.gui.setScreen(new StylePackageScreen(app,this,draft,session,selected)))).active=user;

            }
        }
        if(actionRows()<12){
            button(right,nav,half,Component.literal("↑"),()->scrollActions(-1)).active=actionOffset>0;
            button(x2,nav,half,Component.literal("↓"),()->scrollActions(1)).active=actionOffset+actionRows()<12;
        }
        footer();
    }

    private void profileText(int x,int y,int width,String key,String value,int maximum,Consumer<String> change){
        var field=new EditBox(font,x,y,width,20,Component.translatable(key));
        field.setMaxLength(maximum);
        field.setValue(value);
        field.setHint(Component.translatable(key));
        editText(field, change);
        addRenderableWidget(field);
    }
    @Override protected boolean canSubmit() {
        return session != null && super.canSubmit();
    }
    @Override protected com.google.gson.JsonElement draftState() throws IOException {
        return session == null ? super.draftState() : configState(session.draft());
    }
    @Override protected void loadCurrentDraft() throws IOException {
        var current = app.profiles().edit();
        var state = configState(current.draft());
        session = current;
        draft = current.current();
        pendingCapture = null;
        errorReason = null;
        notice = null;
        select(current.activeId() == null ? ProfileManager.VANILLA : current.activeId());
        rememberDraft(state);
    }
    @Override protected void save(){
        if(session==null)return;
        try{flushEdits();if(parent instanceof ConfigScreen&&saved!=null){requireCurrentDraft();var edited=session.draft();applyToParent(()->saved.accept(edited));}else{session.commit();if(saved!=null)saved.accept(ConfigStore.copy(app.configs().current()));}leave();}
        catch(ConfigStore.StaleDraftException ex){errorReason=null;markStale();}
        catch(IOException|RuntimeException ex){errorKey="hudinfo.error.save";errorReason=null;endHudTrial();HudInfoClient.LOG.warn("Profile commit failed; previous state preserved",ex);}
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        g.fill(0,0,width,height,0xF0101723);super.extractRenderState(g,mx,my,delta);g.centeredText(font,title,width/2,8,0xFFFFFFFF);
        if(session!=null){
            g.centeredText(font,Component.translatable("hudinfo.profile.active",font.plainSubstrByWidth(activeLabel,Math.max(30,width-150))+(workingModified?" *":"")),width/2,25,0xFFCAD5E2);


        }
        if ("hudinfo.error.stale_draft".equals(errorKey)) {
            footerNotice(g);
            return;
        }
        String message=errorKey!=null?errorKey:notice!=null?notice:"hudinfo.profile.pending";
        String status=errorReason==null?Component.translatable(message).getString():errorReason;
        g.centeredText(font,Component.literal(font.plainSubstrByWidth(status,width-10)),width/2,height-37,errorKey==null?0xFFCAD5E2:0xFFFFA070);
        if(errorReason!=null&&my>=height-40&&my<height-25)g.setTooltipForNextFrame(font,Component.literal(errorReason),mx,my);
    }
}
