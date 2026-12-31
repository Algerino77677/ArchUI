package dev.hudinfo.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.CharBuffer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ConfigStore {
    private static final Logger LOG = LoggerFactory.getLogger("HUDInfo/Config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path path;
    private HudConfig current = new HudConfig();
    private boolean readOnly;
    private String noticeKey;
    private long revision;
    private long inventoryRevision;
    private long inventoryStyleRevision;
    private java.util.Map<String, InventoryDependencies.Revisions> inventoryContexts = java.util.Map.of();
    private long nativeHudRevision;
    private long nativeStatusRevision;
    private boolean snapshot;
    // Empty means the destination was absent. Keep only digests, never the last eight MiB.
    private String diskStamp="";
    private String modelStamp;
    private boolean diskChanged;
    public synchronized boolean diskChanged(){return diskChanged;}
    private static String stamp(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch(java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private String onDisk() throws IOException {
        try {return stamp(RootConfigInput.bytes(path));}
        catch(NoSuchFileException missing){
            if(Files.notExists(path,LinkOption.NOFOLLOW_LINKS))return "";
            throw missing;
        }
    }
    private void checkDisk() throws IOException {
        try { if(diskStamp.equals(onDisk())){diskChanged=false;return;} }
        catch(RootConfigInput.Rejected rejected){ LOG.warn("Config changed beyond the supported read budget"); }
        diskChanged=true;
        throw new StaleDraftException();
    }
    /** Called only after the user accepts the existing discard/reload confirmation.
     * A missing, malformed or future file must not cause a write or lose the draft. */
    public synchronized void reloadIfChanged() throws IOException {
        if(!diskChanged||snapshot||readOnly)return;
        try {
            var bytes=RootConfigInput.bytes(path);
            var json=RootConfigInput.decode(bytes);
            RootConfigInput.validate(json);
            var document=JsonParser.parseReader(Reader.of(json)).getAsJsonObject();
            int version=document.has("schemaVersion")?document.get("schemaVersion").getAsBigDecimal().intValueExact():0;
            if(version>HudConfig.VERSION)throw new IOException("External config requires a newer version");
            migrate(document,version);
            var loaded=ConfigDocument.read(document);loaded.validate();
            var nextStamp=stamp(bytes);
            if(!nextStamp.equals(onDisk()))throw new IOException("Configuration changed again during reload");
            publish(loaded);
            diskStamp=nextStamp;
            modelStamp=stamp(ConfigDocument.text(loaded).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            diskChanged=false;noticeKey=null;
        }catch(RuntimeException invalid){throw new IOException("Cannot read the externally edited configuration",invalid);}
    }

    public ConfigStore(Path path) { this.path = path; }
    /** Isolated preview data; load/save can never touch a file. */
    public static ConfigStore snapshot(HudConfig config){var store=new ConfigStore(Path.of(".hudinfo-preview"));store.current=copy(config);store.current.validate();store.snapshot=true;store.readOnly=true;return store;}
    private dev.hudinfo.studio.ContentLibrary externalLibrary;
    public void externalLibrary(dev.hudinfo.studio.ContentLibrary library){externalLibrary=library;}
    public void externalContentChanged(){inventoryRevision++;inventoryStyleRevision++;nativeHudRevision++;nativeStatusRevision++;}
    public HudConfig current() { return externalLibrary==null?current:externalLibrary.effective(current); }
    public long revision() { return revision; }
    public long inventoryRevision() { return inventoryRevision; }
    public long inventoryStyleRevision() { return inventoryStyleRevision; }
    public InventoryDependencies.Revisions inventoryContext(String context) {
        return inventoryContexts.getOrDefault(context, InventoryDependencies.Revisions.INITIAL);
    }
    public long nativeHudRevision() { return nativeHudRevision; }
    public long nativeStatusRevision() { return nativeStatusRevision; }

    private void publish(HudConfig next) {
        var before = ConfigDocument.write(current);
        var after = ConfigDocument.write(next);
        boolean enabled = differs(before, after, "enabled");
        boolean theme = differs(before, after, "theme") || differs(before, after, "customStyle");
        var oldInventory = inventory(before);
        var newInventory = inventory(after);
        if (enabled || inventoryGeometryChanged(oldInventory, newInventory)) inventoryRevision++;
        if (theme || !Objects.equals(oldInventory, newInventory)) inventoryStyleRevision++;
        boolean vanilla = differs(before, after, "vanillaHud");
        if (enabled || vanilla) nativeHudRevision++;
        if (enabled || vanilla || theme || differs(before, after, "indicatorTheme")
                || differs(before, after, "indicatorLayout")) nativeStatusRevision++;
        inventoryContexts = InventoryDependencies.update(inventoryContexts, current, next);
        current = next;
        revision++;
    }

    private static boolean differs(JsonObject before, JsonObject after, String key) {
        return !Objects.equals(before.get(key), after.get(key));
    }

    private static JsonObject inventory(JsonObject document) {
        var modules = document.getAsJsonObject("modules");
        return modules != null && modules.get("inventory_ui") instanceof JsonObject value ? value : null;
    }

    private static boolean inventoryGeometryChanged(JsonObject before, JsonObject after) {
        if (before == null || after == null) return !Objects.equals(before, after);
        return differs(before, after, "enabled") || differs(before, after, "layout") || differs(before, after, "settings");
    }
    public String noticeKey() { return noticeKey; }
    public boolean readOnly() { return readOnly; }
    public Path path() { return path; }
    public static HudConfig copy(HudConfig config) { return ConfigDocument.copy(config); }

    public record EditorDraft(HudConfig config, long revision) {}

    public synchronized EditorDraft openEditor() {
        return new EditorDraft(copy(current()), revision);
    }

    public static final class StaleDraftException extends IOException {
        private StaleDraftException() { super("Settings changed while the draft was open"); }
    }

    @FunctionalInterface
    public interface PresentationDraft {
        HudConfig prepare(HudConfig draft) throws IOException;
    }

    public synchronized void load() {
        if(snapshot)return;
        readOnly = false;
        diskChanged=false;modelStamp=null;diskStamp="";
        noticeKey = null;
        final CharBuffer json;
        try {
            var bytes=RootConfigInput.bytes(path);
            diskStamp=stamp(bytes);
            json = RootConfigInput.decode(bytes);
        } catch (NoSuchFileException ex) {
            if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
                failRead(ex);
                return;
            }
            try { save(new HudConfig()); }
            catch (IOException saveError) { failRead(saveError); }
            return;
        } catch (RootConfigInput.Rejected ex) {
            reject(ex);
            return;
        } catch (IOException ex) {
            failRead(ex);
            return;
        }
        try {
            RootConfigInput.validate(json);
            JsonObject root = JsonParser.parseReader(Reader.of(json)).getAsJsonObject();
            var rawVersion = root.has("schemaVersion") ? root.get("schemaVersion").getAsBigDecimal() : BigDecimal.ZERO;
            if (rawVersion.compareTo(BigDecimal.valueOf(HudConfig.VERSION)) > 0) {
                if (revision > 0) publish(new HudConfig());
                readOnly = true;
                noticeKey = "hudinfo.error.future_config";
                LOG.error("Config schema {} is newer than {}. Original file preserved, saving disabled.", rawVersion, HudConfig.VERSION);
                return;
            }
            migrate(root, rawVersion.intValueExact());
            HudConfig loaded = ConfigDocument.read(root);
            loaded.validate();
            modelStamp=stamp(ConfigDocument.text(loaded).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            publish(loaded);
        } catch (RootConfigInput.Rejected ex) {
            reject(ex);
        } catch (IOException | RuntimeException ex) {
            LOG.error("Invalid HUDInfo config ({}). Recovering defaults with a backup.", ex.getClass().getSimpleName());
            try {
                checkDisk();
                Path backup = path.resolveSibling(path.getFileName() + ".broken-" + UUID.randomUUID());
                Files.copy(path, backup);
                save(new HudConfig());
                noticeKey = "hudinfo.notice.recovered";
            } catch (IOException backupError) { failRead(backupError); }
        }
    }

    private static void migrate(JsonObject root, int version) {
        if (version < 0) throw new IllegalArgumentException("Negative config version");
        // Version 0 was an unversioned draft. Keep fields and supply defaults for missing ones.
        if (version == 0) root.addProperty("schemaVersion", 1);
        // Additive migration: preserve all Stage 1 layouts, enabled flags and styles.
        if (version <= 1) root.addProperty("schemaVersion", 2);
        // Future migrations belong here, one version at a time.
    }

    private void reject(RootConfigInput.Rejected ex) {
        if (revision > 0) publish(new HudConfig());
        readOnly = true;
        noticeKey = "hudinfo.error.config_rejected";
        LOG.warn("HUDInfo config refused ({}). Original file preserved.", ex.getMessage());
    }

    private void failRead(IOException ex) {
        if (revision > 0) publish(new HudConfig());
        readOnly = true;
        noticeKey = "hudinfo.error.config_access";
        LOG.error("Cannot safely access HUDInfo config ({}). Saving disabled to preserve existing data.", ex.getClass().getSimpleName());
    }

    /** Commit only after the replacement succeeds. A failed save leaves live state untouched. */
    public synchronized void save(HudConfig draft) throws IOException { write(prepare(draft, false)); }

    /** Compare and commit while holding the same monitor as direct writers and profile commits. */
    public synchronized void saveEditor(HudConfig draft, long expectedRevision, PresentationDraft presentation) throws IOException {
        requireRevision(expectedRevision);
        if (externalLibrary != null && dev.hudinfo.studio.ContentLibrary.hasPending(draft)) {
            externalLibrary.commit(draft, new dev.hudinfo.studio.ContentLibrary.Commit() {
                private Prepared prepared;
                @Override public void preflight(HudConfig clean) throws IOException {
                    checkDisk();
                    prepared = prepareEditor(clean, presentation);
                }
                @Override public void save(HudConfig clean) throws IOException {
                    requireRevision(expectedRevision);
                    if(prepared==null)checkDisk();
                    write(prepared);
                }
            });
            externalContentChanged();
            return;
        }
        Prepared prepared = prepareEditor(draft, presentation);
        requireRevision(expectedRevision);
        write(prepared);
    }

    private Prepared prepareEditor(HudConfig draft, PresentationDraft presentation) throws IOException {
        if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                && ConfigDocument.write(current).equals(ConfigDocument.write(draft))) return null;
        if (ContainerPresentationOptions.requiresTransaction(current, draft))
            return prepare(presentation.prepare(draft), true);
        return prepare(draft, !Objects.equals(draft.uiStudio, current.uiStudio));
    }

    synchronized void requireRevision(long expectedRevision) throws IOException {
        if (revision != expectedRevision) throw new StaleDraftException();
        if (readOnly) throw new IOException("Configuration is read-only");
    }

    /** Profile operations use one atomic config replacement, including catalog and active state. */
    public synchronized void saveProfileTransaction(HudConfig draft, long expectedRevision) throws IOException {
        requireRevision(expectedRevision);
        write(prepare(draft, true));
    }

    public static final class BoundsException extends IOException {
        private BoundsException(IOException cause) { super("Configuration exceeds supported output limits", cause); }
    }

    private record Prepared(HudConfig config, byte[] bytes, boolean atomic) {}

    private Prepared prepare(HudConfig draft, boolean atomic) throws IOException {
        if (readOnly) throw new IOException("Configuration is read-only");
        HudConfig validated = copy(draft);
        validated.validate();
        if (atomic && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                && ConfigDocument.write(current).equals(ConfigDocument.write(validated))) return null;
        try {
            return new Prepared(validated, RootConfigInput.encode(ConfigDocument.text(validated)), atomic);
        } catch (IOException rejected) {
            throw new BoundsException(rejected);
        }
    }

    private void write(Prepared pending) throws IOException {
        if (pending == null) return;
        checkDisk();
        String nextStamp=stamp(pending.bytes());
        if(nextStamp.equals(modelStamp))return;
        HudConfig validated = pending.config();
        if (pending.atomic() && Files.exists(path)) {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsafe config target");
            Files.copy(path, path.resolveSibling(path.getFileName()+".before-profile-"+UUID.randomUUID()+".bak"));
        }
        Files.createDirectories(path.toAbsolutePath().getParent());
        Path temporary = Files.createTempFile(path.toAbsolutePath().getParent(), "hudinfo-", ".tmp");
        try {
            try (var out=java.nio.channels.FileChannel.open(temporary, java.nio.file.StandardOpenOption.WRITE,
                    java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS)) {
                var data=java.nio.ByteBuffer.wrap(pending.bytes());
                while(data.hasRemaining())if(out.write(data)<=0)throw new IOException("Configuration write made no progress");
                out.force(true);
            }
            checkDisk();
            try { Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) {
                if (pending.atomic()) throw ex;
                checkDisk();
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            for (var entry : validated.modules.entrySet()) {
                var old = current.modules.get(entry.getKey());
                if (old == null) continue;
                if (old.settings.toString().equals(entry.getValue().settings.toString())) {
                    // Provider caches use the settings object as a key. Presentation-only edits
                    // keep it stable while publishing a new module with its updated layout/style.
                    entry.getValue().settings = old.settings;
                }
            }
            diskStamp=nextStamp;modelStamp=nextStamp;
            publish(validated);
        } finally { Files.deleteIfExists(temporary); }
    }
}
