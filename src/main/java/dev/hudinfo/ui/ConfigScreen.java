package dev.hudinfo.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.ConfigDocument;
import dev.hudinfo.config.ConfigStore;
import dev.hudinfo.config.PreviewSession;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import dev.hudinfo.config.ContainerBrowserOptions;
import dev.hudinfo.config.ContainerInteractionOptions;
import dev.hudinfo.config.ContainerPreviewOptions;
import dev.hudinfo.config.HudConfig;
import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public abstract class ConfigScreen extends Screen {
    // The native confirmation dialog has its own coordinate space. Keep its identity
    // only while the game owns it, and never freeze targets for unrelated prompts.
    private static java.lang.ref.WeakReference<ConfirmScreen> lastDialog = new java.lang.ref.WeakReference<>(null);
    static ConfirmScreen studioDialog(ConfirmScreen dialog) {
        lastDialog = new java.lang.ref.WeakReference<>(dialog);
        return dialog;
    }
    public static boolean retainsTarget(Screen screen) {
        return screen != null && (screen instanceof StudioScaleOwner || screen == lastDialog.get());
    }

    protected final HudInfoClient app;
    protected final Screen parent;
    protected HudConfig draft;
    private final Consumer<HudConfig> onSave;
    private final PreviewSession session;
    private JsonElement observedState;
    private PreviewSession.Mutation lastMutation;
    private java.util.List<StudioSources.ResolvedChange> effectiveChanges = java.util.List.of();
    private PreviewSession.Intent pendingIntent;
    private JsonObject observedDocument;
    private JsonObject externalObserved;
    private StudioHistory history;
    private boolean replayingHistory;
    private JsonElement baseline;
    private boolean stale;
    private AbstractWidget focusBeforeLeaving;
    private int focusIndex = -1;
    protected String errorKey;

    protected ConfigScreen(String title, HudInfoClient app, Screen parent, HudConfig initial, Consumer<HudConfig> onSave) {
        super(net.minecraft.client.Minecraft.getInstance(),dev.hudinfo.theme.NativeTypography.font(),Component.translatable(title));
        this.app = app;
        this.parent = parent;
        this.onSave = onSave;
        session = new PreviewSession(app.configs(), initial,
            parent instanceof ConfigScreen editor && onSave != null ? editor.session : null);
        draft = session.draft();
        if(!(parent instanceof ConfigScreen)&&app.configs().diskChanged()){
            stale=true;errorKey="hudinfo.error.disk_changed";
        }
        rememberDraft(configState(draft));
    }

    protected boolean appliesToParent() {
        return parent instanceof ConfigScreen && onSave != null;
    }

    protected static JsonObject configState(HudConfig config) {
        var state = ConfigDocument.write(config);
        var inventory = state.getAsJsonObject("modules").getAsJsonObject("inventory_ui");
        if (inventory != null && inventory.get("settings") instanceof JsonObject settings) {
            // Compare the effective options while retaining unrecognized data in either section.
            var preview = ContainerPreviewOptions.section(settings);
            if (!settings.has("containerPreview") || preview != null) {
                var normalized = ContainerPreviewOptions.read(preview).write(preview);
                var browser = ContainerBrowserOptions.object(normalized, "browser");
                if (!normalized.has("browser") || browser != null) {
                    var options = ContainerBrowserOptions.read(settings);
                    var normalizedBrowser = browser == null ? new JsonObject() : browser.deepCopy();
                    normalizedBrowser.addProperty("enabled", options.enabled());
                    normalizedBrowser.addProperty("navigation", options.navigation());
                    normalizedBrowser.addProperty("hover", options.hover());
                    normalizedBrowser.addProperty("pinned", options.pinned());
                    normalizedBrowser.addProperty("order", options.order().name());
                    normalized.add("browser", normalizedBrowser);
                }
                settings.add("containerPreview", normalized);
            }
            var interaction = ContainerInteractionOptions.section(settings);
            if (!settings.has("containerInteraction") || interaction != null)
                settings.add("containerInteraction", ContainerInteractionOptions.read(interaction).write(interaction));
            if (settings.get("creative") instanceof JsonObject creative && creative.size() == 1
                && "VANILLA".equals(creative.get("inventoryMode") != null
                    && creative.get("inventoryMode").isJsonPrimitive()
                    ? creative.get("inventoryMode").getAsString() : null)) {
                settings.remove("creative");
            }
        }
        return state;
    }

    protected JsonElement draftState() throws IOException {
        return configState(draft);
    }

    protected final void rememberDraft(JsonElement state) {
        baseline = state;
        externalObserved = ConfigDocument.write(draft);
        observedDocument = history == null ? null : ConfigDocument.write(draft);
        if (history != null) history.clear();
        observedState = state;
        pendingIntent = null;
    }

    protected final void enableHistory() {
        history = new StudioHistory();
        observedDocument = ConfigDocument.write(draft);
    }

    protected final PreviewSession.Mutation inventoryCanvasMutation(HudConfig before, HudConfig after) {
        var baseline = ConfigDocument.write(before);
        return session.reconcile(baseline, ConfigDocument.write(after), baseline, PreviewSession.Intent.EDIT);
    }

    protected final boolean canUndo() { return history != null && history.canUndo(); }
    protected final boolean canRedo() { return history != null && history.canRedo(); }

    record ModalCheckpoint(HudConfig draft,StudioHistory.Snapshot history){}
    final ModalCheckpoint beginModalEdit(){
        try{flushEdits();}catch(IOException e){throw new IllegalStateException("Cannot open color transaction",e);}
        var result=new ModalCheckpoint(dev.hudinfo.config.ConfigStore.copy(draft),history==null?null:history.snapshot());beginCanvasGesture();return result;
    }
    final void previewModalEdit(){try{flushEdits();}catch(IOException e){throw new IllegalStateException("Cannot preview color",e);}}
    final void endModalEdit(ModalCheckpoint before,boolean accept){
        if(!accept)edit(PreviewSession.Intent.EDIT,()->draft=dev.hudinfo.config.ConfigStore.copy(before.draft()));
        previewModalEdit();if(history!=null){history.endGesture();if(!accept&&before.history()!=null)history.restore(before.history());}
        rebuildWidgets();
    }
    protected final void beginCanvasGesture() {
        if (history != null) history.beginGesture();
    }

    protected final void finishCanvasGesture() {
        if (history == null) return;
        try { flushEdits(); }
        catch (IOException failure) { errorKey = "hudinfo.error.save"; }
        history.endGesture();
    }

    protected final boolean replayingHistory() { return replayingHistory; }

    protected final void replayDraft(boolean undo) {
        if (history == null) return;
        try {
            flushEdits();
            var last = undo ? history.undo(observedDocument) : history.redo(observedDocument);
            if (last == null) return;
            replayingHistory = true;
            edit(PreviewSession.Intent.EDIT, () -> draft = ConfigDocument.read(last));
            flushEdits();
            rebuildWidgets();
        } catch (IOException failure) {
            errorKey = "hudinfo.error.save";
        } finally {
            replayingHistory = false;
        }
    }

    protected final boolean hasDraftChanges() {
        try {
            return !baseline.equals(draftState());
        } catch (IOException ex) {
            // If a draft cannot be represented, require an explicit decision before dropping it.
            return true;
        }
    }

    protected Button button(int x, int y, int width, Component label, Runnable action) {
        return controlButton(x, y, width, label, action, true);
    }

    /** Explicitly view-only. Does not consume or discard any already pending edit. */
    protected Button viewButton(int x, int y, int width, Component label, Runnable action) {
        return controlButton(x, y, width, label, action, false);
    }

    private Button controlButton(int x, int y, int width, Component label, Runnable action, boolean mutating) {
        return addRenderableWidget(createButton(x, y, width, label, b -> {
            setInitialFocus(b);
            rememberFocus();
            if (mutating) edit(controlIntent(label), action);
            else action.run();
        }));
    }

    protected Button createButton(int x, int y, int width, Component label, Button.OnPress press) {
        return Button.builder(label, press).bounds(x, y, width, 20).build();
    }

    private static PreviewSession.Intent controlIntent(Component label) {
        if (!(label.getContents() instanceof TranslatableContents text)) return PreviewSession.Intent.EDIT;
        String key = text.getKey();
        if (key.contains("inherit")) return PreviewSession.Intent.INHERIT;
        if (key.contains("reset")) return PreviewSession.Intent.RESET;
        if (key.startsWith("hudinfo.profile.") || key.startsWith("hudinfo.preset.")) return PreviewSession.Intent.PROFILE;
        return PreviewSession.Intent.EDIT;
    }

    protected final void edit(PreviewSession.Intent intent, Runnable writer) {
        try {
            writer.run();
        } finally {
            changed(intent);
        }
    }

    protected final boolean editCanvas(BooleanSupplier writer) {
        if (!writer.getAsBoolean()) return false;
        changed(PreviewSession.Intent.EDIT);
        return true;
    }

    private void changed(PreviewSession.Intent intent) {
        if (pendingIntent == null || intent != PreviewSession.Intent.EDIT) pendingIntent = intent;
    }

    protected final ValueSlider valueSlider(int x, int y, int width, String key, double min,
            double max, double step, double initial, DoubleConsumer writer) {
        return new ValueSlider(x, y, width, key, min, max, step, initial,
            value -> edit(PreviewSession.Intent.EDIT, () -> writer.accept(value)));
    }

    protected final void editText(net.minecraft.client.gui.components.EditBox box, Consumer<String> writer) {
        box.setResponder(value -> edit(PreviewSession.Intent.EDIT, () -> writer.accept(value)));
    }

    protected final void flushEdits() throws IOException {
        if (pendingIntent == null) return;
        if(!replayingHistory&&pendingIntent!=PreviewSession.Intent.APPLY&&externalObserved instanceof JsonObject previous)
            dev.hudinfo.studio.ContentLibrary.detachEdited(previous,draft);
        if(app.library()!=null)app.library().invalidate();
        var next = draftState();
        var document = history == null ? null : ConfigDocument.write(draft);
        var change = session.reconcile(observedState, next, baseline, pendingIntent);
        if (!change.changes().isEmpty()) {
            if (history != null && !replayingHistory) history.record(observedDocument);
            lastMutation = change;
            effectiveChanges = StudioSources.resolveChanges(observedState, next, change.changes());
            if ("hudinfo.error.library_changed".equals(errorKey)
                    && !dev.hudinfo.studio.ContentLibrary.hasPending(draft)) errorKey = null;
            draftChanged(change);
        }
        observedState = next;
        observedDocument = document;
        externalObserved = ConfigDocument.write(draft);
        pendingIntent = null;
    }

    protected void draftChanged(PreviewSession.Mutation change) {}

    final PreviewSession.Mutation lastMutation() { return lastMutation; }
    final java.util.List<StudioSources.ResolvedChange> effectiveChanges() { return effectiveChanges; }

    @Override public void tick() {
        super.tick();
        try {
            flushEdits();
            if (!stale && minecraft.gui.screen() == this && !session.isCurrent()) markStale();
        } catch (IOException ex) {
            pendingIntent = null;
            session.cancel();
            errorKey = "hudinfo.error.save";
        }
    }

    public enum TrialKind { HUD, MENU, CANVAS, NOTIFICATIONS }
    public record TrialAdmission(TrialKind kind,boolean available,String reason) {}
    protected static TrialKind trialKind(String id) {
        return switch (id == null ? "" : id) {
            case "main_menu","multiplayer_screen","pause_menu","chat","advancements_screen" -> TrialKind.MENU;
            default -> TrialKind.HUD;
        };
    }

    /** Pure eligibility for controls. Execution checks the context again and projects once, after flushing. */
    public final TrialAdmission trialAdmission(String id) { return checkTrial(id,true); }

    private TrialAdmission checkTrial(String id, boolean inspectDraft) {
        var client = net.minecraft.client.Minecraft.getInstance();
        var kind = trialKind(id);
        boolean menu = kind == TrialKind.MENU;
        String reason=null;
        if(client.gui.screen()!=this)reason="hudinfo.a2.try.editor";
        else if(app.configs().readOnly())reason=java.util.Objects.requireNonNullElse(app.configs().noticeKey(),"hudinfo.a2.try.read_only");
        else if(!session.isCurrent()||!canSubmit())reason="hudinfo.error.stale_draft";
        else if(!app.configs().current().enabled)reason="hudinfo.a2.try.disabled";
        else if(menu && ((id.equals("main_menu")||id.equals("multiplayer_screen"))?client.level!=null:client.level==null))reason="hudinfo.menu.try_context";
        else if(!menu&&(client.level==null||client.player==null))reason="hudinfo.menu.world_required";
        else if(!menu&&client.player.containerMenu!=client.player.inventoryMenu)reason="hudinfo.a2.try.menu";
        else if(client.player!=null&&!client.player.containerMenu.getCarried().isEmpty())reason="hudinfo.a2.try.cursor";
        else if (inspectDraft && (!hasDraftChanges() || !session.hasVisualChanges(draft))) reason="hudinfo.studio.try_hud_no_changes";
        return new TrialAdmission(kind,reason==null,reason==null?"hudinfo.studio.try_hud_help":reason);
    }
    public final void explainTrial(TrialAdmission admission){errorKey=admission.reason();}
    public final boolean startAdmittedTrial(String id, TrialKind expected) {
        var admission = checkTrial(id,false);
        if (!admission.available() || admission.kind()!=expected) {
            explainTrial(admission);
            return false;
        }
        return startTrial(expected==TrialKind.MENU);
    }
    // Resuming a suspended HUD trial has no mounted editor. The owner checks the player and revision.
    public final boolean startHudTrial(){return startTrial(false);}
    public final boolean startMenuTrial(){return startTrial(true);}
    private boolean startTrial(boolean screenPreview) {
        if (!screenPreview && minecraft.level == null || !canSubmit()) return false;
        try {
            flushEdits();
            if (hasDraftChanges() && session.publishTrial(app.hudPreview(), draft)) {
                errorKey = null;
                return true;
            }
            if (!session.isCurrent()) markStale();
            else errorKey = "hudinfo.studio.try_hud_no_changes";
        } catch (IOException | RuntimeException ex) {
            session.cancel();
            errorKey = "hudinfo.error.save";
            HudInfoClient.LOG.warn("Could not publish HUD preview", ex);
        }
        return false;
    }

    public final void endHudTrial() { session.cancel(); }

    protected void tooltip(Button button, String key) {
        button.setTooltip(Tooltip.create(Component.translatable(key)));
    }

    protected boolean canSubmit() {
        return !stale && !app.configs().readOnly();
    }

    protected void footer() {
        // Rejoining a trial may follow a legitimate save from the inventory.
        // Compare only the in-memory revision here. File validation remains at commit.
        if (!stale && !session.isCurrent()) invalidateDraft();
        if (stale) {
            int w = Math.min(112, (width - 24) / 3);
            int x = (width - 3 * w - 8) / 2;
            button(x, height - 25, w, Component.translatable("hudinfo.save"), this::submit).active = false;
            var current = button(x + w + 4, height - 25, w, Component.translatable("hudinfo.draft.open_current"), this::openCurrent);
            tooltip(current, "hudinfo.draft.open_current_help");
            button(x + 2 * w + 8, height - 25, w, Component.translatable("gui.cancel"), this::onClose);
            return;
        }
        int w = Math.min(150, (width - 30) / 2);
        var save = button(width / 2 - w - 4, height - 25, w,
            Component.translatable(appliesToParent() ? "hudinfo.draft.apply" : "hudinfo.save"), this::submit);
        save.active = canSubmit();
        if (appliesToParent()) tooltip(save, "hudinfo.draft.apply_help");
        button(width / 2 + 4, height - 25, w, Component.translatable("gui.cancel"), this::onClose);
    }

    /** A new file is a real operation even if its suggested name was accepted as-is. */
    protected boolean submitUnchanged(){return false;}
    private void submit() {
        if (!canSubmit() || minecraft.gui.screen() != this) return;
        if (hasDraftChanges()||submitUnchanged()) save();
        else leave();
    }

    protected void save() {
        try {
            flushEdits();
            if (appliesToParent()) {
                session.requireCurrent();
                draft.validate();
                applyToParent(() -> onSave.accept(ConfigStore.copy(draft)));
            } else {
                session.save(draft, value -> app.profiles().edit(value).draft());
                if (onSave != null) onSave.accept(ConfigStore.copy(app.configs().current()));
            }
            leave();
        } catch (ConfigStore.StaleDraftException ex) {
            markStale();
        } catch (dev.hudinfo.studio.ContentLibrary.ConflictException ex) {
            session.cancel();
            errorKey = LibraryScreen.conflictKey(ex, true);
        } catch (dev.hudinfo.studio.ContentLibrary.RecoveryException ex) {
            session.cancel();
            errorKey = "hudinfo.error.library_review";
            HudInfoClient.LOG.error("Library recovery incomplete for {} file(s). Check local definitions before retrying.", ex.getSuppressed().length);
        } catch (java.nio.file.FileSystemException | SecurityException ex) {
            session.cancel();
            errorKey = "hudinfo.error.save_access";
            HudInfoClient.LOG.warn("Settings write refused ({}). Draft kept.", ex.getClass().getSimpleName());
        } catch (ConfigStore.BoundsException | dev.hudinfo.studio.ContentLibrary.CatalogLimitException ex) {
            session.cancel();
            errorKey = ex instanceof ConfigStore.BoundsException
                    ? "hudinfo.error.save_bounds" : "hudinfo.error.library_bounds";
        } catch (IOException | RuntimeException ex) {
            session.cancel();
            HudInfoClient.LOG.error("Could not save HUDInfo settings ({}). Draft kept.", ex.getClass().getSimpleName());
            errorKey = "hudinfo.error.save";
        }
    }

    protected final void requireCurrentDraft() throws IOException { session.requireCurrent(); }

    protected final void applyToParent(Runnable writer) {
        if (parent instanceof ConfigScreen editor) editor.edit(PreviewSession.Intent.APPLY, writer);
        else writer.run();
    }

    protected final void markStale() {
        invalidateDraft();
        rebuildWidgets();
    }

    private void invalidateDraft() {
        session.cancel();
        stale = true;
        errorKey = app.configs().diskChanged()?"hudinfo.error.disk_changed":"hudinfo.error.stale_draft";
    }

    protected void loadCurrentDraft() throws IOException {
        draft = session.openCurrent();
        rememberDraft(configState(draft));
    }

    private void openCurrent() {
        confirm("hudinfo.draft.open_current", "hudinfo.draft.reload_confirm", "hudinfo.draft.reload",
            () -> {
                try {
                    app.configs().reloadIfChanged();
                    loadCurrentDraft();
                    stale = false;
                    errorKey = null;
                } catch (IOException ex) {
                    HudInfoClient.LOG.warn("Could not open current HUDInfo settings ({})", ex.getClass().getSimpleName());
                    errorKey = "hudinfo.draft.reload_error";
                }
                minecraft.gui.setScreen(this);
            });
    }

    private void confirm(String title, String message, String action, Runnable accepted) {
        rememberFocus();
        var keepEditing = Component.translatable("hudinfo.draft.keep");
        minecraft.gui.setScreen(ConfigScreen.studioDialog(new ConfirmScreen(confirmed -> {
            if (confirmed) accepted.run();
            else minecraft.gui.setScreen(this);
        }, Component.translatable(title), Component.translatable(message), Component.translatable(action), keepEditing) {
            @Override protected void setInitialFocus() {
                children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(button -> button.getMessage().equals(keepEditing)).findFirst().ifPresent(this::setInitialFocus);
            }
            @Override public boolean isPauseScreen() { return false; }
        }));
    }

    protected final void leave() {
        session.cancel();
        minecraft.gui.setScreen(parent);
    }

    @Override public void onClose() {
        if (minecraft.gui.screen() != this) return;
        if (hasDraftChanges()) {
            confirm("hudinfo.draft.unsaved",
                appliesToParent() ? "hudinfo.draft.discard_child" : "hudinfo.draft.discard_root",
                "hudinfo.draft.discard", this::leave);
        } else {
            leave();
        }
    }

    private void rememberFocus() {
        // Minecraft clears focus before invoking removed(), so capture it at the action boundary.
        focusBeforeLeaving = getFocused() instanceof AbstractWidget widget ? widget : null;
        focusIndex = focusBeforeLeaving == null ? -1 : children().indexOf(focusBeforeLeaving);
    }

    @Override protected void setInitialFocus() {
        var previous = focusBeforeLeaving;
        int index = focusIndex;
        focusBeforeLeaving = null;
        focusIndex = -1;
        if (previous != null) {
            if (index >= 0 && index < children().size() && children().get(index) instanceof AbstractWidget widget
                && widget.isActive() && sameControl(previous, widget)) {
                setInitialFocus(widget);
                return;
            }
            for (var child : children()) {
                if (child instanceof AbstractWidget widget && widget.isActive() && sameControl(previous, widget)) {
                    setInitialFocus(widget);
                    return;
                }
            }
        }
        super.setInitialFocus();
    }

    private static boolean sameControl(AbstractWidget first, AbstractWidget second) {
        if (first.getClass() != second.getClass()) return false;
        var previous = first.getMessage();
        var current = second.getMessage();
        return previous.equals(current) || previous.getContents() instanceof TranslatableContents oldLabel
            && current.getContents() instanceof TranslatableContents newLabel
            && oldLabel.getKey().equals(newLabel.getKey());
    }

    protected void heading(GuiGraphicsExtractor graphics) {
        graphics.centeredText(font, title, width / 2, 9, 0xFFFFFFFF);
        footerNotice(graphics);
    }

    protected static final int FOOTER_LINE_STEP = 10;

    protected final String footerNoticeKey() {
        return errorKey != null ? errorKey : app.configs().noticeKey();
    }

    protected void footerNotice(GuiGraphicsExtractor graphics) {
        String notice = footerNoticeKey();
        if (notice != null) {
            var lines = font.split(Component.translatable(notice), Math.max(1, width - 12));
            for (int i = 0; i < lines.size(); i++) {
                graphics.centeredText(font, lines.get(i), width / 2, height - 39 - (lines.size() - 1 - i) * FOOTER_LINE_STEP, 0xFFFFA070);
            }
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    protected final void moduleEnabledLink(int x, int y, int width, String id) {
        var module = draft.modules.get(id);
        boolean enabled = module == null || module.enabled;
        var link = button(x, y, width, Component.translatable("hudinfo.enabled",
            Component.translatable(enabled ? "options.on" : "options.off")).append(" ›"), () ->
                minecraft.gui.setScreen(new ModulesScreen(app, this, draft, value -> draft = value).openModule(id)));
        tooltip(link, "hudinfo.studio.module_enabled_help");
    }

    final void focusSetting(String key) {
        if(key.startsWith("@category:")&&this instanceof InventoryScreenSettings inventory){var widget=inventory.categoryControl(key.substring(10));if(widget!=null)setInitialFocus(widget);return;}
        for (var child : children()) {
            if (!(child instanceof AbstractWidget widget) || !widget.isActive() || !widget.visible
                    || !(widget.getMessage().getContents() instanceof TranslatableContents label)) continue;
            boolean inventoryMode = key.equals("@inventory_mode") && (label.getKey().startsWith("hudinfo.inventory.value.")
                || label.getKey().startsWith("hudinfo.presentation.mode."));
            boolean anchor=key.equals("@anchor")&&label.getKey().startsWith("hudinfo.anchor.");
            boolean orientation=key.equals("@native_orientation")&&(label.getKey().equals("hudinfo.native_slots.horizontal")||label.getKey().equals("hudinfo.native_slots.vertical"));
            if (key.equals(label.getKey()) || inventoryMode || anchor || orientation) {
                setInitialFocus(widget);
                return;
            }
        }
    }

    public HudConfig draft() { return draft; }
}

