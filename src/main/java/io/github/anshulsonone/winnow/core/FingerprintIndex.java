package io.github.anshulsonone.winnow.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Inverted index from fingerprint to the articles that contain it.
 * <p>
 * In production this role is played by a document database query ({@code array-contains-any} on a
 * {@code content_fingerprints} field). The contract is the same: given some fingerprints, return the stored
 * articles that share at least one, capped per probe batch so one popular phrase can't fan out unboundedly.
 */
public class FingerprintIndex {

    /** Stored article plus its fingerprints. */
    public record Entry(Article article, Set<Long> fingerprints) {
    }

    static final int PROBE_BATCH = 30;
    static final int MAX_PROBE_FINGERPRINTS = 1_500;
    static final int CANDIDATES_PER_BATCH = 50;

    private final Map<String, Entry> articles = new ConcurrentHashMap<>();
    private final Map<Long, Set<String>> postings = new ConcurrentHashMap<>();

    public synchronized Entry add(Article article) {
        remove(article.id());
        Set<Long> fps = Set.copyOf(Fingerprinter.fingerprints(article.html()));
        Entry entry = new Entry(article, fps);
        articles.put(article.id(), entry);
        for (Long fp : fps) {
            postings.computeIfAbsent(fp, k -> ConcurrentHashMap.newKeySet()).add(article.id());
        }
        return entry;
    }

    public synchronized void remove(String articleId) {
        Entry old = articles.remove(articleId);
        if (old == null) return;
        for (Long fp : old.fingerprints()) {
            Set<String> ids = postings.get(fp);
            if (ids != null) {
                ids.remove(articleId);
                if (ids.isEmpty()) postings.remove(fp);
            }
        }
    }

    public Collection<Entry> all() {
        return articles.values();
    }

    public Entry get(String id) {
        return articles.get(id);
    }

    public int size() {
        return articles.size();
    }

    /**
     * Articles sharing any of {@code fingerprints}. Very long submissions are probed with an even sample: copied
     * sections are dense in fingerprints, so a sample still hits every real source.
     */
    public Map<String, Entry> candidates(List<Long> fingerprints) {
        List<Long> probe = fingerprints;
        if (probe.size() > MAX_PROBE_FINGERPRINTS) {
            probe = new ArrayList<>(MAX_PROBE_FINGERPRINTS);
            double step = (double) fingerprints.size() / MAX_PROBE_FINGERPRINTS;
            for (int i = 0; i < MAX_PROBE_FINGERPRINTS; i++) {
                probe.add(fingerprints.get((int) (i * step)));
            }
        }
        Map<String, Entry> out = new LinkedHashMap<>();
        for (int i = 0; i < probe.size(); i += PROBE_BATCH) {
            int found = 0;
            outer:
            for (Long fp : probe.subList(i, Math.min(i + PROBE_BATCH, probe.size()))) {
                for (String id : postings.getOrDefault(fp, Set.of())) {
                    if (out.putIfAbsent(id, articles.get(id)) == null && ++found >= CANDIDATES_PER_BATCH) {
                        break outer;
                    }
                }
            }
        }
        out.values().removeIf(e -> e == null);
        return out;
    }
}
