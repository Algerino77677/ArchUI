import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import net.fabricmc.mappingio.MappingReader;
import net.fabricmc.mappingio.MappingWriter;
import net.fabricmc.mappingio.adapter.MappingSourceNsSwitch;
import net.fabricmc.mappingio.format.MappingFormat;
import net.fabricmc.mappingio.format.proguard.ProGuardFileReader;
import net.fabricmc.mappingio.tree.MemoryMappingTree;

/** Build the three-way class and member map locally from the original distributions. */
public final class JoinMappings {
    public static void main(String[] args) throws Exception {
        var tree = new MemoryMappingTree();
        try (var zip = new ZipFile(args[0]);
             var in = zip.getInputStream(zip.getEntry("mappings/mappings.tiny"));
             var text = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            MappingReader.read(text, tree);
        }
        try (var text = Files.newBufferedReader(Path.of(args[1]))) {
            ProGuardFileReader.read(text, "named", "official", new MappingSourceNsSwitch(tree, "official"));
        }
        if (!"official".equals(tree.getSrcNamespace())
                || !tree.getDstNamespaces().equals(java.util.List.of("intermediary", "named")))
            throw new IllegalArgumentException("Unexpected mapping namespaces");
        try (var writer = MappingWriter.create(Path.of(args[2]), MappingFormat.TINY_2_FILE)) {
            tree.accept(writer);
        }
    }
}
