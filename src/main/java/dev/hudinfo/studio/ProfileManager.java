package dev.hudinfo.studio;

import com.google.gson.*;
import dev.hudinfo.config.*;
import java.io.*;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Catalog + active configuration commit in the same ConfigStore transaction. No runtime renderer ownership. */
public final class ProfileManager {
    public static final String VANILLA="vanilla";
    public static final int VERSION=1, MAX_PROFILES=32;
    private final ConfigStore store;
    private final Path directory;
    private final java.util.function.Supplier<Set<String>> selectedResources;
    public record Summary(String id,String name,boolean builtin) {}
    public enum Scope { FULL, THEME, LAYOUT, BEHAVIOR }
    public ProfileManager(ConfigStore store){this(store,()->Set.of("vanilla"));}
    public ProfileManager(ConfigStore store,java.util.function.Supplier<Set<String>> selectedResources){this.store=store;this.selectedResources=Objects.requireNonNull(selectedResources);directory=store.path().toAbsolutePath().normalize().getParent().resolve("hudinfo-profiles");}
    public Path directory(){return directory;}
    /** Read a validated title without creating a mutable editing session. */
    public static Summary activeSummary(HudConfig draft) throws IOException {
        var library = catalog(draft.uiStudio);
        if (!library.has("activeId")) return null;
        String id = string(library,"activeId");
        var preset = BuiltinPresets.find(id);
        if (preset.isPresent()) return new Summary(id, preset.get().name(), true);
        var saved = library.getAsJsonObject("profiles").getAsJsonObject(id);
        return new Summary(id, string(saved,"name"), false);
    }
    public Session edit(HudConfig initial)throws IOException{return new Session(initial,store.revision());}
    public Session edit()throws IOException{
        var opened=store.openEditor();
        return new Session(opened.config(),opened.revision());
    }
    private static JsonObject empty(){var j=new JsonObject();j.addProperty("schemaVersion",VERSION);j.add("profiles",new JsonObject());return j;}
    private static String string(JsonObject value,String key)throws IOException{
        var item=ProfileState.required(value,key);if(!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString())throw new IOException("Expected text: "+key);return item.getAsString();
    }
    private static String name(String value)throws IOException{
        if(value==null || value.isBlank() || value.length()>48 || value.codePoints().anyMatch(Character::isISOControl))throw new IOException("Profile name must contain 1–48 printable characters");
        return value.strip();
    }
    private static void version(JsonObject value)throws IOException{
        var v=ProfileState.required(value,"schemaVersion");if(!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber() || !v.getAsBigDecimal().equals(java.math.BigDecimal.ONE))throw new IOException("Unsupported profile schema");
    }
    private static boolean userId(String value){return value!=null && value.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
    private static JsonObject record(String id,String name,ProfileState state){var j=new JsonObject();j.addProperty("schemaVersion",VERSION);j.addProperty("id",id);j.addProperty("name",name);j.add("state",state.json());return j;}
    private static void validateRecord(JsonObject value)throws IOException{
        version(value);String id=string(value,"id");if(!userId(id) && !BuiltinPresets.contains(id))throw new IOException("Invalid profile id");name(string(value,"name"));StylePackage.validate(value.get("stylePack"));ProfileState.read(ProfileState.object(value,"state"));
    }
    private static JsonObject catalog(JsonElement value)throws IOException{
        if(value!=null && !value.isJsonNull() && !value.isJsonObject())throw new IOException("Invalid profile catalog; ordinary settings remain available");
        var j=value==null||value.isJsonNull()?empty():BoundedJson.check(value.getAsJsonObject(),BoundedJson.CATALOG_BYTES);version(j);
        var profiles=ProfileState.object(j,"profiles");if(profiles.size()>MAX_PROFILES)throw new IOException("Too many profiles");
        for(var e:profiles.entrySet()){
            if(!userId(e.getKey()) || !e.getValue().isJsonObject())throw new IOException("Invalid catalog id");
            var p=e.getValue().getAsJsonObject();validateRecord(p);if(!e.getKey().equals(string(p,"id")))throw new IOException("Mismatched profile id");
        }
        if(j.has("activeId")){String id=string(j,"activeId");if(!BuiltinPresets.contains(id) && !profiles.has(id))throw new IOException("Missing active profile");}
        if(j.has("previous")){
            var previous=ProfileState.object(j,"previous");ProfileState.read(ProfileState.object(previous,"state"));
            if(previous.has("activeId") && !BuiltinPresets.contains(string(previous,"activeId")) && !userId(string(previous,"activeId")))throw new IOException("Invalid previous profile id");
        }
        return j;
    }
    // Keep source identity with the existing undo capsule. Never copy file operations or the whole catalog.
    static JsonObject previous(HudConfig working,JsonObject library){
        return previous(ProfileState.capture(working), library);
    }
    private static JsonObject previous(ProfileState current,JsonObject library){
        var p=new JsonObject();
        p.add("state",current.json());
        if(library.has("activeId"))p.add("activeId",library.get("activeId").deepCopy());
        if(library.get("externalContent") instanceof JsonObject refs){
            var sources=new JsonObject();
            for(String k:List.of("profile","theme","style"))if(refs.has(k))sources.add(k,refs.get(k).deepCopy());
            if(!sources.isEmpty())p.add("externalContent",sources);
        }
        return p;
    }
    public final class Session {
        private final long revision;
        private JsonObject library;
        private HudConfig working;
        private boolean committed;
        private Session(HudConfig initial,long expectedRevision)throws IOException{
            revision=expectedRevision;working=ConfigStore.copy(initial);working.validate();library=catalog(initial.uiStudio);
        }
        public HudConfig current(){return ConfigStore.copy(working);}
        public String activeId(){return library.has("activeId")?library.get("activeId").getAsString():null;}
        public record ActivePreview(HudConfig value, boolean modified) {}
        /** One detached projection supplies the selected sample and the label for the same active profile. */
        public ActivePreview activePreview() throws IOException {
            String id = activeId();
            if (id == null) return null;
            var current = ProfileState.capture(working);
            var target = state(id).forFullApply(current).materialize();
            var sample = ConfigDocument.retainUnknown(working,target);
            return new ActivePreview(sample,!same(current,ProfileState.capture(checked(sample))));
        }
        public boolean modified() throws IOException {
            var active = activePreview();
            return active != null && active.modified();
        }
        private boolean same(ProfileState a,ProfileState b)throws IOException{return ConfigDocument.write(a.materialize()).equals(ConfigDocument.write(b.materialize()));}
        private JsonObject profiles(){return library.getAsJsonObject("profiles");}
        public List<Summary> list(){
            var list=new ArrayList<Summary>();for(var p:BuiltinPresets.all())list.add(new Summary(p.id(),p.name(),true));
            for(var e:profiles().entrySet())list.add(new Summary(e.getKey(),e.getValue().getAsJsonObject().get("name").getAsString(),false));return List.copyOf(list);
        }
        private JsonObject user(String id)throws IOException{
            if(!userId(id) || !profiles().has(id))throw new IOException("Unknown or protected profile");return profiles().getAsJsonObject(id);
        }
        private ProfileState state(String id)throws IOException{var preset=BuiltinPresets.find(id);if(preset.isPresent()){var p=preset.get();return p.version()>=15?ProfileState.capture(ProfileCompositions.resolve(id,p.state().materialize(),working)):p.state();}return ProfileState.read(ProfileState.object(user(id),"state"));}
        public HudConfig preview(String id)throws IOException{return ConfigDocument.retainUnknown(working,state(id).forFullApply(ProfileState.capture(working)).materialize());}
        private JsonObject recordFor(String id)throws IOException{
            var preset=BuiltinPresets.find(id);if(preset.isEmpty())return user(id).deepCopy();
            var p=preset.get();var result=record(id,p.name(),p.version()>=15?state(id):p.state());result.addProperty("presetVersion",p.version());result.addProperty("category",p.category());result.addProperty("sourcePreset",p.id());return result;
        }
        private String add(JsonObject profile)throws IOException{
            if(profiles().size()>=MAX_PROFILES)throw new IOException("Profile limit reached");
            String id=UUID.randomUUID().toString();var copy=profile.deepCopy();copy.addProperty("id",id);profiles().add(id,copy);return id;
        }
        private void activate(String id){
            if(library.get("externalContent") instanceof JsonObject refs)refs.remove("profile");
            library.addProperty("activeId",id);
        }
        public String create(String name)throws IOException{
            String id=add(record(UUID.randomUUID().toString(),name(name),ProfileState.capture(working)));activate(id);return id;
        }
        public String duplicate(String id,String name)throws IOException{
            var p=recordFor(id);p.addProperty("name",name(name));return add(p);
        }
        public void rename(String id,String value)throws IOException{user(id).addProperty("name",name(value));}
        public void delete(String id)throws IOException{user(id);profiles().remove(id);if(id.equals(activeId()))library.remove("activeId");}
        public void saveCurrent(String id)throws IOException{user(id).add("state",state(id).updated(working).json());activate(id);}
        private JsonObject previous(){return ProfileManager.previous(working,library);}
        public void apply(String id)throws IOException{apply(id,Scope.FULL);}
        public void checkResources(String id) throws IOException {
            // Built-in recipes have no stylePack. Checking a user package must not construct another full recipe.
            StylePackage.compatible(BuiltinPresets.contains(id) ? null : user(id).get("stylePack"),selectedResources.get());
        }
        public void apply(String id,Scope scope)throws IOException{
            checkResources(id);
            var source=state(id);var current=ProfileState.capture(working);
            var composed=switch(scope){case FULL->source.forFullApply(current);case THEME->current.withTheme(source);case LAYOUT->current.withLayout(source);case BEHAVIOR->current.withBehavior(source);};
            HudConfig next=checked(ConfigDocument.retainUnknown(working,composed.materialize()));
            var previous=ProfileManager.previous(current,library);working=next;library.add("previous",previous);
            // A widget recipe uses forFullApply(), which deliberately retains the current theme.
            if(scope==Scope.FULL)activate(id);
            if(scope==Scope.THEME&&library.get("externalContent") instanceof JsonObject refs){
                refs.remove("theme");refs.remove("style");
            }
        }
        private HudConfig checked(HudConfig next)throws IOException{return ProfileState.checkedConfig(ProfileState.capture(next).json());}
        public boolean canRestore(){return library.has("previous");}
        public void restorePrevious()throws IOException{
            var p=ProfileState.object(library,"previous").deepCopy();HudConfig next=ProfileState.read(ProfileState.object(p,"state")).materialize();
            next=checked(ConfigDocument.retainUnknown(working,next));var previous=previous();working=next;library.add("previous",previous);library.remove("activeId");
            if(library.get("externalContent") instanceof JsonObject refs){
                refs.remove("profile");refs.remove("theme");refs.remove("style");
            }
            if(p.get("externalContent") instanceof JsonObject prior){
                if(!library.has("externalContent"))library.add("externalContent",new JsonObject());
                var refs=ProfileState.object(library,"externalContent");
                for(String key:List.of("theme","style","profile"))if(prior.get(key) instanceof JsonPrimitive value&&value.isString())
                    refs.add(key,value.deepCopy());
            }
            if(p.has("activeId")){String id=p.get("activeId").getAsString();if(BuiltinPresets.contains(id)||profiles().has(id))activate(id);}
        }
        public String importJson(String json)throws IOException{
            var p=BoundedJson.parse(json,BoundedJson.PROFILE_BYTES);validateRecord(p);StylePackage.compatible(p.get("stylePack"),selectedResources.get());return add(p);
        }
        public String exportJson(String id)throws IOException{
            var p=recordFor(id);validateRecord(p);
            return new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(p);
        }
        public String importFile(String filename)throws IOException{
            Path file=safeFile(filename);if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || !file.toRealPath().equals(file))throw new IOException("Expected a regular profile file");
            byte[] bytes;try(var channel=Files.newByteChannel(file,Set.of(StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS));var input=Channels.newInputStream(channel)){
                bytes=input.readNBytes(BoundedJson.PROFILE_BYTES+1);
            }
            if(bytes.length>BoundedJson.PROFILE_BYTES)throw new IOException("Profile file is too large");
            String text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString();
            return importJson(text);
        }
        public String exportFile(String id)throws IOException{
            String text=exportJson(id);BoundedJson.parse(text,BoundedJson.PROFILE_BYTES);
            String filename="profile-"+id+"-"+UUID.randomUUID().toString().substring(0,8)+".json";
            Path destination=safeFile(filename);Path temporary=Files.createTempFile(directory,"export-",".tmp");
            try{Files.writeString(temporary,text,StandardCharsets.UTF_8);Files.move(temporary,destination,StandardCopyOption.ATOMIC_MOVE);}
            finally{Files.deleteIfExists(temporary);}return filename;
        }
        public void commit()throws IOException{
            if(committed)throw new IOException("Session already committed");
            var checked=catalog(library);HudConfig next=ConfigStore.copy(working);next.uiStudio=checked;
            store.saveProfileTransaction(next,revision);committed=true;
        }
        public HudConfig draft()throws IOException{var next=ConfigStore.copy(working);next.uiStudio=catalog(library);return next;}
        public JsonObject metadata(String id)throws IOException{var value=recordFor(id).get("stylePack");return value==null?new JsonObject():value.getAsJsonObject().deepCopy();}
        public void metadata(String id,JsonObject value)throws IOException{var target=user(id);if(value==null||value.isEmpty()){target.remove("stylePack");return;}StylePackage.compatible(value,selectedResources.get());target.add("stylePack",value.deepCopy());}
    }
    private Path safeFile(String name)throws IOException{
        if(name==null || !name.matches("[a-zA-Z0-9][a-zA-Z0-9._-]{0,95}\\.json") || name.contains("..") || name.matches("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])\\..*"))throw new IOException("Use a plain JSON filename");
        Files.createDirectories(directory);
        if(Files.isSymbolicLink(directory) || !directory.toRealPath().equals(directory))throw new IOException("Linked profile directory is not supported");
        Path file=directory.resolve(name).normalize();if(!file.getParent().equals(directory) || Files.isSymbolicLink(file))throw new IOException("Unsafe profile path");return file;
    }
}
