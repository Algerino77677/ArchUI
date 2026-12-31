package dev.hudinfo.config;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;

/** Bounds the root document before Gson can build its DOM. Profile imports have a separate policy. */
public final class RootConfigInput {
    static final int MAX_BYTES = 8 * 1024 * 1024;
    static final int MAX_DEPTH = 32;
    static final int MAX_NODES = 589_824;
    static final int MAX_KEY = 256;
    static final int MAX_STRING = 16_384;
    static final int MAX_NUMBER = 128;

    static final class Rejected extends IOException {
        Rejected(String reason) { super(reason); }
    }

    private RootConfigInput() {}

    /** Apply the reader's exact budget to the immutable output of the config serializer. */
    static byte[] encode(String text) throws IOException {
        if (text.length() > MAX_BYTES) throw new Rejected("Root configuration exceeds byte limit");
        ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(text));
        if (encoded.remaining() > MAX_BYTES) throw new Rejected("Root configuration exceeds byte limit");
        byte[] bytes = new byte[encoded.remaining()];
        encoded.get(bytes);
        validate(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)));
        return bytes;
    }

    static CharBuffer read(Path path) throws IOException { return decode(bytes(path)); }
    static CharBuffer decode(byte[] bytes) throws IOException {
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).asReadOnlyBuffer();
    }
    static byte[] bytes(Path path) throws IOException { return boundedBytes(path,MAX_BYTES); }

    /** Use the same no-follow read for smaller local data documents. */
    public static byte[] boundedBytes(Path path,int limit) throws IOException {
        if (limit < 0 || limit > MAX_BYTES) throw new IllegalArgumentException("Invalid document budget");
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            long size = channel.size();
            if (size > limit) throw new Rejected("Document exceeds " + limit + " UTF-8 bytes");

            ByteBuffer bytes = ByteBuffer.allocate((int) size);
            while (bytes.hasRemaining()) {
                if (channel.read(bytes) <= 0) throw new IOException("Configuration shrank while reading");
            }
            if (channel.read(ByteBuffer.allocate(1)) != -1) {
                if (size == limit) throw new Rejected("Document exceeds " + limit + " UTF-8 bytes");
                throw new IOException("Configuration grew while reading");
            }
            return bytes.array();
        }
    }

    static void validate(CharBuffer json) throws IOException {
        // Preserve the established root config syntax, including comments.
        validate(json, Strictness.LENIENT);
    }

    public static void validateStrict(byte[] bytes) throws IOException {
        if (bytes.length > MAX_BYTES) throw new Rejected("Document exceeds byte limit");
        validate(decode(bytes), Strictness.STRICT);
    }

    private static void validate(CharBuffer json,Strictness syntax) throws IOException {
        try (JsonReader reader = new JsonReader(Reader.of(json))) {
            reader.setStrictness(syntax);
            readValue(reader, 0, new Budget());
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Unexpected trailing JSON");
        }
    }

    private static final class Budget {
        private int nodes;

        void visit(int depth) throws Rejected {
            if (depth > MAX_DEPTH) throw new Rejected("Root configuration exceeds nesting depth " + MAX_DEPTH);
            if (++nodes > MAX_NODES) throw new Rejected("Root configuration exceeds " + MAX_NODES + " JSON values");
        }
    }

    private static void readValue(JsonReader reader, int depth, Budget budget) throws IOException {
        budget.visit(depth);
        switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                reader.beginObject();
                var keys = new HashSet<String>();
                while (reader.hasNext()) {
                    String key = reader.nextName();
                    if (key.length() > MAX_KEY) throw new Rejected("Root configuration contains an oversized key");
                    if (!keys.add(key)) throw new Rejected("Root configuration contains a duplicate key");
                    readValue(reader, depth + 1, budget);
                }
                reader.endObject();
            }
            case BEGIN_ARRAY -> {
                reader.beginArray();
                while (reader.hasNext()) readValue(reader, depth + 1, budget);
                reader.endArray();
            }
            case STRING -> {
                if (reader.nextString().length() > MAX_STRING) {
                    throw new Rejected("Root configuration contains an oversized string");
                }
            }
            case NUMBER -> {
                String number = reader.nextString();
                if (number.length() > MAX_NUMBER || !Double.isFinite(Double.parseDouble(number))) {
                    throw new Rejected("Root configuration contains a number outside supported bounds");
                }
            }
            case BOOLEAN -> reader.nextBoolean();
            case NULL -> reader.nextNull();
            default -> throw new IOException("Expected a JSON value");
        }
    }
}
