package dev.hudinfo.theme;
import java.util.*;
/** Owner-approved recipes resolved by the existing ContentLibrary and native material renderer. */
public final class ApprovedPalettes {
 public record Palette(String id,String background,String surface,String accent,String text){
  public boolean light(){return (Integer.parseInt(background,16)>>16&255)>180;}
  public InterfacePalette resolved(){return new InterfacePalette(background,surface,accent,text,mix(text,surface,.78),mix(text,surface,.42));}
  public ThemeStyle style(){var p=resolved();var s=new ThemeStyle();s.background=surface;s.text=text;s.accent=accent;s.border=p.line();s.backgroundOpacity=light()?.96:.88;s.textOpacity=1;s.indicatorOpacity=1;s.padding=6;s.borderWidth=1;s.textScale=1;s.textShadow=false;return s;}
  public String nameKey(){return "hudinfo.palette."+id+".name";}
  public String descriptionKey(){return "hudinfo.palette."+id+".description";}
 }
 public static final List<Palette> ALL=List.of(
        new Palette("dark","171421","282339","B79AFF","F6F2FF"),
        new Palette("light","F5F6FA","FFFFFF","5F4EAF","252D3A"),
        new Palette("ocean","0A2630","17414C","5FD3CB","E9FBFA"),
        new Palette("ember","241D1A","3C2B24","F2B06B","FFF4E7"),
        new Palette("graphite_copper","121820","222B35","E9A96D","F1F4F6"),
        new Palette("fern_forest","101C18","20352C","A7D37C","F2F8F1"),
        new Palette("midnight_blue","101C30","1F3551","9DD0FF","F2F7FC"),
        new Palette("night_sakura","241B29","38283E","F2AEC9","FFF3FB"),
        new Palette("burgundy_velvet","251B22","392832","F3A9A0","FFF1EF"),
        new Palette("mint_terminal","0E1815","1B2C25","88DEAC","E9FFF0"),
        new Palette("aqua_nebula","171D31","292F4D","79E0D8","F3F5FF"),
        new Palette("graphite_lime","181D1B","28332D","C8E47C","F3FAE9"),
        new Palette("paper_ink","EEEFE9","FEFEFA","365F78","253441"),
        new Palette("sage_ivory","EAF2E9","FCFEF9","377957","263B31"),
        new Palette("sand_terracotta","F4EBDD","FFFAF0","9D5736","48372D"),
        new Palette("arctic_glass","EAF2F9","FFFFFF","28769A","233B4C"),
        new Palette("lavender_pearl","F2EFF9","FFFDFF","7352B0","332847"),
        new Palette("rose_linen","FDF0EF","FFFCFC","A64F60","452B35"),
        new Palette("honey_cream","F9F2DF","FFFCF1","896117","45381E"),
        new Palette("mint_ceramic","E6F4F1","FAFFFD","276F66","1C3B35"));
 private ApprovedPalettes(){}
 private static String mix(String a,String b,double weight){int x=Integer.parseInt(a,16),y=Integer.parseInt(b,16),v=0;for(int shift:new int[]{16,8,0})v|=((int)Math.round((x>>shift&255)*weight+(y>>shift&255)*(1-weight)))<<shift;return String.format(Locale.ROOT,"%06X",v);}
}
