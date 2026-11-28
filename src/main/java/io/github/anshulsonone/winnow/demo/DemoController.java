package io.github.anshulsonone.winnow.demo;

import io.github.anshulsonone.winnow.core.Article;
import io.github.anshulsonone.winnow.core.FingerprintIndex;
import io.github.anshulsonone.winnow.core.Fingerprinter;
import io.github.anshulsonone.winnow.core.PlagiarismDetector;
import io.github.anshulsonone.winnow.core.Report;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class DemoController {

    private static final int MAX_HTML_CHARS = 200_000;

    private final FingerprintIndex index;
    private final PlagiarismDetector detector;

    public DemoController(FingerprintIndex index, PlagiarismDetector detector) {
        this.index = index;
        this.detector = detector;
    }

    public record CheckRequest(String title, String authorId, String authorName, String html) {
    }

    public record CorpusItem(String id, String title, String authorName, String authorId, String publishedOn,
                             int words, int fingerprints, boolean seed, String html) {
    }

    @GetMapping("/corpus")
    public List<CorpusItem> corpus() {
        Set<String> seedIds = new HashSet<>();
        SeedData.corpus().forEach(a -> seedIds.add(a.id()));
        List<CorpusItem> out = new ArrayList<>();
        for (FingerprintIndex.Entry e : index.all()) {
            Article a = e.article();
            out.add(new CorpusItem(a.id(), a.title(), a.authorName(), a.authorId(),
                    a.publishedOn() == null ? null : a.publishedOn().toString(),
                    Fingerprinter.parse(a.html()).words().size(), e.fingerprints().size(), seedIds.contains(a.id()),
                    a.html()));
        }
        out.sort(Comparator.comparing(CorpusItem::publishedOn, Comparator.nullsLast(Comparator.naturalOrder())));
        return out;
    }

    @GetMapping("/scenarios")
    public List<SeedData.Scenario> scenarios() {
        return SeedData.scenarios();
    }

    @PostMapping("/check")
    public Report check(@RequestBody CheckRequest req) {
        return detector.check(toArticle(req, "submission"));
    }

    /** Adds a submission to the corpus so later checks are compared against it. */
    @PostMapping("/corpus")
    public CorpusItem publish(@RequestBody CheckRequest req) {
        if (index.size() >= 50) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Demo corpus is full; reset it first");
        }
        Article a = toArticle(req, "a-" + UUID.randomUUID().toString().substring(0, 8));
        Article published = new Article(a.id(), a.title(), a.authorId(), a.authorName(),
                SeedData.NOW.minusSeconds(60), a.html());
        FingerprintIndex.Entry e = index.add(published);
        return new CorpusItem(a.id(), a.title(), a.authorName(), a.authorId(), published.publishedOn().toString(),
                Fingerprinter.parse(a.html()).words().size(), e.fingerprints().size(), false, a.html());
    }

    @DeleteMapping("/corpus/{id}")
    public void remove(@PathVariable String id) {
        index.remove(id);
    }

    @PostMapping("/corpus/reset")
    public void reset() {
        for (FingerprintIndex.Entry e : List.copyOf(index.all())) {
            index.remove(e.article().id());
        }
        SeedData.corpus().forEach(index::add);
    }

    public record ExplainRequest(String text) {
    }

    public record Shingle(int index, String words, String hash, boolean selected) {
    }

    public record Explain(int shingleWords, int window, int guaranteeWords, List<String> words,
                          List<Shingle> shingles, List<Integer> windowPicks, int fingerprints, double density) {
    }

    /** Step-by-step view of shingling and winnowing for a short text. */
    @PostMapping("/explain")
    public Explain explain(@RequestBody ExplainRequest req) {
        String text = req.text() == null ? "" : req.text();
        List<String> words = Fingerprinter.parse("<p>" + escape(text.length() > 4_000 ? text.substring(0, 4_000) : text)
                + "</p>").words();
        if (words.size() > 120) words = words.subList(0, 120);
        long[] hashes = Fingerprinter.shingleHashes(words);
        int[] picks = Fingerprinter.winnowIndices(hashes);
        Set<Integer> selected = new HashSet<>();
        List<Integer> pickList = new ArrayList<>();
        for (int p : picks) {
            selected.add(p);
            pickList.add(p);
        }
        List<Shingle> shingles = new ArrayList<>();
        for (int i = 0; i < hashes.length; i++) {
            shingles.add(new Shingle(i, String.join(" ", words.subList(i, i + Fingerprinter.SHINGLE_WORDS)),
                    String.format("%016x", hashes[i]), selected.contains(i)));
        }
        int fps = Fingerprinter.winnow(hashes).size();
        return new Explain(Fingerprinter.SHINGLE_WORDS, Fingerprinter.WINNOW_WINDOW, Fingerprinter.GUARANTEE_WORDS,
                words, shingles, pickList, fps, hashes.length == 0 ? 0 : (double) fps / hashes.length);
    }

    @GetMapping("/info")
    public Map<String, Object> info() {
        return Map.of("shingleWords", Fingerprinter.SHINGLE_WORDS, "window", Fingerprinter.WINNOW_WINDOW,
                "guaranteeWords", Fingerprinter.GUARANTEE_WORDS,
                "minCopiedWords", PlagiarismDetector.DEFAULT_MIN_COPIED_WORDS,
                "sectionCoverage", PlagiarismDetector.DEFAULT_SECTION_COVERAGE);
    }

    private static Article toArticle(CheckRequest req, String id) {
        String html = req.html() == null ? "" : req.html();
        if (html.length() > MAX_HTML_CHARS) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Article is too long for the demo");
        }
        String authorId = req.authorId() == null || req.authorId().isBlank() ? "u-you" : req.authorId();
        String authorName = req.authorName() == null || req.authorName().isBlank() ? "You" : req.authorName();
        String title = req.title() == null || req.title().isBlank() ? "Untitled" : req.title();
        return new Article(id, title, authorId, authorName, SeedData.NOW, html);
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
