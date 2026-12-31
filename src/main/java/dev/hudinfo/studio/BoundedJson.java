package dev.hudinfo.studio;

import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** A strict, bounded data parser. Rejects duplicates before a JSON object can hide them. */
public final class BoundedJson {
    public static final int PROFILE_BYTES=262144, CATALOG_BYTES=2097152;
    private BoundedJson() {}
    public static JsonObject parse(String text,int limit) throws IOException {
        if(text.length()>limit || text.getBytes(StandardCharsets.UTF_8).length>limit)throw new IOException("JSON is too large");
        try(var reader=new JsonReader(new StringReader(text))){
            reader.setStrictness(Strictness.STRICT);
            JsonElement value=read(reader,0,new int[]{0},limit/4);
            if(reader.peek()!=JsonToken.END_DOCUMENT || !value.isJsonObject())throw new IOException("Expected one JSON object");
            return value.getAsJsonObject();
        }catch(IllegalStateException|NumberFormatException ex){throw new IOException("Invalid JSON",ex);}
    }
    public static JsonObject check(JsonObject value,int limit)throws IOException{return parse(value.toString(),limit);}
    private static JsonElement read(JsonReader r,int depth,int[] nodes,int maximum)throws IOException{
        if(depth>24 || ++nodes[0]>maximum)throw new IOException("JSON nesting or node limit");
        return switch(r.peek()){
            case BEGIN_OBJECT -> {var o=new JsonObject();r.beginObject();while(r.hasNext()){
                String key=r.nextName();if(key.length()>128 || o.has(key))throw new IOException("Duplicate or oversized key");
                o.add(key,read(r,depth+1,nodes,maximum));}r.endObject();yield o;}
            case BEGIN_ARRAY -> {var a=new JsonArray();r.beginArray();while(r.hasNext())a.add(read(r,depth+1,nodes,maximum));r.endArray();yield a;}
            case STRING -> {String s=r.nextString();if(s.length()>8192)throw new IOException("String is too long");yield new JsonPrimitive(s);}
            case NUMBER -> {String s=r.nextString();if(s.length()>64)throw new IOException("Number is too long");
                var n=new java.math.BigDecimal(s);if(n.abs().compareTo(new java.math.BigDecimal("1000000000"))>0)throw new IOException("Number outside supported bounds");yield new JsonPrimitive(n);}
            case BOOLEAN -> new JsonPrimitive(r.nextBoolean());
            case NULL -> {r.nextNull();yield JsonNull.INSTANCE;}
            default -> throw new IOException("Invalid JSON token");
        };
    }
}
