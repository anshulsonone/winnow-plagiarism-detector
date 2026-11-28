package io.github.anshulsonone.winnow.core;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Turns article HTML into words, paragraph blocks and winnowed fingerprints.
 *
 * <h2>Algorithm</h2>
 * <ol>
 *   <li><b>Normalise</b> visible text: lower-case, every run of non-letter/non-digit characters becomes one space.
 *       Markup, punctuation and casing changes therefore can't hide a copy.</li>
 *   <li><b>Shingle</b>: hash every run of {@value #SHINGLE_WORDS} consecutive words with 64-bit FNV-1a.</li>
 *   <li><b>Winnow</b> (Schleimer, Wilkerson &amp; Aiken, SIGMOD 2003 — the algorithm behind MOSS): slide a window
 *       of {@value #WINNOW_WINDOW} shingle hashes and keep the minimum of each window (rightmost on ties).</li>
 * </ol>
 * Winnowing keeps roughly {@code 2 / (w + 1)} of the shingles, yet <i>guarantees</i> that any shared run of at
 * least {@code SHINGLE_WORDS + WINNOW_WINDOW - 1} = {@value #GUARANTEE_WORDS} words produces at least one shared
 * fingerprint. That makes the fingerprints small enough to store on every article and look up with an index.
 */
public final class Fingerprinter {

    public static final int SHINGLE_WORDS = 8;
    public static final int WINNOW_WINDOW = 6;
    public static final int GUARANTEE_WORDS = SHINGLE_WORDS + WINNOW_WINDOW - 1;

    private static final long FNV_OFFSET = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    private Fingerprinter() {
    }

    /** Fingerprints to store on an article so later submissions can be checked against it. */
    public static List<Long> fingerprints(String html) {
        return new ArrayList<>(winnow(shingleHashes(parse(html).words())));
    }

    // ---- text -> words / blocks ----------------------------------------------------------------------------

    public static ParsedDocument parse(String html) {
        ParsedDocument out = new ParsedDocument();
        if (html == null || html.isBlank()) {
            return out;
        }
        Element body = Jsoup.parse(html).body();
        List<Element> owners = new ArrayList<>();
        List<StringBuilder> texts = new ArrayList<>();
        List<int[]> quotedCounts = new ArrayList<>(); // {quotedChars, totalChars}

        NodeTraversor.traverse((Node node, int depth) -> {
            if (node instanceof Element el && "a".equals(el.tagName())) {
                String href = el.attr("href");
                if (!href.isBlank()) out.hrefs().add(href);
            }
            if (!(node instanceof TextNode textNode)) return;
            String text = textNode.text();
            if (text.isBlank()) return;
            Element owner = nearestBlock(node);
            if (owners.isEmpty() || owners.get(owners.size() - 1) != owner) {
                owners.add(owner);
                texts.add(new StringBuilder());
                quotedCounts.add(new int[2]);
            }
            texts.get(texts.size() - 1).append(text).append(' ');
            int[] qc = quotedCounts.get(quotedCounts.size() - 1);
            qc[1] += text.length();
            if (isQuoted(node)) qc[0] += text.length();
        }, body);

        StringBuilder all = new StringBuilder();
        for (int i = 0; i < texts.size(); i++) {
            String blockText = texts.get(i).toString().trim().replaceAll("\\s+", " ");
            boolean quoted = quotedCounts.get(i)[0] * 2 >= quotedCounts.get(i)[1];
            int firstWord = out.words().size();
            List<ParsedDocument.Token> tokens = new ArrayList<>();
            for (String raw : blockText.split(" ")) {
                if (raw.isEmpty()) continue;
                int start = out.words().size();
                for (String w : normalize(raw).split(" ")) {
                    if (!w.isEmpty()) out.words().add(w);
                }
                tokens.add(new ParsedDocument.Token(raw, start, out.words().size() - start));
            }
            out.blocks().add(new ParsedDocument.Block(blockText, quoted, firstWord,
                    out.words().size() - firstWord, tokens));
            all.append(normalize(blockText)).append(' ');
        }
        out.setNormalizedText(all.toString());
        return out;
    }

    private static Element nearestBlock(Node node) {
        Node n = node.parent();
        while (n instanceof Element e) {
            if (e.isBlock() || "body".equals(e.tagName())) return e;
            n = e.parent();
        }
        return null;
    }

    private static boolean isQuoted(Node node) {
        for (Node n = node.parent(); n instanceof Element e; n = n.parent()) {
            String tag = e.tagName();
            if ("blockquote".equals(tag) || "q".equals(tag)) return true;
        }
        return false;
    }

    public static String normalize(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    // ---- shingling / winnowing -----------------------------------------------------------------------------

    /** One 64-bit FNV-1a hash per run of {@link #SHINGLE_WORDS} consecutive words. */
    public static long[] shingleHashes(List<String> words) {
        int n = words.size() - SHINGLE_WORDS + 1;
        if (n <= 0) return new long[0];
        long[] out = new long[n];
        for (int i = 0; i < n; i++) {
            long h = FNV_OFFSET;
            for (int j = i; j < i + SHINGLE_WORDS; j++) {
                String w = words.get(j);
                for (int k = 0; k < w.length(); k++) {
                    h ^= w.charAt(k);
                    h *= FNV_PRIME;
                }
                h ^= ' ';
                h *= FNV_PRIME;
            }
            out[i] = h;
        }
        return out;
    }

    /** Minimum hash of every window of {@link #WINNOW_WINDOW} shingles (rightmost on ties), deduplicated. */
    public static LinkedHashSet<Long> winnow(long[] hashes) {
        LinkedHashSet<Long> out = new LinkedHashSet<>();
        for (int idx : winnowIndices(hashes)) {
            out.add(hashes[idx]);
        }
        return out;
    }

    /** Index of the selected shingle for each window, in window order (may repeat). */
    public static int[] winnowIndices(long[] hashes) {
        if (hashes.length == 0) return new int[0];
        int windows = Math.max(1, hashes.length - WINNOW_WINDOW + 1);
        int window = Math.min(WINNOW_WINDOW, hashes.length);
        int[] picked = new int[windows];
        for (int start = 0; start < windows; start++) {
            int min = start;
            for (int i = start; i < start + window; i++) {
                if (hashes[i] <= hashes[min]) min = i;
            }
            picked[start] = min;
        }
        return picked;
    }
}
