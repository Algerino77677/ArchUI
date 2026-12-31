package dev.hudinfo.inventory;

import java.text.Normalizer;
import java.util.*;

/** Current grammar is whitespace-separated AND terms. No NBT traversal or regular expressions. */
public record InventorySearch(List<String> terms) {
    public InventorySearch {terms=List.copyOf(terms);}
    public static String normalize(String value){return Normalizer.normalize(value,Normalizer.Form.NFKC).toUpperCase(Locale.ROOT).toLowerCase(Locale.ROOT).replace('\u03c2','\u03c3');}
    public static InventorySearch parse(String query){return new InventorySearch(Arrays.stream(normalize(query).strip().split("\\s+")).filter(s->!s.isEmpty()).toList());}
    public boolean matches(String normalizedText){return terms.stream().allMatch(normalizedText::contains);}
}
