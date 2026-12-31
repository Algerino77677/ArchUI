package dev.hudinfo.ui;

import com.google.gson.*;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.studio.*;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Edits metadata in the existing catalog session; never commits the live config. */
public final class StylePackageScreen extends ConfigScreen {
    private final ProfileManager.Session session;private final String id;private final JsonObject value;
    private final Map<String,String> fields;private String reason;
    private final Commit commit;
    @FunctionalInterface interface Commit { void accept() throws IOException; }
    public StylePackageScreen(HudInfoClient app,Screen parent,HudConfig initial,ProfileManager.Session session,String id)throws IOException{
        this(app, parent, initial, session, id, () -> {});
    }
    StylePackageScreen(HudInfoClient app, Screen parent, HudConfig initial, ProfileManager.Session session, String id,
                       Commit commit) throws IOException {
        super("hudinfo.unified.package",app,parent,initial,null);this.session=session;this.id=id;this.commit=commit;value=session.metadata(id);
        fields = metadataFields(value);
        rememberDraft(draftState());
    }
    static Map<String, String> metadataFields(JsonObject value) {
        var fields = new LinkedHashMap<String, String>();
        for(String key:List.of("author","description","version","components","requiredResources")){
            var v=value.get(key);fields.put(key,v==null?(key.equals("version")?"1.0.0":key.equals("components")?"game_hud":""):v.isJsonArray()?String.join(",",v.getAsJsonArray().asList().stream().map(JsonElement::getAsString).toList()):v.getAsString());
        }
        return fields;
    }
    static int fieldLimit(String key) { return switch (key) {
        case "description" -> 512;
        case "author" -> 96;
        case "version" -> 32;
        default -> 4096;
    }; }
    @Override protected void init(){int w=Math.min(400,width-20),x=(width-w)/2,y=40;for(var e:fields.entrySet()){
        var box=new EditBox(font,x+112,y,w-112,20,Component.translatable("hudinfo.unified."+e.getKey()));box.setMaxLength(fieldLimit(e.getKey()));box.setValue(e.getValue());editText(box,v->fields.put(e.getKey(),v));addRenderableWidget(box);y+=24;
    }button(x,y,w,Component.translatable("hudinfo.unified.clear_package"),()->{try{applyMetadata(null);leave();}catch(IOException ex){reason=ex.getMessage();}});footer();}
    @Override protected boolean appliesToParent() { return true; }
    @Override protected JsonElement draftState() {
        var state = new JsonObject();
        fields.forEach(state::addProperty);
        return state;
    }
    static JsonObject metadataDocument(JsonObject original, Map<String, String> fields) {
        var next = original.deepCopy();
        for (var entry : fields.entrySet()) {
            String key = entry.getKey();
            String text = entry.getValue();
            if (key.equals("components") || key.equals("requiredResources")) {
                var values = new JsonArray();
                if (!text.isBlank()) for (String token : text.split(",", -1)) values.add(token.strip());
                next.add(key, values);
            } else next.addProperty(key, text);
        }
        next.addProperty("minecraft", "26.3");
        return next;
    }
    @Override protected void save() {
        try { applyMetadata(metadataDocument(value, fields)); leave(); }
        catch (IOException ex) { reason = ex.getMessage(); }
    }
    private void applyMetadata(JsonObject next) throws IOException {
        requireCurrentDraft();
        session.metadata(id, next);
        commit.accept();
        applyToParent(() -> {});
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){g.fill(0,0,width,height,0xF0101723);super.extractRenderState(g,mx,my,dt);heading(g);int x=(width-Math.min(400,width-20))/2,y=46;for(String key:fields.keySet()){g.text(font,Component.translatable("hudinfo.unified."+key),x,y,0xFFFFFFFF,false);y+=24;}if(reason!=null)g.centeredText(font,Component.literal(font.plainSubstrByWidth(reason,width-16)),width/2,height-39,0xFFFFA070);}
}
