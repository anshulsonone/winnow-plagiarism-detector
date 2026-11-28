package io.github.anshulsonone.winnow.core;

import io.github.anshulsonone.winnow.demo.SeedData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class PlagiarismDetectorTest {

    private FingerprintIndex index;
    private PlagiarismDetector detector;

    @BeforeEach
    void setUp() {
        index = new FingerprintIndex();
        SeedData.corpus().forEach(index::add);
        detector = new PlagiarismDetector(index);
    }

    private Report check(SeedData.Scenario s) {
        return detector.check(new Article("sub", s.title(), s.authorId(), s.authorName(),
                Instant.parse("2026-11-01T12:00:00Z"), s.html()));
    }

    static Stream<SeedData.Scenario> scenarios() {
        return SeedData.scenarios().stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("scenarios")
    void everyScenarioGetsItsExpectedVerdict(SeedData.Scenario s) {
        assertThat(check(s).plagiarised()).as(s.id()).isEqualTo("PLAGIARISED".equals(s.expect()));
    }

    @Test
    void copyPasteIsAttributedToTheRightSourceAndParagraphs() {
        Report r = check(byId("copy-paste"));
        assertThat(r.matches()).extracting(Report.SourceMatch::articleId).containsExactly("a-tiny-forests");
        assertThat(r.blocks()).extracting(Report.BlockResult::verdict).containsExactly(
                Report.Verdict.ORIGINAL, Report.Verdict.ORIGINAL, Report.Verdict.COPIED, Report.Verdict.COPIED,
                Report.Verdict.ORIGINAL);
        assertThat(r.uncitedCopiedWords()).isGreaterThanOrEqualTo(PlagiarismDetector.DEFAULT_MIN_COPIED_WORDS);
    }

    @Test
    void aSourcePublishedLaterIsSkippedNotBlamed() {
        Report r = check(byId("copy-paste"));
        assertThat(r.skipped()).extracting(Report.SkippedSource::articleId).contains("a-forests-repost");
    }

    @Test
    void linkingToTheSourceCitesIt() {
        Report r = check(byId("cited-link"));
        assertThat(r.blocks()).extracting(Report.BlockResult::verdict).contains(Report.Verdict.CITED_LINK);
        assertThat(r.matches()).isEmpty();
    }

    @Test
    void mentioningTheTitleCitesIt() {
        String html = "<p>From \"The Quiet Comeback of the Paper Notebook\":</p>" + paragraph(SeedData.NOTEBOOK, 1);
        Report r = detector.check(new Article("sub", "t", "u-you", "You", null, html));
        assertThat(r.plagiarised()).isFalse();
        assertThat(r.blocks()).extracting(Report.BlockResult::verdict).contains(Report.Verdict.CITED_TITLE);
    }

    @Test
    void anAttributedQuoteIsFineButAnAnonymousOneIsNot() {
        assertThat(check(byId("quote")).blocks()).extracting(Report.BlockResult::verdict)
                .contains(Report.Verdict.QUOTE_ATTRIBUTED);
        assertThat(check(byId("unattributed-quote")).plagiarised()).isTrue();
    }

    @Test
    void reusingYourOwnWorkIsNotPlagiarism() {
        Report r = check(byId("own-work"));
        assertThat(r.plagiarised()).isFalse();
        assertThat(r.skipped()).extracting(Report.SkippedSource::articleId).contains("a-sourdough-starter");
    }

    @Test
    void aSingleBorrowedSentenceStaysUnderTheThreshold() {
        String html = "<p>Some intro of my own about gardens.</p><p>Temperature changes everything. A warm kitchen "
                + "favours the yeast and gives a milder loaf, while a cool one gives the bacteria more time.</p>";
        Report r = detector.check(new Article("sub", "t", "u-you", "You", null, html));
        assertThat(r.plagiarised()).isFalse();
    }

    @Test
    void markupCasingAndPunctuationDoNotHideACopy() {
        String copied = paragraph(SeedData.FORESTS, 2).toUpperCase()
                .replace(".", "!!").replace(",", " ;").replace("<P>", "<div><em>").replace("</P>", "</em></div>");
        Report r = detector.check(new Article("sub", "t", "u-you", "You", null, copied + paragraph(SeedData.FORESTS, 3)));
        assertThat(r.plagiarised()).isTrue();
    }

    private static SeedData.Scenario byId(String id) {
        return SeedData.scenarios().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
    }

    /** The n-th paragraph (0 = heading) of a seed article as HTML. */
    private static String paragraph(Article a, int n) {
        List<String> parts = org.jsoup.Jsoup.parse(a.html()).body().children().stream().map(org.jsoup.nodes.Element::outerHtml).toList();
        return parts.get(n);
    }
}
