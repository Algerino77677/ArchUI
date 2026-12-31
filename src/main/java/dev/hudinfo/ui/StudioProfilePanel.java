package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.ConfigDocument;
import dev.hudinfo.config.PreviewSession;
import dev.hudinfo.studio.BuiltinPresets;
import dev.hudinfo.studio.ContentLibrary;
import dev.hudinfo.studio.ProfileManager;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

/** Projects the profile catalog into Studio. Mutations use ProfileManager and update the root draft. */
final class StudioProfilePanel {
    @FunctionalInterface private interface Operation { void run(ProfileManager.Session session) throws IOException; }
    private record Action(String key, Runnable run, boolean enabled) {}

    private final StudioScreen studio;
    private String selected;
    private String name = "";
    private String filename = "";
    private String focus;
    private String selectedName = "";
    private boolean previewWorking;
    private String metadataProfile;
    private java.util.Map<String, String> metadataFields;
    private int profileOffset;
    private int actionOffset;
    private int treeLeft, treeTop, treeRight, inspectorLeft, inspectorRight, bottom;
    private int maxProfiles, maxActions;
    private boolean showTree, showInspector;

    StudioProfilePanel(StudioScreen studio) { this.studio = studio; }

    private static final String FILE="file|",WORKING="working|";
    private boolean focusFiles,reveal;
    private final java.util.Map<String,ContentLibrary.Entry> files=new java.util.LinkedHashMap<>();
    void focusFiles(){focusFiles=true;reveal=true;actionOffset=0;}
    void selectFile(String id){selected=FILE+id;previewWorking=false;reveal=true;actionOffset=0;}
    private String active(ProfileManager.Session session,dev.hudinfo.config.HudConfig config){
        String file=ContentLibrary.reference(config,"profile");
        return file==null?(session.activeId()==null?WORKING:session.activeId()):FILE+file;
    }
    private Component nameOf(ProfileManager.Session session,dev.hudinfo.config.HudConfig config,
                             ProfileManager.Session.ActivePreview preview) throws IOException {
        String id=active(session,config);
        if(WORKING.equals(id))return Component.translatable("hudinfo.content.working");
        if(id.startsWith(FILE)){
            var e=studio.app.library()==null?null:studio.app.library().choice(config,"profile",id.substring(FILE.length()));
            if(e==null)return Component.translatable("hudinfo.content.source_missing");
            var name=studio.catalog().entryName(e);
            try{
                var applied=studio.app.library().apply(config,e,LibraryScreen.scope(e));
                boolean changed=!dev.hudinfo.studio.ProfileState.capture(config).json().equals(dev.hudinfo.studio.ProfileState.capture(applied).json());
                return changed?Component.translatable("hudinfo.content.modified",name):name;
            }catch(IOException|RuntimeException incompatible){return Component.translatable("hudinfo.content.modified",name);}
        }
        var label=session.list().stream().filter(p->p.id().equals(id)).findFirst().map(StudioProfilePanel::profileName)
            .orElse(Component.translatable("hudinfo.content.working"));
        boolean modified = preview == null ? session.modified() : preview.modified();
        return modified ? Component.translatable("hudinfo.content.modified",label) : label;
    }
    private dev.hudinfo.config.HudConfig sample(ProfileManager.Session session)throws IOException{
        if(previewWorking||WORKING.equals(selected))return studio.app.library()==null?session.current():studio.app.library().effective(studio.draft);
        var file=files.get(selected);
        return file==null?session.preview(selected):studio.app.library().effective(studio.catalog().applied(file));
    }
    void togglePreviewWorking(){previewWorking=!previewWorking;studio.refreshInspector();}
    void focus(String key) { focus = key; metadataProfile = null; }
    Component title() { return Component.literal(selectedName); }

    void mount(boolean showTree, boolean showInspector, int treeLeft, int treeTop, int treeWidth,
               int inspectorLeft, int inspectorTop, int inspectorWidth, int bottom) {
        this.showTree = showTree;
        this.showInspector = showInspector;
        this.treeLeft = treeLeft;
        this.treeTop = treeTop;
        this.treeRight = treeLeft + treeWidth;
        this.inspectorLeft = inspectorLeft;
        this.inspectorRight = inspectorLeft + inspectorWidth;
        this.bottom = bottom;
        try {
            var session = studio.app.profiles().edit(studio.draft);
            var profiles=new ArrayList<>(session.list());
            var active=active(session,studio.draft);
            files.clear();
            if(studio.app.library()!=null)for(var entry:studio.app.library().choices(studio.draft,"profile")){
                String key=FILE+entry.id();
                files.put(key,entry);profiles.add(new ProfileManager.Summary(key,studio.catalog().entryName(entry).getString(),false));
            }
            if(WORKING.equals(active)||WORKING.equals(selected))
                profiles.addFirst(new ProfileManager.Summary(WORKING,Component.translatable("hudinfo.content.working").getString(),false));
            if(focusFiles){focusFiles=false;files.keySet().stream().findFirst().ifPresent(k->selected=k);}
            if(selected==null||profiles.stream().noneMatch(p->p.id().equals(selected))){
                select(profiles.stream().filter(p->p.id().equals(active)).findFirst().orElse(profiles.getFirst()));
                reveal=true;
            }
            selectedName=profiles.stream().filter(p->p.id().equals(selected)).findFirst()
                .map(StudioProfilePanel::profileName).map(Component::getString).orElse("");
            var shared = showInspector && !previewWorking && selected.equals(active)
                    && selected.equals(session.activeId()) ? session.activePreview() : null;
            studio.profilePreviewSample(shared == null ? sample(session) : shared.value());
            var previewControl=studio.inspectorControl("profile.preview.back");
            if(previewControl!=null){
                var text=Component.translatable(previewWorking?"hudinfo.preset.working":"hudinfo.preset.selected")
                    .append(" · ").append(previewWorking?studio.profileWorkingLabel():Component.literal(selectedName));
                previewControl.setMessage(text);previewControl.setTooltip(Tooltip.create(text));
            }
            if(showTree)mountProfiles(profiles,active);
            if(showInspector){
                int fieldsTop=inspectorTop;
                String applied = nameOf(session,studio.draft,shared).getString();
                var committed = studio.app.configs().current();
                String persisted = committed.uiStudio == null || committed.uiStudio.isJsonNull()
                        ? Component.translatable("hudinfo.content.working").getString()
                        : ConfigDocument.write(committed).equals(ConfigDocument.write(studio.draft))
                        ? applied : nameOf(studio.app.profiles().edit(committed),committed,null).getString();
                String[] state={selectedName,previewWorking?applied:selectedName,applied,persisted};
                String[] keys={"selected","preview","applied","saved"};
                boolean compact=bottom-fieldsTop<176;
                int y=fieldsTop;
                for(int i=0;i<keys.length;i++){
                    if(compact&&i!=2)continue;
                    String caption=i==2&&studio.hasDraftChanges()?"draft":keys[i];
                    var label=Component.translatable("hudinfo.profile.state."+caption,state[i]);
                    var line=studio.viewButton(inspectorLeft,y,inspectorWidth,label,()->{});
                    StudioChrome.mark(line,StudioChrome.Role.STATUS,false);line.active=false;
                    var tip=label.copy();
                    if(compact)for(int n:new int[]{0,1,3})tip.append("\n").append(Component.translatable("hudinfo.profile.state."+keys[n],state[n]));
                    line.setTooltip(Tooltip.create(tip));
                    studio.profileControl("profile.state."+keys[i],line);
                    y+=22;
                }
                fieldsTop=y+4;
                if(studio.catalog().files("profile"))studio.catalog().mountFiles("profile",inspectorLeft,fieldsTop,inspectorWidth,bottom);
                else if(selected.equals(metadataProfile))mountMetadata(fieldsTop,inspectorWidth);
                else mountInspector(session,fieldsTop,inspectorWidth);
            }
        } catch (IOException | RuntimeException error) {
            rejected(error);
        }
    }

    private void mountProfiles(List<ProfileManager.Summary> profiles, String active) {
        int rowHeight=Math.max(28,dev.hudinfo.theme.NativeTypography.lineHeight(studio.inspectorFont())*2+7);
        int visible=Math.max(1,(bottom-treeTop)/rowHeight);
        if(visible<profiles.size())visible=Math.max(1,(bottom-treeTop-22)/rowHeight);
        maxProfiles=Math.max(0,profiles.size()-visible);
        if(reveal){
            for(int n=0;n<profiles.size();n++)if(profiles.get(n).id().equals(selected)){
                if(n<profileOffset||n>=profileOffset+visible)profileOffset=Math.max(0,n-visible/2);
                break;
            }
            reveal=false;
        }
        profileOffset=Math.clamp(profileOffset,0,maxProfiles);
        for(int index=0;index<visible&&profileOffset+index<profiles.size();index++){
            var profile=profiles.get(profileOffset+index);var text=profileName(profile);
            var file=files.get(profile.id());
            var source=file==null?Component.translatable(profile.builtin()?"hudinfo.content.origin.built_in":
                    WORKING.equals(profile.id())?"hudinfo.content.origin.draft":"hudinfo.content.origin.legacy"):studio.catalog().origin(file);
            if(profile.id().equals(active))source=source.copy().append(" · ").append(Component.translatable("hudinfo.content.active_short"));
            var b=studio.catalogRow(treeLeft,treeTop+index*rowHeight,treeRight-treeLeft,text,()->{
                select(profile);studio.catalog().endFiles();studio.showProfileInspector();
            });
            b.setHeight(rowHeight-2);
            StudioChrome.mark(b,StudioChrome.Role.ROW,profile.id().equals(selected));
            if(profile.id().equals(active))StudioChrome.icon(b,StudioChrome.Icon.ACTIVE);
            StudioChrome.catalog(b,source,null);
            b.setTooltip(Tooltip.create(text.copy().append(" · ").append(source)));
            studio.profileControl("profile.row."+profile.id(),b);
        }
        if(maxProfiles>0)scrollButtons(treeLeft,treeRight-treeLeft,bottom-21,profileOffset,maxProfiles,false);
    }
    private void mountInspector(ProfileManager.Session session, int top, int width) {
        var actions = new ArrayList<Action>();
        var file=files.get(selected);
        boolean ordinary=file==null&&!WORKING.equals(selected);
        boolean user=ordinary&&!BuiltinPresets.contains(selected);
        if(file!=null)actions.add(new Action("hudinfo.profile.apply",()->applyFile(file),true));
        if(ordinary){
            actions.add(new Action("hudinfo.profile.apply",()->offerApply(ProfileManager.Scope.FULL),true));
            actions.add(new Action("hudinfo.preset.theme",()->offerApply(ProfileManager.Scope.THEME),true));
            actions.add(new Action("hudinfo.preset.layout",()->offerApply(ProfileManager.Scope.LAYOUT),true));
            actions.add(new Action("hudinfo.preset.behavior",()->offerApply(ProfileManager.Scope.BEHAVIOR),true));
        }
        if(studio.app.library()!=null)actions.add(new Action("hudinfo.content.files",()->{
            studio.catalog().beginFiles("profile",file==null?null:file.id());studio.refreshInspector();
        },true));
        actions.add(new Action("hudinfo.preset.hud_preview", () -> preview(false), true));
        actions.add(new Action("hudinfo.preset.inventory_preview", () -> preview(true), true));
        actions.add(new Action(previewWorking ? "hudinfo.preset.working" : "hudinfo.preset.selected", () -> {
            previewWorking = !previewWorking;
            studio.refreshInspector();
        }, true));
        actions.add(new Action("hudinfo.profile.restore", () -> mutate(ProfileManager.Session::restorePrevious), session.canRestore()));
        actions.add(new Action("hudinfo.profile.name", null, true));
        actions.add(new Action("hudinfo.profile.create", () -> mutate(s -> selected = s.create(name)), true));
        if(ordinary)actions.add(new Action("hudinfo.profile.duplicate", () -> mutate(s -> selected = s.duplicate(selected, name)), true));
        actions.add(new Action("hudinfo.profile.rename", () -> mutate(s -> s.rename(selected, name)), user));
        actions.add(new Action("hudinfo.profile.delete", () -> confirm("hudinfo.profile.delete",
            Component.translatable("hudinfo.profile.name").append(" · ").append(name),
            () -> mutate(s -> s.delete(selected))), user));
        actions.add(new Action("hudinfo.profile.capture", () -> confirm("hudinfo.profile.capture",
            Component.translatable("hudinfo.library.capture_help"), () -> mutate(s -> s.saveCurrent(selected))), user));
        actions.add(new Action("hudinfo.profile.filename", null, true));
        actions.add(new Action("hudinfo.profile.import", this::offerImport, true));
        if (ordinary) actions.add(new Action("hudinfo.profile.export", this::exportSelected, true));
        actions.add(new Action("hudinfo.profile.vanilla", () -> confirm("hudinfo.profile.vanilla",
            Component.translatable("hudinfo.library.full_help"), () -> mutate(s -> {
                s.apply(ProfileManager.VANILLA);
                selected = ProfileManager.VANILLA;
            })), true));
        actions.add(new Action("hudinfo.unified.package", this::packageMetadata, user));
        if(!user)actions.removeIf(a->!a.enabled()&&!a.key().equals("hudinfo.profile.restore"));
        if (focus != null) {
            for (int index = 0; index < actions.size(); index++)
                if (actions.get(index).key().equals(focus)) actionOffset = index;
            focus = null;
        }
        actionOffset = Math.clamp(actionOffset, 0, Math.max(0, actions.size()-1));
        int cursor=top, visible=0;
        for (int index=actionOffset; index<actions.size(); index++) {
            var action=actions.get(index);
            // Input captions are painted above the field: reserve that space before placement.
            int caption=action.run()==null?dev.hudinfo.theme.NativeTypography.lineHeight(studio.inspectorFont())+3:0;
            int y=cursor+caption;
            if(visible>0&&y+20>bottom-23)break;
            if (action.run() == null) {
                boolean path = action.key().equals("hudinfo.profile.filename");
                text(action.key(), inspectorLeft, y, width, path ? filename : name,
                    path ? 101 : 48, path ? value -> filename = value : value -> name = value);
            } else {
                Button button = studio.button(inspectorLeft, y, width, Component.translatable(action.key()), action.run());
                button.active = action.enabled();
                studio.profileControl(action.key(), button);
            }
            cursor=y+30;visible++;
        }
        maxActions=Math.max(0,actions.size()-Math.max(1,visible));
        if (maxActions > 0) scrollButtons(inspectorLeft, width, bottom-21, actionOffset, maxActions, true);
    }

    private static Component profileName(ProfileManager.Summary profile) {
        return BuiltinPresets.find(profile.id()).map(preset -> Component.translatable(preset.nameKey()))
            .orElseGet(() -> Component.literal(profile.name()));
    }

    private void select(ProfileManager.Summary profile) {
        metadataProfile = null;
        selected = profile.id();
        previewWorking = false;
        selectedName = profileName(profile).getString();
        name = selectedName;
        actionOffset = 0;
    }

    private void text(String key, int x, int y, int width, String value, int max, Consumer<String> writer) {
        var label = Component.translatable(key);
        var input = studio.studioInput(x, y, width, label);
        input.setMaxLength(max);
        input.setHint(label);
        input.setValue(value);
        input.setResponder(writer);
        studio.profileControl(key, studio.inspectorWidget(input));
        studio.labelInspector(input, label);
    }

    private void scrollButtons(int x, int width, int y, int offset, int max, boolean actions) {
        int half = (width - 4) / 2;
        var up = studio.button(x, y, half, Component.translatable("hudinfo.studio.tree_earlier"),
            () -> shift(actions, -1));
        var down = studio.button(x + half + 4, y, width - half - 4, Component.translatable("hudinfo.studio.tree_later"),
            () -> shift(actions, 1));
        up.active = offset > 0;
        down.active = offset < max;
        studio.profileControl(actions ? "profile.actions.up" : "profile.list.up", up);
        studio.profileControl(actions ? "profile.actions.down" : "profile.list.down", down);
    }

    private void shift(boolean actions, int delta) {
        if (actions) actionOffset = Math.clamp(actionOffset + delta, 0, maxActions);
        else profileOffset = Math.clamp(profileOffset + delta, 0, maxProfiles);
        studio.refreshInspector();
    }

    boolean scroll(double x, double y, double vertical) {
        if (vertical == 0 || y < treeTop || y >= bottom) return false;
        int delta = vertical > 0 ? -1 : 1;
        if (showTree && x >= treeLeft && x < treeRight && maxProfiles > 0) {
            shift(false, delta);
            return true;
        }
        if (!studio.catalog().files("profile")&&showInspector && x >= inspectorLeft && x < inspectorRight && maxActions > 0) {
            shift(true, delta);
            return true;
        }
        return false;
    }

    private void mutate(Operation operation) {
        try {
            var session = studio.app.profiles().edit(studio.draft);
            operation.run(session);
            reveal=true;
            accept(session);
            studio.refreshInspector();
        } catch (IOException | RuntimeException error) {
            rejected(error);
        }
    }

    private void accept(ProfileManager.Session session) throws IOException {
        var next = session.draft();
        if ("hudinfo.profile.error".equals(studio.errorKey)) studio.errorKey = null;
        if (!ConfigDocument.write(next).equals(ConfigDocument.write(studio.draft))) {
            studio.edit(PreviewSession.Intent.PROFILE, () -> studio.draft = next);
        }
    }

    private void exportSelected() {
        try {
            // This command produces a separate file. Do not install a new catalog in the editor.
            filename = studio.app.profiles().edit(studio.draft).exportFile(selected);
            if ("hudinfo.profile.error".equals(studio.errorKey)) studio.errorKey = null;
            studio.refreshInspector();
        } catch (IOException | RuntimeException error) { rejected(error); }
    }

    private void offerImport() {
        try {
            var before = ConfigDocument.write(studio.draft);
            var proposal = studio.app.profiles().edit(studio.draft);
            String imported = proposal.importFile(filename);
            var next = proposal.draft();
            var reviewed = ConfigDocument.write(next);
            var changes = PreviewSession.diff(before,reviewed).size();
            var message = Component.translatable("hudinfo.studio.profile_import_review",filename,changes);
            confirmProposal(message,proposal,before,next,reviewed,imported,true);
        } catch (IOException | RuntimeException error) { rejected(error); }
    }

    private void applyFile(ContentLibrary.Entry file){
        String scope=switch(LibraryScreen.scope(file)){
            case THEME->"hudinfo.preset.theme";case LAYOUT->"hudinfo.preset.layout";
            case BEHAVIOR->"hudinfo.preset.behavior";case FULL->"hudinfo.preset.full_scope";
        };
        var text=studio.catalog().entryName(file).copy().append(" · ").append(Component.translatable(scope));
        confirm("hudinfo.profile.apply",text,()->{
            try{
                var next=studio.catalog().applied(file);
                studio.edit(PreviewSession.Intent.APPLY,()->studio.draft=next);
                studio.flushEdits();studio.refreshInspector();
            }catch(IOException|RuntimeException error){rejected(error);}
        });
    }
    private void offerApply(ProfileManager.Scope scope) {
        try {
            var before = ConfigDocument.write(studio.draft);
            var proposal = studio.app.profiles().edit(studio.draft);
            String choice = selected;
            proposal.apply(choice, scope);
            var next = proposal.draft();
            var reviewed = ConfigDocument.write(next);
            var changes = PreviewSession.diff(before,reviewed)
                .stream().filter(change -> change.domain() != PreviewSession.Domain.PROFILE).count();
            String area = switch (scope) {
                case FULL -> "hudinfo.preset.full_scope";
                case THEME -> "hudinfo.preset.theme";
                case LAYOUT -> "hudinfo.preset.layout";
                case BEHAVIOR -> "hudinfo.preset.behavior";
            };
            var message = Component.translatable("hudinfo.studio.profile_review", selectedName, Component.translatable(area), changes);
            confirmProposal(message,proposal,before,next,reviewed,choice,false);
        } catch (IOException | RuntimeException error) {
            rejected(error);
        }
    }

    private void confirmProposal(Component message, ProfileManager.Session proposal, com.google.gson.JsonObject before,
                                 dev.hudinfo.config.HudConfig next, com.google.gson.JsonObject reviewed,
                                 String choice, boolean importing) {
        var minecraft = Minecraft.getInstance();
        long revision = studio.app.configs().revision();
        long topology = studio.app.registry().topologyRevision();
        minecraft.gui.setScreen(ConfigScreen.studioDialog(new ConfirmScreen(approved -> {
            try {
                // Apply exactly the reviewed snapshot, before the one remount of the Studio.
                if (!approved) return;
                if (!studio.canSubmit() || studio.app.configs().revision() != revision
                        || !before.equals(ConfigDocument.write(studio.draft))) {
                    studio.errorKey = "hudinfo.error.stale_draft";
                    return;
                }
                if (topology != studio.app.registry().topologyRevision()) {
                    studio.errorKey = "hudinfo.profile.error";
                    return;
                }
                proposal.checkResources(choice);
                if ("hudinfo.profile.error".equals(studio.errorKey)) studio.errorKey = null;
                if (!before.equals(reviewed)) {
                    studio.edit(PreviewSession.Intent.PROFILE, () -> studio.draft = next);
                    studio.flushEdits();
                }
                if (importing) proposal.list().stream().filter(p -> p.id().equals(choice)).findFirst().ifPresent(this::select);
                reveal = true;
            } catch (IOException | RuntimeException error) {
                rejected(error);
            } finally {
                minecraft.gui.setScreen(studio);
            }
        }, Component.translatable(importing ? "hudinfo.profile.import" : "hudinfo.profile.apply"), message,
            Component.translatable("hudinfo.draft.apply"), Component.translatable("gui.cancel"))));
    }

    private void confirm(String key, Component message, Runnable accepted) {
        var minecraft = Minecraft.getInstance();
        minecraft.gui.setScreen(ConfigScreen.studioDialog(new ConfirmScreen(approved -> {
            minecraft.gui.setScreen(studio);
            if (approved) accepted.run();
        }, Component.translatable(key), message, Component.translatable("hudinfo.draft.apply"),
            Component.translatable("gui.cancel"))));
    }

    private void preview(boolean inventory) {
        try {
            var session = studio.app.profiles().edit(studio.draft);
            var data=sample(session);
            studio.showProfileSample(data, inventory);
        } catch (IOException | RuntimeException error) {
            rejected(error);
        }
    }

    private void packageMetadata() {
        try {
            var session = studio.app.profiles().edit(studio.draft);
            metadataProfile = selected;
            metadataFields = StylePackageScreen.metadataFields(session.metadata(selected));
            actionOffset = 0;
            studio.refreshInspector();
            var author = studio.inspectorControl("hudinfo.unified.author");
            if (author != null) studio.focusInspector(author);
        } catch (IOException | RuntimeException error) {
            rejected(error);
        }
    }

    private void mountMetadata(int top, int width) {
        var keys = List.copyOf(metadataFields.keySet());
        int visible = Math.max(1, (bottom - top - 25) / 30);
        maxActions = Math.max(0, keys.size() + 3 - visible);
        actionOffset = Math.clamp(actionOffset, 0, maxActions);
        for (int index = actionOffset; index < Math.min(keys.size() + 3, actionOffset + visible); index++) {
            int y = top + (index - actionOffset) * 30;
            if (index < keys.size()) {
                String field = keys.get(index);
                text("hudinfo.unified." + field, inspectorLeft, y, width, metadataFields.get(field),
                    StylePackageScreen.fieldLimit(field), value -> metadataFields.put(field, value));
            } else if (index == keys.size()) {
                studio.profileControl("profile.metadata.apply", studio.button(inspectorLeft, y, width,
                    Component.translatable("hudinfo.draft.apply"), () -> mutate(session -> {
                        var updated = StylePackageScreen.metadataDocument(session.metadata(selected), metadataFields);
                        session.metadata(selected, updated);
                        metadataProfile = null;
                    })));
            } else if (index == keys.size() + 1) {
                studio.button(inspectorLeft, y, width, Component.translatable("hudinfo.unified.clear_package"),
                    () -> mutate(session -> { session.metadata(selected, null); metadataProfile = null; }));
            } else {
                studio.button(inspectorLeft, y, width, Component.translatable("gui.back"),
                    () -> { metadataProfile = null; studio.refreshInspector(); });
            }
        }
        if (maxActions > 0) scrollButtons(inspectorLeft, width, bottom-21, actionOffset, maxActions, true);
    }

    private void rejected(Exception error) {
        studio.errorKey = "hudinfo.profile.error";
        HudInfoClient.LOG.warn("Studio profile operation rejected", error);
    }
}
