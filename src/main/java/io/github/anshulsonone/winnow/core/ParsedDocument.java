package io.github.anshulsonone.winnow.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Normalised words of an article, grouped into the paragraph-level blocks they came from. */
public final class ParsedDocument {

    /** An original whitespace-separated token and the normalised words it produced. */
    public record Token(String text, int firstWord, int wordCount) {
    }

    /** A paragraph, heading, list item or quote. {@code quoted} when most of its text sits in a quote element. */
    public record Block(String text, boolean quoted, int firstWord, int wordCount, List<Token> tokens) {
    }

    private final List<String> words = new ArrayList<>();
    private final List<Block> blocks = new ArrayList<>();
    private final Set<String> hrefs = new HashSet<>();
    private String normalizedText = "";

    public List<String> words() {
        return words;
    }

    public List<Block> blocks() {
        return blocks;
    }

    public Set<String> hrefs() {
        return hrefs;
    }

    public String normalizedText() {
        return normalizedText;
    }

    void setNormalizedText(String normalizedText) {
        this.normalizedText = normalizedText;
    }
}
