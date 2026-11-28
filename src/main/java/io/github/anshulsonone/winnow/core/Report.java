package io.github.anshulsonone.winnow.core;

import java.util.List;

/**
 * Result of checking one submission.
 *
 * @param plagiarised         true when uncited copied paragraphs add up to at least {@code minCopiedWords}
 * @param uncitedCopiedWords  words in paragraphs that were mostly copied and not cited
 * @param minCopiedWords      the threshold used
 * @param matches             one entry per source that contributed uncited copying, most copied first
 * @param blocks              per-paragraph breakdown (for highlighting)
 * @param skipped             sources that shared fingerprints but were ruled out, and why
 * @param stats               pipeline numbers
 */
public record Report(boolean plagiarised,
                     int uncitedCopiedWords,
                     int minCopiedWords,
                     List<SourceMatch> matches,
                     List<BlockResult> blocks,
                     List<SkippedSource> skipped,
                     Stats stats) {

    public enum Verdict {
        /** Little or nothing in common with any eligible source. */
        ORIGINAL,
        /** Some shared phrases, but below the per-paragraph coverage threshold. */
        PARTIAL_OVERLAP,
        /** Mostly copied and not cited: counts towards plagiarism. */
        COPIED,
        /** Mostly copied, but the article links to the source. */
        CITED_LINK,
        /** Mostly copied, but the article names the source's title. */
        CITED_TITLE,
        /** A quote attributed to the source's author in or next to the quote. */
        QUOTE_ATTRIBUTED
    }

    public record SourceMatch(String articleId, String title, String authorName, int copiedWords,
                              int sharedFingerprints, String excerpt) {
    }

    public record Token(String text, boolean copied) {
    }

    public record BlockResult(int index, String text, boolean quoted, int wordCount, double coverage,
                              Verdict verdict, String sourceId, String sourceTitle, List<Token> tokens) {
    }

    public record SkippedSource(String articleId, String title, String reason) {
    }

    public record Stats(int words, int shingles, int fingerprints, int candidates, int eligibleSources,
                        long elapsedMicros) {
    }
}
