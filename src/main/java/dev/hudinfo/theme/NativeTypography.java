package dev.hudinfo.theme;
import dev.hudinfo.mixin.FontProviderAccess;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.*;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
/** Native glyphs,advances,shaping andatlases remain Minecraft-owned. Layout uses actual ink bounds. */
public final class NativeTypography {
 private NativeTypography(){}
 public record Metrics(float top,float bottom,int height){}
 private static final FontDescription.Resource DEFAULT=new FontDescription.Resource(Minecraft.DEFAULT_FONT);
 private static final FontDescription.Resource UI=new FontDescription.Resource(Identifier.fromNamespaceAndPath("hudinfo","ui"));
 private static final String PROBE="ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯабвгґдеєжзиіїйклмнопрстуфхцчшщьюя";
 private static Font source,ui;
 private static final Map<Font,Profile> profiles=new WeakHashMap<>();
 private static final Map<Font,Font> normalized=new WeakHashMap<>();
 private static final Map<Font,Font> inputs=new WeakHashMap<>();
 private static final Map<Font,Metrics> nativeMetrics=new WeakHashMap<>();
 public static Font font(){var current=Minecraft.getInstance().font;if(ui==null||source!=current){source=current;var provider=((FontProviderAccess)(Object)current).hudinfo$provider();ui=create(new Font.Provider(){public GlyphSource glyphs(FontDescription desc){return provider.glyphs(desc instanceof FontDescription.Resource r&&r.id().equals(Minecraft.DEFAULT_FONT)?UI:desc);}public EffectGlyph effect(){return provider.effect();}});}return ui;}
 /** Preserve the active Minecraft/resource font while normalizing its measured ink origin. */
 public static Font normalize(Font original){if(profiles.containsKey(original))return original;return normalized.computeIfAbsent(original,f->create(((FontProviderAccess)(Object)f).hudinfo$provider()));}
 /** Stock EditBox centers an8-unit native text baseline; preserve its frame/caret math. */
 public static Font input(Font original){return inputs.computeIfAbsent(original,f->create(((FontProviderAccess)(Object)f).hudinfo$provider(),true));}
 private static Font create(Font.Provider provider){return create(provider,false);}
 private static Font create(Font.Provider provider,boolean input){var profile=new Profile(provider,input);var result=new Font(profile);profiles.put(result,profile);return result;}
 public static Metrics metrics(Font font){var profile=profiles.get(font);if(profile!=null){var m=profile.source(DEFAULT);return new Metrics(m.origin,m.origin+m.metrics.height,m.metrics.height);}return nativeMetrics.computeIfAbsent(font,f->measure(((FontProviderAccess)(Object)f).hudinfo$provider().glyphs(DEFAULT)));}
 public static int lineHeight(Font font){return metrics(font).height;}
 /** Text origin for a centered line,including a resource font's real ascent/bearing. */
 public static int centeredY(Font font,int top,int height){var m=metrics(font);return top+(height-m.height)/2-(int)Math.floor(m.top);}
 public static void resourcesReloaded(){nativeMetrics.clear();for(var p:profiles.values())p.clear();}
 private static final int[] PROBE_POINTS = PROBE.codePoints().toArray();
 private static final int MAX_SOURCES = 256;

 private static Metrics measure(GlyphSource source) {
  // A native sprite has the same glyph for every code point. Keep the full probe for fonts.
  int count = source instanceof net.minecraft.client.gui.font.SingleSpriteSource ? 1 : PROBE_POINTS.length;
  float top = 0, bottom = 0;
  for (int i = 0; i < count; ++i) {
   var glyph = source.getGlyph(PROBE_POINTS[i]).createGlyph(0, 0, -1, 0, Style.EMPTY, 0, 0);
   if (Float.isFinite(glyph.top()) && Float.isFinite(glyph.bottom())) {
    top = Math.min(top, glyph.top());
    bottom = Math.max(bottom, glyph.bottom());
   }
  }
  int t = (int)Math.floor(top), b = (int)Math.ceil(bottom);
  return new Metrics(t, b, Math.max(1, b - t));
 }

 private static final class Profile implements Font.Provider {
  private final Font.Provider provider;
  private final boolean input;
  private final LinkedHashMap<FontDescription,Source> sources = new LinkedHashMap<>(16, .75F, true);
  Profile(Font.Provider provider,boolean input){this.provider=provider;this.input=input;}
  Source source(FontDescription desc) {
   var live = provider.glyphs(desc);
   var found = sources.get(desc);
   if (found == null || found.delegate != live) {
    found = new Source(live, input);
    sources.put(desc, found);
    if (sources.size() > MAX_SOURCES) sources.pollFirstEntry();
   }
   return found;
  }
  public GlyphSource glyphs(FontDescription desc){return source(desc);}
  public EffectGlyph effect(){return provider.effect();}
  void clear(){sources.clear();}
 }
 private static final class Source implements GlyphSource {
  // Make room in batches only for very large alphabets. Keep native identity semantics.
  private static final int MAX_GLYPHS = 8192;
  final GlyphSource delegate;
  final Metrics metrics;
  final float origin;
  private final Map<BakedGlyph,BakedGlyph> glyphs;
  Source(GlyphSource delegate,boolean input) {
   this.delegate = delegate;
   glyphs = new IdentityHashMap<>(delegate instanceof net.minecraft.client.gui.font.SingleSpriteSource ? 1 : 32);
   metrics = measure(delegate);
   origin = input ? (8 - metrics.height) / 2f : 0;
  }
  private BakedGlyph adapt(BakedGlyph value) {
   var cached = glyphs.get(value);
   if (cached != null) return cached;
   if (glyphs.size() >= MAX_GLYPHS) {
    var it = glyphs.keySet().iterator();
    for (int i = 0; i < MAX_GLYPHS / 8 && it.hasNext(); i++) {
     it.next();
     it.remove();
    }
   }
   var adjusted = new BakedGlyph() {
    public com.mojang.blaze3d.font.GlyphInfo info(){return value.info();}
    public net.minecraft.client.gui.font.TextRenderable.Styled createGlyph(float x,float y,int color,int shadow,Style style,float bold,float offset) {
     return value.createGlyph(x,y-metrics.top+origin,color,shadow,style,bold,offset);
    }
   };
   glyphs.put(value, adjusted);
   return adjusted;
  }
  public BakedGlyph getGlyph(int codepoint){return adapt(delegate.getGlyph(codepoint));}
  public BakedGlyph getRandomGlyph(net.minecraft.util.RandomSource random,int width){return adapt(delegate.getRandomGlyph(random,width));}
 }
}
