package io.github.anshulsonone.winnow.core;

import io.github.anshulsonone.winnow.core.Report.BlockResult;
import io.github.anshulsonone.winnow.core.Report.SkippedSource;
import io.github.anshulsonone.winnow.core.Report.SourceMatch;
import io.github.anshulsonone.winnow.core.Report.Verdict;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Paragraph-level, citation-aware copy detection against articles already in the index.
 * <p>
 * For every earlier article from <i>another</i> author that shares fingerprints with the submission, each
 * paragraph's copied-word coverage is computed. A paragraph that is mostly copied
 * (coverage ≥ {@code sectionCoverage}) counts as plagiarised unless it is cited:
 * <ul>
 *   <li>the article links to the source anywhere, or</li>
 *   <li>the article mentions the source's title (3+ words) anywhere, or</li>
 *   <li>the paragraph is a quote and the source's author is named in it or in the paragraph just before/after.</li>
 * </ul>
 * The submission is flagged when uncited copied paragraphs total at least {@code minCopiedWords} words — so a
 * single borrowed sentence or a common phrase never sinks an article, but a lifted section does.
 */
public class PlagiarismDetector {

    public static final int DEFAULT_MIN_COPIED_WORDS = 40;
    public static final double DEFAULT_SECTION_COVERAGE = 0.6;
    private static final int EXCERPT_CHARS = 160;

    private final FingerprintIndex index;
    private final int minCopiedWords;
    private final double sectionCoverage;

    public PlagiarismDetector(FingerprintIndex index) {
        this(index, DEFAULT_MIN_COPIED_WORDS, DEFAULT_SECTION_COVERAGE);
    }

    public PlagiarismDetector(FingerprintIndex index, int minCopiedWords, double sectionCoverage) {
        this.index = index;
        this.minCopiedWords = minCopiedWords;
        this.sectionCoverage = sectionCoverage;
    }

    public Report check(Article submission) {
        long started = System.nanoTime();
        ParsedDocument parsed = Fingerprinter.parse(submission.html());
        long[] hashes = Fingerprinter.shingleHashes(parsed.words());
        LinkedHashSet<Long> own = Fingerprinter.winnow(hashes);
        List<Long> fingerprints = new ArrayList<>(own);
        int nBlocks = parsed.blocks().size();

        Verdict[] verdicts = new Verdict[nBlocks];
        double[] bestCoverage = new double[nBlocks];
        String[] blockSource = new String[nBlocks];
        String[] blockSourceTitle = new String[nBlocks];
        boolean[] anyCovered = new boolean[parsed.words().size()];
        java.util.Arrays.fill(verdicts, Verdict.ORIGINAL);

        List<SourceMatch> matches = new ArrayList<>();
        List<SkippedSource> skipped = new ArrayList<>();
        Map<String, FingerprintIndex.Entry> candidates = own.isEmpty() ? Map.of() : index.candidates(fingerprints);
        int eligible = 0;

        for (FingerprintIndex.Entry entry : candidates.values()) {
            Article source = entry.article();
            String whyNot = ineligibleReason(source, submission);
            if (whyNot != null) {
                skipped.add(new SkippedSource(source.id(), source.title(), whyNot));
                continue;
            }
            Set<Long> shared = new HashSet<>(entry.fingerprints());
            shared.retainAll(own);
            if (shared.isEmpty()) continue;
            eligible++;

            boolean[] covered = new boolean[parsed.words().size()];
            for (int i = 0; i < hashes.length; i++) {
                if (shared.contains(hashes[i])) {
                    for (int j = i; j < i + Fingerprinter.SHINGLE_WORDS; j++) {
                        covered[j] = true;
                        anyCovered[j] = true;
                    }
                }
            }

            boolean linked = linksTo(parsed, source.id());
            boolean titled = mentionsTitle(parsed, source.title());
            int copiedWords = 0;
            String excerpt = null;

            for (int b = 0; b < nBlocks; b++) {
                ParsedDocument.Block block = parsed.blocks().get(b);
                if (block.wordCount() == 0) continue;
                int c = 0;
                for (int w = block.firstWord(); w < block.firstWord() + block.wordCount(); w++) {
                    if (covered[w]) c++;
                }
                double coverage = (double) c / block.wordCount();
                if (coverage > bestCoverage[b]) {
                    bestCoverage[b] = coverage;
                    if (verdicts[b] == Verdict.ORIGINAL || verdicts[b] == Verdict.PARTIAL_OVERLAP) {
                        blockSource[b] = source.id();
                        blockSourceTitle[b] = source.title();
                    }
                }
                if (coverage <= 0) continue;
                if (coverage < sectionCoverage) {
                    if (verdicts[b] == Verdict.ORIGINAL) verdicts[b] = Verdict.PARTIAL_OVERLAP;
                    continue;
                }

                Verdict v;
                if (linked) v = Verdict.CITED_LINK;
                else if (titled) v = Verdict.CITED_TITLE;
                else if (block.quoted() && mentionsNear(parsed, b, source.authorName())) v = Verdict.QUOTE_ATTRIBUTED;
                else v = Verdict.COPIED;

                if (rank(v) > rank(verdicts[b])) {
                    verdicts[b] = v;
                    blockSource[b] = source.id();
                    blockSourceTitle[b] = source.title();
                }
                if (v == Verdict.COPIED) {
                    copiedWords += block.wordCount();
                    if (excerpt == null) excerpt = truncate(block.text());
                }
            }
            if (copiedWords > 0) {
                matches.add(new SourceMatch(source.id(), source.title(), source.authorName(), copiedWords,
                        shared.size(), excerpt));
            }
        }

        List<BlockResult> blocks = new ArrayList<>(nBlocks);
        int totalUncited = 0;
        for (int b = 0; b < nBlocks; b++) {
            ParsedDocument.Block block = parsed.blocks().get(b);
            if (verdicts[b] == Verdict.COPIED) totalUncited += block.wordCount();
            List<Report.Token> tokens = new ArrayList<>(block.tokens().size());
            for (ParsedDocument.Token t : block.tokens()) {
                boolean copied = false;
                for (int w = t.firstWord(); w < t.firstWord() + t.wordCount(); w++) {
                    if (anyCovered[w]) { copied = true; break; }
                }
                tokens.add(new Report.Token(t.text(), copied));
            }
            boolean hasSource = verdicts[b] != Verdict.ORIGINAL;
            blocks.add(new BlockResult(b, block.text(), block.quoted(), block.wordCount(),
                    Math.round(bestCoverage[b] * 1000) / 1000d, verdicts[b],
                    hasSource ? blockSource[b] : null, hasSource ? blockSourceTitle[b] : null, tokens));
        }
        matches.sort(Comparator.comparingInt(SourceMatch::copiedWords).reversed());

        long micros = (System.nanoTime() - started) / 1_000;
        Report.Stats stats = new Report.Stats(parsed.words().size(), hashes.length, fingerprints.size(),
                candidates.size(), eligible, micros);
        return new Report(totalUncited >= minCopiedWords, totalUncited, minCopiedWords, matches, blocks, skipped, stats);
    }

    private static int rank(Verdict v) {
        return switch (v) {
            case ORIGINAL -> 0;
            case PARTIAL_OVERLAP -> 1;
            case CITED_LINK, CITED_TITLE, QUOTE_ATTRIBUTED -> 2;
            case COPIED -> 3;
        };
    }

    /** Only earlier work by someone else counts: reusing your own paragraphs isn't plagiarism. */
    static String ineligibleReason(Article source, Article submission) {
        if (source.id().equals(submission.id())) {
            return "same article";
        }
        if (source.authorId() != null && source.authorId().equals(submission.authorId())) {
            return "same author — reusing your own writing isn't plagiarism";
        }
        if (submission.publishedOn() != null && source.publishedOn() != null
                && source.publishedOn().isAfter(submission.publishedOn())) {
            return "published after this article — it would be the copy, not the original";
        }
        return null;
    }

    private static boolean linksTo(ParsedDocument parsed, String articleId) {
        for (String href : parsed.hrefs()) {
            if (href.contains(articleId)) return true;
        }
        return false;
    }

    private static boolean mentionsTitle(ParsedDocument parsed, String title) {
        String t = Fingerprinter.normalize(title);
        return t.split(" ").length >= 3 && parsed.normalizedText().contains(t);
    }

    /** Attribution in the quoted paragraph itself or the paragraph just before/after it. */
    private static boolean mentionsNear(ParsedDocument parsed, int blockIndex, String name) {
        String n = Fingerprinter.normalize(name);
        if (n.isEmpty()) return false;
        int last = parsed.blocks().size() - 1;
        for (int b = Math.max(0, blockIndex - 1); b <= Math.min(last, blockIndex + 1); b++) {
            if (Fingerprinter.normalize(parsed.blocks().get(b).text()).contains(n)) return true;
        }
        return false;
    }

    private static String truncate(String s) {
        return s.length() <= EXCERPT_CHARS ? s : s.substring(0, EXCERPT_CHARS).trim() + "…";
    }
}
