package dev.hudinfo.studio;

import com.google.gson.*;
import dev.hudinfo.config.*;
import dev.hudinfo.theme.*;
import java.io.*;
import java.nio.channels.Channels;
import java.nio.charset.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;

/** Bounded external definitions over canonical ConfigDocument/ProfileState. No executable plugins. */
public final class ContentLibrary {
    public static final int MAX_BYTES=262144,MAX_FILES=96,MAX_TOTAL_BYTES=2097152,MAX_EDITS=8;
    public static final List<String> KINDS=List.of("theme","style","profile","widget");
    public static final List<String> PALETTE=List.of("background","surface","accent","text","muted","line");
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().serializeNulls().create();
    private final Path gameDir,root;
    private final JsonObject standardState;
    // Revision of the exact bytes used to populate the editor, not a later re-read.
    private Map<Path,String> loadedHashes=Map.of();
    private Set<String> ambiguousIds=Set.of();
    private final String draftKey=UUID.randomUUID().toString();
    private volatile Snapshot snapshot=new Snapshot(0,Map.of(),List.of());
    private final IdentityHashMap<HudConfig,HudConfig> effective=new IdentityHashMap<>();
    private Map<String,dev.hudinfo.widget.WidgetDefinition> widgetDefinitions=Map.of();
    private final IdentityHashMap<HudConfig,Map<String,dev.hudinfo.widget.WidgetDefinition>> widgetDrafts=new IdentityHashMap<>();
    public synchronized dev.hudinfo.widget.WidgetDefinition widget(HudConfig c,String id){
        if(!hasPending(c))return widgetDefinitions.get(id);
        var cached=widgetDrafts.get(c);if(cached==null){
            var next=new LinkedHashMap<>(widgetDefinitions);
            if(c.uiStudio instanceof JsonObject ui&&ui.get("externalPending") instanceof JsonArray ops)for(var raw:ops){
                var op=raw.getAsJsonObject();if(!"widget".equals(op.get("kind").getAsString()))continue;
                for(var e:snapshot.entries().values())if(e.kind().equals("widget")&&e.path()!=null&&e.path().getFileName().toString().equals(op.get("filename").getAsString()))next.remove(e.id());
                if(!op.get("delete").getAsBoolean())try{var def=dev.hudinfo.widget.WidgetDefinition.parse(validate(op.getAsJsonObject("data"),"widget"));next.put(def.id(),def);}catch(IOException|RuntimeException ignored){}
            }
            if(widgetDrafts.size()>=16)widgetDrafts.clear();cached=Map.copyOf(next);widgetDrafts.put(c,cached);
        }return cached.get(id);
    }
    public Entry widgetEntry(HudConfig c,String id){return referenced(c,"widget",id);}

    /** Effective choices for a Studio draft. Pending files are visible before Save without
     * modifying the disk catalog or granting another replacement permission. */
    public synchronized List<Entry> choices(HudConfig c,String kind){
        var result=new LinkedHashMap<String,Entry>();
        for(var e:snapshot.entries().values())if(kind.equals(e.kind()))result.put(e.id(),e);
        if(c.uiStudio instanceof JsonObject ui&&ui.get("externalPending") instanceof JsonArray edits){
            for(var raw:edits){
                try{
                    var op=raw.getAsJsonObject();
                    if(!kind.equals(text(op,"kind",16)))continue;
                    verifyIssued(op);
                    String id=text(op,"id",128);
                    if(op.get("delete").getAsBoolean())result.remove(id);
                    else result.put(id,entry(op.getAsJsonObject("data"),null,"DRAFT"));
                }catch(IOException|RuntimeException invalid){/* Save preflight reports invalid operations. */}
            }
        }
        return List.copyOf(result.values());
    }
    public Entry choice(HudConfig c,String kind,String id){
        if(id==null)return null;
        if(!hasPending(c))return find(kind,id);
        for(var e:choices(c,kind))if(id.equals(e.id()))return e;
        return null;
    }
    public static void favorite(HudConfig config,String id,boolean keep)throws IOException{
        var library=studio(config);
        var old=library.get("themeFavorites");
        if(old!=null&&!old.isJsonArray())throw new IOException("Invalid favorites");
        var list=old==null?new JsonArray():old.getAsJsonArray().deepCopy();
        list.asList().removeIf(v->v.isJsonPrimitive()&&v.getAsString().equals(id));
        if(keep)list.add(id);
        library.add("themeFavorites",list);
    }
    public static void detach(HudConfig c,String kind){
        if(c.uiStudio instanceof JsonObject s&&s.get("externalContent") instanceof JsonObject r)r.remove(kind);
    }
    public record Entry(String id,String kind,String name,String description,String origin,Path path,JsonObject data){
        public Entry{data=data.deepCopy();}
        @Override public JsonObject data(){return data.deepCopy();}
    }
    public record Problem(String path,String id,String message){}
    public record Snapshot(long revision,Map<String,Entry> entries,List<Problem> problems){
        public Snapshot{entries=Collections.unmodifiableMap(new LinkedHashMap<>(entries));problems=List.copyOf(problems);}
    }
    public ContentLibrary(Path gameDir)throws IOException{
        this.gameDir=gameDir.toAbsolutePath().normalize().toRealPath();root=this.gameDir.resolve("ArchUI");
        var c=new HudConfig();c.validate();standardState=ProfileState.capture(c).json();
    }
    public Path root(){return root;}
    public Snapshot snapshot(){return snapshot;}
    public synchronized void invalidate(){effective.clear();widgetDrafts.clear();}
    private static String key(String kind,String id){return kind+"/"+id;}
    public Entry find(String kind,String id){return snapshot.entries().get(key(kind,id));}
    private static String text(JsonObject j,String k,int max)throws IOException{
        var v=j.get(k);if(!(v instanceof JsonPrimitive p)||!p.isString())throw new IOException("Missing/invalid "+k);
        String s=p.getAsString();if(s.isBlank()||s.length()>max||s.codePoints().anyMatch(Character::isISOControl))throw new IOException("Invalid "+k);return s;
    }
    private static boolean id(String s){return s.matches("[a-z0-9_.-]{1,40}:[a-z0-9_./-]{1,80}")&&!s.contains("..")&&!s.endsWith("/");}
    public JsonObject validate(JsonObject input,String expected)throws IOException{
        var j=BoundedJson.check(input,MAX_BYTES);
        try{
            if(!j.has("schemaVersion")||!j.get("schemaVersion").isJsonPrimitive()||!j.get("schemaVersion").getAsJsonPrimitive().isNumber()||j.get("schemaVersion").getAsBigDecimal().compareTo(java.math.BigDecimal.ONE)!=0)throw new IOException("Unsupported schemaVersion");
            String kind=text(j,"kind",16);if(!KINDS.contains(kind)||!kind.equals(expected))throw new IOException("Wrong kind");
            String identity=text(j,"id",128);if(!id(identity)||identity.startsWith("builtin:"))throw new IOException("Invalid/reserved id");
            text(j,"displayName",80);if(!j.has("description")||!j.get("description").isJsonPrimitive()||!j.get("description").getAsJsonPrimitive().isString()||j.get("description").getAsString().length()>512)throw new IOException("Invalid description");
            if(j.has("author"))text(j,"author",96);
            if(kind.equals("theme")){
                var p=ProfileState.object(j,"palette");for(String k:PALETTE)color(p,k);
                var style=ProfileState.object(j,"style");var parsed=new Gson().fromJson(style,ThemeStyle.class);if(parsed==null)throw new IOException("Invalid theme style");
                for(String k:List.of("background","text","accent","border"))color(style,k);
                // Same canonical type/range validation used by profile import. Unknown fields remain in file.
                var state=standardState.deepCopy();state.getAsJsonObject("theme").add("customStyle",style.deepCopy());state.getAsJsonObject("theme").addProperty("global","CUSTOM");ProfileState.read(state);
            }else if(kind.equals("widget")){dev.hudinfo.widget.WidgetDefinition.parse(j);}
            else{
                ProfileState.read(ProfileState.object(j,"state"));
                var scope=ProfileManager.Scope.valueOf(text(j,"scope",16));if(kind.equals("style")&&scope!=ProfileManager.Scope.THEME)throw new IOException("Unsupported style scope;use THEME");
            }
            if(j.has("requires")){var deps=ProfileState.object(j,"requires");for(var e:deps.entrySet()){if(!List.of("theme","style").contains(e.getKey())||!e.getValue().isJsonPrimitive()||!e.getValue().getAsJsonPrimitive().isString()||!id(e.getValue().getAsString()))throw new IOException("Invalid dependency");}}
            return j;
        }catch(RuntimeException ex){throw new IOException("Invalid/unsupported "+expected+": "+ex.getMessage(),ex);}
    }
    private static void color(JsonObject p,String key)throws IOException{if(!text(p,key,6).matches("[a-fA-F0-9]{6}"))throw new IOException("Invalid color token "+key);}
    private void directory(Path path,boolean create)throws IOException{
        if(!path.startsWith(root)||!root.startsWith(gameDir))throw new IOException("Outside library");
        Path cursor=gameDir;for(Path part:gameDir.relativize(path)){
            cursor=cursor.resolve(part);if(!Files.exists(cursor,LinkOption.NOFOLLOW_LINKS)&&create)Files.createDirectory(cursor);
            if(!Files.isDirectory(cursor,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(cursor)||!cursor.toRealPath().equals(cursor))throw new IOException("Unsafe/read-only library directory: "+cursor.getFileName());
        }
    }
    private static boolean validName(String filename){
        if(!filename.matches("[a-zA-Z0-9][a-zA-Z0-9_.-]{0,100}\\.json")||filename.contains(".."))return false;
        String stem=filename.substring(0,filename.indexOf('.')).toUpperCase(Locale.ROOT);
        return !stem.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]");
    }
    private Path file(String kind,String filename,boolean create)throws IOException{
        if(!KINDS.contains(kind)||!validName(filename))throw new ConflictException(ConflictException.Reason.FILENAME);
        var dir=root.resolve(kind+"s");directory(dir,create);return dir.resolve(filename);
    }
    private byte[] bytes(Path p)throws IOException{
        directory(p.getParent(),false);
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(p)||!p.toRealPath().equals(p))throw new IOException("Expected regular non-link file");
        if(Files.size(p)>MAX_BYTES)throw new IOException("Oversized file");
        try(var ch=Files.newByteChannel(p,Set.of(StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS));var in=Channels.newInputStream(ch)){
            var b=in.readNBytes(MAX_BYTES+1);if(b.length>MAX_BYTES)throw new IOException("Oversized file");return b;
        }
    }
    public JsonObject readFile(String kind,String filename)throws IOException{
        return decode(kind,bytes(file(kind,filename,false)));
    }
    private JsonObject decode(String kind,byte[] b)throws IOException{
        String value=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(b)).toString();
        return validate(BoundedJson.parse(value,MAX_BYTES),kind);
    }
    private static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception ex){throw new IllegalStateException(ex);}}
    private JsonObject base(String kind,String id,String name){var j=new JsonObject();j.addProperty("schemaVersion",1);j.addProperty("id",id);j.addProperty("kind",kind);j.addProperty("displayName",name);j.addProperty("description","ArchUI "+name);return j;}
    private JsonObject palette(InterfacePalette p){var j=new JsonObject();for(String k:PALETTE)j.addProperty(k,switch(k){case "background"->p.background();case "surface"->p.surface();case "accent"->p.accent();case "text"->p.text();case "muted"->p.muted();default->p.line();});return j;}
    public JsonObject capture(String kind,String id,String name,HudConfig config)throws IOException{
        if(kind.equals("widget"))return validate(dev.hudinfo.widget.WidgetDefinition.example(id,name,0),kind);
        var j=base(kind,id,name);if(kind.equals("theme")){j.add("palette",palette(InterfacePalette.read(config)));j.add("style",new Gson().toJsonTree(config.theme==ThemeId.VANILLA?ThemeStyle.vanilla():config.theme==ThemeId.MODERN?ThemeStyle.modern():config.customStyle));}
        else{j.add("state",ProfileState.capture(config).json());j.addProperty("scope",kind.equals("style")?"THEME":"LAYOUT");if(kind.equals("profile")){var deps=new JsonObject();for(String k:List.of("theme","style")){String ref=reference(config,k);if(ref!=null)deps.addProperty(k,ref);}if(!deps.isEmpty())j.add("requires",deps);}}return validate(j,kind);
    }
    public JsonObject standard(String kind){var j=base(kind,"archui:standard","Standard");if(kind.equals("theme")){j.add("palette",palette(InterfacePalette.DEFAULT));j.add("style",new Gson().toJsonTree(ThemeStyle.modern()));}else{j.add("state",standardState.deepCopy());j.addProperty("scope",kind.equals("style")?"THEME":"LAYOUT");}return j;}
    private Entry entry(JsonObject j,Path p,String origin){return new Entry(j.get("id").getAsString(),j.get("kind").getAsString(),j.get("displayName").getAsString(),j.get("description").getAsString(),origin,p,j);}
    public synchronized Snapshot refresh(){return load(false);}
    public synchronized Snapshot initialize(){return load(true);}
    private static String message(Exception ex){
        if (ex instanceof FileSystemException || ex instanceof SecurityException)
            return "Library input unavailable (" + ex.getClass().getSimpleName() + ")";
        String m=Objects.toString(ex.getMessage(),"Library input unavailable");if(m.startsWith("Use JsonReader"))return "Invalid JSON";int n=m.indexOf('\n');return (n<0?m:m.substring(0,n)).substring(0,Math.min(200,n<0?m.length():n));}
    private Snapshot load(boolean bootstrap){
        var hashes=new HashMap<Path,String>();var found=new LinkedHashMap<String,Entry>();var errors=new ArrayList<Problem>();var duplicates=new HashSet<String>();long total=0;int count=0;
        try{
            directory(root,bootstrap);
            if(bootstrap)for(String k:KINDS)directory(root.resolve(k+"s"),true);
            for(String kind:KINDS){var dir=root.resolve(kind+"s");directory(dir,bootstrap);
                List<Path> paths;try(var stream=Files.list(dir)){paths=stream.limit(MAX_FILES+1).sorted().toList();}
                if(paths.size()>MAX_FILES){errors.add(new Problem(kind+"s","","File-count limit: "+MAX_FILES));continue;}
                for(var p:paths){if(!jsonCandidate(p))continue;
                    try{if(++count>MAX_FILES*KINDS.size()|| (total+=catalogCost(p))>MAX_TOTAL_BYTES)throw new IOException("Library budget exceeded");
                        var source=bytes(file(kind,p.getFileName().toString(),false));var j=decode(kind,source);hashes.put(p,hash(source));String k=key(kind,j.get("id").getAsString());if(found.containsKey(k)||duplicates.contains(k)){found.remove(k);duplicates.add(k);throw new IOException("Duplicate id: "+k);}found.put(k,entry(j,p,"LOCAL"));
                    }catch(IOException|RuntimeException ex){errors.add(new Problem(kind+"s/"+p.getFileName(),"",message(ex)));}
                }
                if(bootstrap&&!kind.equals("widget")&&found.values().stream().noneMatch(e->e.kind().equals(kind))){
                    try{var target=file(kind,"standard.json",true);if(Files.exists(target,LinkOption.NOFOLLOW_LINKS))target=file(kind,"standard-recovery.json",true);
                        if(!Files.exists(target,LinkOption.NOFOLLOW_LINKS)){var generated=JSON.toJson(standard(kind)).getBytes(StandardCharsets.UTF_8);checkProjection(List.of(new Change(target,null,generated,"")),
                                Map.of(kind,Map.of("archui:standard",target)));
                            writeAtomic(target,generated,"");total+=generated.length;hashes.put(target,hash(generated));found.put(key(kind,"archui:standard"),entry(standard(kind),target,"LOCAL"));}
                    }catch(IOException ex){errors.add(new Problem(kind+"s","archui:standard",message(ex)));}
                }
            }
            if(bootstrap){for(String name:List.of("widgets","examples"))directory(root.resolve(name),true);
                var readme=root.resolve("README.md");if(!Files.exists(readme,LinkOption.NOFOLLOW_LINKS))writeAtomic(readme,README.getBytes(StandardCharsets.UTF_8),"");
                var spec=root.resolve("examples/FORMAT.md");if(!Files.exists(spec,LinkOption.NOFOLLOW_LINKS))writeAtomic(spec,FORMAT.getBytes(StandardCharsets.UTF_8),"");
                var example=root.resolve("examples/forest-theme.json");if(!Files.exists(example,LinkOption.NOFOLLOW_LINKS)){var forest=standard("theme");forest.addProperty("id","local:forest");forest.addProperty("displayName","Forest");forest.addProperty("description","Green interface palette");forest.getAsJsonObject("palette").addProperty("accent","64C98A");forest.getAsJsonObject("style").addProperty("accent","64C98A");writeAtomic(example,JSON.toJson(forest).getBytes(StandardCharsets.UTF_8),"");}
            }
        }catch(IOException|RuntimeException ex){errors.add(new Problem("ArchUI","",message(ex)));}
        // Built-in fallback/templates are available even if every file is unreadable/deleted.
        for(String kind:KINDS)if(!kind.equals("widget"))found.putIfAbsent(key(kind,"archui:standard"),entry(standard(kind),null,"BUILT_IN"));
        for(var p:ApprovedPalettes.ALL){var j=standard("theme");j.addProperty("id","builtin:"+p.id());j.addProperty("displayName",net.minecraft.network.chat.Component.translatable(p.nameKey()).getString());j.addProperty("description",net.minecraft.network.chat.Component.translatable(p.descriptionKey()).getString());j.add("palette",palette(p.resolved()));j.add("style",new Gson().toJsonTree(p.style()));found.put(key("theme",j.get("id").getAsString()),entry(j,null,"BUILT_IN"));}
        {var j=standard("theme");j.addProperty("id","builtin:vanilla");j.addProperty("displayName","Vanilla");j.addProperty("description","Native Minecraft appearance");j.add("style",new Gson().toJsonTree(ThemeStyle.vanilla()));found.put(key("theme","builtin:vanilla"),entry(j,null,"BUILT_IN"));}
        var modern=standard("theme");
        modern.addProperty("id","builtin:modern");
        modern.addProperty("displayName",net.minecraft.network.chat.Component.translatable(ThemeId.MODERN.translationKey()).getString());
        found.put(key("theme","builtin:modern"),entry(modern,null,"BUILT_IN"));
        loadedHashes=Map.copyOf(hashes);
        ambiguousIds=Set.copyOf(duplicates);
        snapshot=new Snapshot(snapshot.revision()+1,found,errors);
        var compiled=new LinkedHashMap<String,dev.hudinfo.widget.WidgetDefinition>();
        for(var e:found.values())if(e.kind().equals("widget"))try{compiled.put(e.id(),dev.hudinfo.widget.WidgetDefinition.parse(e.data()));}catch(IOException ignored){}
        widgetDefinitions=Map.copyOf(compiled);invalidate();return snapshot;
    }
    private static JsonObject studio(HudConfig c){if(c.uiStudio==null||c.uiStudio.isJsonNull()){var j=new JsonObject();j.addProperty("schemaVersion",1);j.add("profiles",new JsonObject());c.uiStudio=j;}if(!(c.uiStudio instanceof JsonObject j))throw new IllegalStateException("Opaque Studio library preserved");return j;}
    private static JsonObject refs(HudConfig c){var s=studio(c);if(!s.has("externalContent"))s.add("externalContent",new JsonObject());if(!(s.get("externalContent") instanceof JsonObject j))throw new IllegalStateException("Opaque external reference preserved");return j;}
    public static String reference(HudConfig c,String kind){
        if(c==null||!(c.uiStudio instanceof JsonObject ui)||!(ui.get("externalContent") instanceof JsonObject refs))return null;
        return refs.get(kind) instanceof JsonPrimitive id&&id.isString()?id.getAsString():null;
    }
    public List<String> missing(HudConfig c){var result=new LinkedHashSet<String>();for(String k:KINDS){String id=reference(c,k);var entry=id==null?null:find(k,id);if(id!=null&&entry==null)result.add("Missing: "+id);if(entry!=null&&entry.data().get("requires") instanceof JsonObject deps)for(var d:deps.entrySet())if(find(d.getKey(),d.getValue().getAsString())==null)result.add("Missing: "+d.getValue().getAsString());}return List.copyOf(result);}
    private HudConfig theme(HudConfig c,JsonObject j){var n=ConfigStore.copy(c);studio(n).remove("menuPaletteMode");studio(n).remove("menuThemeName");String themeId=j.get("id").getAsString();if("builtin:vanilla".equals(themeId)||"builtin:modern".equals(themeId)){n.theme="builtin:modern".equals(themeId)?ThemeId.MODERN:ThemeId.VANILLA;studio(n).remove("menuAppearance");return n;}n.theme=ThemeId.CUSTOM;n.customStyle=new Gson().fromJson(j.get("style"),ThemeStyle.class);studio(n).add("menuAppearance",j.get("palette").deepCopy());return n;}
    private HudConfig compose(HudConfig c,JsonObject j,ProfileManager.Scope scope)throws IOException{
        var current=ProfileState.capture(c);var source=ProfileState.read(ProfileState.object(j,"state"));
        var state=switch(scope){case FULL->source.forFullApply(current);case THEME->current.withTheme(source);case LAYOUT->current.withLayout(source);case BEHAVIOR->current.withBehavior(source);};
        var next=ConfigDocument.retainUnknown(c,state.materialize());next.uiStudio=c.uiStudio==null?null:c.uiStudio.deepCopy();return next;
    }
    public HudConfig apply(HudConfig config,Entry selected,ProfileManager.Scope scope)throws IOException{
        if(selected.kind().equals("widget")){var next=ConfigStore.copy(config);dev.hudinfo.widget.WidgetOptions.activate(next,selected.id(),false);return next;}
        var j=selected.data();HudConfig next=selected.kind().equals("theme")?theme(config,j):compose(config,j,selected.kind().equals("style")?ProfileManager.Scope.THEME:scope);
        boolean profile=selected.kind().equals("profile");
        if(profile){
            var target=studio(next);
            target.add("previous",ProfileManager.previous(config,target));
            target.remove("activeId");
            if(scope==ProfileManager.Scope.THEME){detach(next,"theme");detach(next,"style");}
        }
        refs(next).addProperty(selected.kind(),selected.id());
        if((!profile||scope==ProfileManager.Scope.FULL||scope==ProfileManager.Scope.THEME)&&j.get("requires") instanceof JsonObject deps){
            for(var d:deps.entrySet())refs(next).add(d.getKey(),d.getValue().deepCopy());
        }
        // Resolve dependencies and any separately selected palette in the same order as a cold load.
        if(selected.kind().equals("style")||profile&&j.has("requires")&&(scope==ProfileManager.Scope.FULL||scope==ProfileManager.Scope.THEME))
            return effective(next);
        return next;
    }
    private Entry referenced(HudConfig c,String kind,String id){
        if(c.uiStudio instanceof JsonObject s&&s.get("externalPending") instanceof JsonArray ops)for(var value:ops){var op=value.getAsJsonObject();if(!kind.equals(op.get("kind").getAsString()))continue;
            if(!op.get("delete").getAsBoolean()&&op.get("data") instanceof JsonObject j&&id.equals(j.get("id").getAsString()))return entry(j,null,"DRAFT");
            var existing=find(kind,id);if(op.get("delete").getAsBoolean()&&existing!=null&&existing.path()!=null&&existing.path().getFileName().toString().equals(op.get("filename").getAsString()))return null;
        }return find(kind,id);
    }
    /** Runtime-only projection: source JSON and persisted references never rewritten on missing definitions. */
    public synchronized HudConfig effective(HudConfig config){
        if(!(config.uiStudio instanceof JsonObject s)||!(s.get("externalContent") instanceof JsonObject r)||r.isEmpty())return config;
        var cached=effective.get(config);if(cached!=null)return cached;
        HudConfig next=config;
        try{
            String style=reference(config,"style");if(style!=null){var entry=referenced(config,"style",style);next=compose(next,entry==null?standard("style"):entry.data(),ProfileManager.Scope.THEME);}
            String theme=reference(config,"theme");if(theme!=null){var entry=referenced(config,"theme",theme);next=theme(next,entry==null?standard("theme"):entry.data());}
        }catch(IOException|RuntimeException invalid){next=config;}
        if(effective.size()>=16)effective.clear();effective.put(config,next);return next;
    }
    /** A direct canonical edit becomes a local override. Apply with a new ref is explicit and preserved. */
    public static void detachEdited(JsonObject before,HudConfig after){
        if(before==null||!(after.uiStudio instanceof JsonObject s)||!(s.get("externalContent") instanceof JsonObject r))return;
        var old=before.get("uiStudio") instanceof JsonObject p&&p.get("externalContent") instanceof JsonObject x?x:null;if(old==null)return;
        var now=ConfigDocument.write(after);boolean palette=!Objects.equals(before.get("theme"),now.get("theme"))||!Objects.equals(before.get("customStyle"),now.get("customStyle"))||!Objects.equals(before.getAsJsonObject("uiStudio").get("menuAppearance"),s.get("menuAppearance"));
        if(palette&&Objects.equals(old.get("theme"),r.get("theme")))r.remove("theme");
        try{var previousTheme=ProfileState.capture(ConfigDocument.read(before)).json().get("theme");var currentTheme=ProfileState.capture(after).json().get("theme");if(!Objects.equals(previousTheme,currentTheme)&&Objects.equals(old.get("style"),r.get("style")))r.remove("style");}catch(RuntimeException opaque){/* Keep opaque authority;an unrelated layout edit must not discard it. */}
    }
    public static boolean hasPending(HudConfig c){return c.uiStudio instanceof JsonObject j&&j.has("externalPending");}
    /** New, Duplicate, Export and Save As have no replacement authority. */
    public synchronized HudConfig stage(HudConfig config,String kind,String filename,JsonObject data,boolean delete)throws IOException{
        if(delete)throw new IOException("Select a local definition before deleting");
        return prepare(config,kind,filename,data,null);
    }

    public synchronized HudConfig stageEdit(HudConfig config,Entry original,String filename,JsonObject data)throws IOException{
        if(original==null||data==null)throw new IOException("Missing edit source");
        return prepare(config,original.kind(),filename,data,original);
    }

    public synchronized HudConfig stageDelete(HudConfig config,Entry original)throws IOException{
        if(original==null||original.path()==null)throw new IOException("Missing delete source");
        return prepare(config,original.kind(),original.path().getFileName().toString(),null,original);
    }

    // A draft is copied by history and can contain opaque JSON. Only allow operations
    // this library actually issued. No authority or operation is persisted on Save.
    private String seal(JsonObject op){
        return hash((draftKey+JSON.toJson(op)).getBytes(StandardCharsets.UTF_8));
    }
    private void verifyIssued(JsonObject operation)throws IOException{
        var copy=operation.deepCopy();
        String issued=text(copy,"issued",64);
        copy.remove("issued");
        if(!issued.equals(seal(copy)))throw new IOException("Invalid library draft. Reopen the editor.");
    }
    private HudConfig prepare(HudConfig config,String kind,String filename,JsonObject data,Entry original)throws IOException{
        boolean create=original==null, delete=data==null;
        if(create&&delete)throw new IOException("Missing definition");
        Path path=file(kind,filename,create);
        JsonObject checked=delete?null:validate(data,kind);
        String id=delete?original.id():text(checked,"id",128);
        if(!create&&!original.id().equals(id))throw new IOException("Use Duplicate for a new ID");
        if(ambiguousIds.contains(key(kind,id)))throw new ConflictException(ConflictException.Reason.DUPLICATE_ID);
        var next=ConfigStore.copy(config);
        var ui=studio(next);
        var edits=ui.has("externalPending")?ui.getAsJsonArray("externalPending"):new JsonArray();
        JsonObject prior=null;
        for(var raw:edits){
            var other=raw.getAsJsonObject();
            verifyIssued(other);
            if(!kind.equals(text(other,"kind",16)))continue;
            String name=text(other,"filename",110);
            boolean sameId=id.equals(text(other,"id",128));
            if(filename.equalsIgnoreCase(name)){
                if(create||delete||!"widget".equals(kind)||!sameId||!filename.equals(name)
                        ||other.get("delete").getAsBoolean()||prior!=null)
                    throw new ConflictException(ConflictException.Reason.PENDING);
                prior=other;
            }else if(sameId)throw new ConflictException(ConflictException.Reason.DUPLICATE_ID);
        }
        String expected;
        if(create){
            var existing=find(kind,id);
            if(existing!=null&&existing.path()!=null)throw new ConflictException(ConflictException.Reason.DUPLICATE_ID);
            if(!Files.notExists(path,LinkOption.NOFOLLOW_LINKS))throw new ConflictException(ConflictException.Reason.TAKEN);
            expected="";
        }else if(prior!=null){
            if(!"DRAFT".equals(original.origin())||!original.data().equals(prior.get("data")))
                throw new IOException("Stale widget draft");
            expected=prior.get("expected").getAsString();
            edits.remove(prior);
        }else{
            if(original.path()==null||find(kind,id)!=original||!path.equals(original.path())
                    ||!filename.equals(original.path().getFileName().toString()))
                throw new ConflictException(ConflictException.Reason.CHANGED);
            expected=loadedHashes.get(path);
            if(expected==null)throw new ConflictException(ConflictException.Reason.CHANGED);
        }
        expected(path,expected);
        if(edits.size()>=MAX_EDITS)throw new IOException("Save or cancel pending library edits first");
        var op=new JsonObject();
        op.addProperty("kind",kind);
        op.addProperty("filename",filename);
        op.addProperty("id",id);
        op.addProperty("expected",expected);
        op.addProperty("delete",delete);
        if(!delete)op.add("data",checked);
        op.addProperty("issued",seal(op));
        edits.add(op);
        ui.add("externalPending",edits);
        if(kind.equals("widget"))invalidate();
        return next;
    }

    /** Stable reasons for editor feedback. Never include a local path or document content. */
    public static final class ConflictException extends IOException {
        public enum Reason { CHANGED, TAKEN, DUPLICATE_ID, PENDING, FILENAME }
        private final Reason reason;
        ConflictException(Reason reason) {
            super("Library conflict: " + reason);
            this.reason = reason;
        }
        public Reason reason() { return reason; }
    }

    /** Distinguish a partial rollback from a simple failure that is safe to retry. */
    public static final class RecoveryException extends IOException {
        private RecoveryException(Exception failure) { super("Review library after rollback failure", failure); }
    }

    public static final class CatalogLimitException extends IOException {
        private CatalogLimitException(String reason){super(reason);}
    }

    // Every direct child consumes a name. Even invalid or upper-case JSON consumes bytes.
    // Only file() grants authority to read a definition, with its exact lowercase suffix.
    private static boolean jsonCandidate(Path p){
        return p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json");
    }
    private static long catalogCost(Path p)throws IOException{
        var attrs=Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
        if(attrs.isSymbolicLink()||attrs.isOther())throw new IOException("Unsafe library entry");
        return Math.min(MAX_BYTES+1L,attrs.size());
    }

    /** Check the exact post-commit set, before creating any transaction temp file.
     * Keep pending IDs reserved even for deletions. Edits cannot claim a second file's ID. */
    private void checkProjection(List<Change> changes,Map<String,Map<String,Path>> pending)throws IOException{
        long total=0;
        for(String kind:KINDS){
            Path dir=root.resolve(kind+"s");
            directory(dir,false);
            var planned=new HashMap<Path,Change>();
            var owners=new HashMap<>(pending.getOrDefault(kind,Map.of()));
            int count=0;
            for(var change:changes){
                if(!dir.equals(change.path().getParent()))continue;
                planned.put(change.path(),change);
                if(change.after()!=null){
                    if(change.after().length>MAX_BYTES)throw new CatalogLimitException("Definition too large");
                    count++;
                    total+=change.after().length;
                }
            }
            if(total>MAX_TOTAL_BYTES)throw new CatalogLimitException("Library budget exceeded");
            List<Path> files;
            try(var stream=Files.list(dir)){files=stream.limit(MAX_FILES+planned.size()+1L).toList();}
            var seen=new HashSet<Path>();
            for(Path p:files){
                if(!seen.add(p))throw new IOException("Ambiguous library path");
                var change=planned.get(p);
                if(change!=null){
                    if(change.before()==null||!p.getFileName().toString().equals(change.path().getFileName().toString()))
                        throw new ConflictException(ConflictException.Reason.CHANGED);
                    continue;
                }
                if(++count>MAX_FILES)throw new CatalogLimitException("Library file count limit");
                if(!jsonCandidate(p))continue;
                long cost=catalogCost(p);
                if((total+=cost)>MAX_TOTAL_BYTES)throw new CatalogLimitException("Library budget exceeded");
                if(cost>MAX_BYTES||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
                String name=p.getFileName().toString();
                if(!validName(name))continue;
                byte[] source=bytes(p);
                JsonObject definition;
                try{definition=decode(kind,source);}
                catch(IOException|RuntimeException invalid){continue;}
                if(owners.putIfAbsent(text(definition,"id",128),p)!=null)
                    throw new ConflictException(ConflictException.Reason.DUPLICATE_ID);
            }
            for(var change:planned.values())if(change.before()!=null&&!seen.contains(change.path()))
                throw new ConflictException(ConflictException.Reason.CHANGED);
        }
    }
    public HudConfig stageStandards(HudConfig config)throws IOException{var next=config;for(String kind:KINDS){if(kind.equals("widget"))continue;var p=file(kind,"standard.json",true);if(!Files.exists(p,LinkOption.NOFOLLOW_LINKS))next=stage(next,kind,"standard.json",standard(kind),false);}return next;}
    public HudConfig restoreWidgets(HudConfig config){var next=ConfigStore.copy(config);var defaults=new HudConfig();defaults.validate();for(String id:List.of("equipment_main_hand","equipment_off_hand","equipment_armor","entity_info","effect_info","food_info","crop_info","block_info","environment_info")){if(!next.modules.containsKey(id))next.modules.put(id,defaults.module(id));else next.module(id).enabled=defaults.module(id).enabled;}for(var part:List.of(dev.hudinfo.vanilla.VanillaPart.HEALTH,dev.hudinfo.vanilla.VanillaPart.HUNGER,dev.hudinfo.vanilla.VanillaPart.ARMOR,dev.hudinfo.vanilla.VanillaPart.AIR,dev.hudinfo.vanilla.VanillaPart.EXPERIENCE,dev.hudinfo.vanilla.VanillaPart.LEVEL))dev.hudinfo.vanilla.PresentationVisibility.set(next,part,true);return next;}
    private void expected(Path p,String expected)throws IOException{
        directory(p.getParent(),false);
        if (expected.isEmpty()) {
            if (!Files.notExists(p, LinkOption.NOFOLLOW_LINKS))
                throw new ConflictException(ConflictException.Reason.CHANGED);
        } else if (Files.notExists(p, LinkOption.NOFOLLOW_LINKS) || !hash(bytes(p)).equals(expected)) {
            throw new ConflictException(ConflictException.Reason.CHANGED);
        }
    }
    private void writeAtomic(Path p,byte[] data,String expected)throws IOException{
        directory(p.getParent(),false);expected(p,expected);var identity=Files.exists(p,LinkOption.NOFOLLOW_LINKS)?Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS):null;
        var temp=Files.createTempFile(p.getParent(),".archui-",".tmp");try{
            Files.write(temp,data,StandardOpenOption.TRUNCATE_EXISTING);if(!Arrays.equals(data,Files.readAllBytes(temp)))throw new IOException("Temporary write mismatch");
            directory(p.getParent(),false);expected(p,expected);if(identity!=null){var now=Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);if(!Objects.equals(identity.fileKey(),now.fileKey())||!identity.lastModifiedTime().equals(now.lastModifiedTime()))throw new ConflictException(ConflictException.Reason.CHANGED);}
            Files.move(temp,p,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }
    @FunctionalInterface public interface Commit{
        default void preflight(HudConfig clean)throws IOException{}
        void save(HudConfig clean)throws IOException;
    }
    private record Change(Path path,byte[] before,byte[] after,String expected){}
    public synchronized void commit(HudConfig config,Commit commit)throws IOException{
        var clean=ConfigStore.copy(config);var edits=studio(clean).remove("externalPending");if(edits==null){commit.preflight(clean);commit.save(clean);return;}
        if(!edits.isJsonArray()||edits.getAsJsonArray().size()>MAX_EDITS)throw new IOException("Invalid pending transaction");
        var changes=new ArrayList<Change>();
        var unique=new HashSet<Path>();
        var owners=new HashMap<String,Map<String,Path>>();
        for(var e:edits.getAsJsonArray()){
            var op=e.getAsJsonObject();
            verifyIssued(op);
            String kind=text(op,"kind",16), id=text(op,"id",128);
            var p=file(kind,text(op,"filename",110),false);
            if(!unique.add(p)||owners.computeIfAbsent(kind,k->new HashMap<>()).putIfAbsent(id,p)!=null)
                throw new IOException("Duplicate pending target or ID");
            String expected=op.get("expected").getAsString();
            expected(p,expected);
            byte[] old=expected.isEmpty()?null:bytes(p);
            if(old!=null&&(!hash(old).equals(expected)||!id.equals(text(decode(kind,old),"id",128))))
                throw new ConflictException(ConflictException.Reason.CHANGED);
            byte[] next=null;
            if(!op.get("delete").getAsBoolean()){
                var data=validate(ProfileState.object(op,"data"),kind);
                if(!id.equals(text(data,"id",128)))throw new IOException("Definition ID changed");
                next=(JSON.toJson(data)+"\n").getBytes(StandardCharsets.UTF_8);
                if(next.length>MAX_BYTES)throw new CatalogLimitException("Formatted JSON exceeds file limit");
                if(!data.equals(decode(kind,next)))throw new IOException("Definition round trip failed");
            }else if(old==null)throw new IOException("Missing delete target");
            changes.add(new Change(p,old,next,expected));
        }
        checkProjection(changes,owners);
        commit.preflight(clean);
        var applied=new ArrayList<Change>();try{
            for(var change:changes){expected(change.path,change.expected);if(change.after==null)Files.delete(change.path);else writeAtomic(change.path,change.after,change.expected);applied.add(change);}
            commit.save(clean);
        }catch(IOException|RuntimeException failure){
            Collections.reverse(applied);
            RecoveryException incomplete = null;
            for (var change : applied) {
                try {
                    String expected = change.after == null ? "" : hash(change.after);
                    if (change.before == null) {
                        expected(change.path,expected);
                        Files.delete(change.path);
                    } else {
                        writeAtomic(change.path,change.before,expected);
                    }
                } catch (IOException | RuntimeException failureDuringRecovery) {
                    if (incomplete == null) incomplete = new RecoveryException(failure);
                    incomplete.addSuppressed(failureDuringRecovery);
                }
            }
            if (incomplete != null) throw incomplete;
            throw failure;
        }
        load(false);
    }
    public String json(Entry e){return JSON.toJson(e.data())+"\n";}
    public static final String README="""
        # ArchUI — локальна бібліотека / local library
        Українська: JSON тем → themes/, стилів → styles/, профілів → profiles/. Скопіюйте файл, у Studio відкрийте відповідну вкладку тем, стилів, профілів чи віджетів і виберіть «Керувати файлами» → «Оновити». Назва файлу не визначає ID. Зберігайте резервні копії авторських файлів. Save/Cancel/Undo охоплюють підготовлені зміни бібліотеки. Відкрити папку не виконує файли.
        English: Copy UTF-8 JSON into themes/, styles/ or profiles/, then use Manage files → Refresh on the corresponding Studio tab. IDs are stable namespaced identifiers. Files are declarative, never executable. Keep backups of custom content. Staged writes/deletes commit only with Studio Save;Cancel preserves file bytes.
        Standard is a minimal fallback. Deleting one file does not restore it on every refresh. Full deletion is recovered on next initialization;corrupt user files remain untouched. Built-in Light/Ocean/Ember/Dark and legacy named presets stay available as templates/legacy entries.
        widgets/ contains bounded declarative HUD compositions. Studio → HUD → Custom widgets creates and edits components without JSON. Refresh loads imported JSON; missing definitions retain instance settings. Java/JAR/JS/scripts are never loaded. See examples/FORMAT.md. Vanilla/native renderers remain in the mod independently of this folder.
        """;
    public static final String FORMAT="""
        # External format v1 / Формат
        Required: schemaVersion:1,id:"namespace:path",kind:"theme"|"style"|"profile",displayName,description;author optional. Unknown fields/null retained. Each file <=262144 UTF-8 bytes;96 immediate entries per kind;total2MiB;strict JSON keys/depth24. Symlinks/reparse escapes rejected. No recursive scans/no render-frame IO.
        Theme: palette {background,surface,accent,text,muted,line}: six-digitRGB;style:canonical ThemeStyle {background,text,accent,border,backgroundOpacity,textOpacity,indicatorOpacity,padding,textScale,borderWidth,textShadow}. No invented primary/secondary tokens. See forest-theme.json.
        Style: scope:"THEME",state:ProfileState capsule,with existing theme/layout/modules/behavior/extensions sections. Capture in Studio,then edit supported native/module theme values. Same validation as existing profile imports.
        Profile: scope:"FULL"|"THEME"|"LAYOUT"|"BEHAVIOR",state:same canonical capsule;optional requires:{theme:"local:forest",style:"local:status"}. LAYOUT/BEHAVIOR do not replace interface theme. FULL/THEME explicitly may. Missing dependencies preserve IDs and use effectiveStandard;file return restores resolution.
        File mutations are staged in the existing Studio draft,Undo/Cancel before Save. Atomic per-file replacement and in-process rollback on config-save failure;not a multi-file power-loss transaction guarantee. Concurrent manual file changes reject staged Save. No destructive legacy migration.
        Widget schemaVersion:1,kind:"widget",stable namespaced id,displayName,description,layout:{direction,width,gap,padding,card},visibility,coexistence,components:[{type,binding,label,text,item,icon,color,format,hideMissing,size,direction,components}]. Allowed types:TEXT,NUMBER,ROW,BAR,ICON,ITEM,GROUP,SPACE,SEPARATOR;24 nodes,depth3,32 configured instances. Bindings are finite typed native client snapshots;no executable content. Missing Actual data is omitted or —;Demo is separate. No frame file reads. Old UUID profiles and menuThemes remain canonical legacy data with explicit export;external ID and filename need not match.
        """;
}
