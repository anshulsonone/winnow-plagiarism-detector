package io.github.anshulsonone.winnow.core;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FingerprinterTest {

    private static final Random RNG = new Random(42);

    private static List<String> randomWords(int n) {
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add("w" + Long.toString(RNG.nextLong() & Long.MAX_VALUE, 36));
        return out;
    }

    private static Set<Long> fps(List<String> words) {
        return Fingerprinter.winnow(Fingerprinter.shingleHashes(words));
    }

    /** The winnowing guarantee: any shared run of >= w + k - 1 words yields a shared fingerprint. */
    @RepeatedTest(200)
    void anySharedRunAtTheGuaranteeLengthIsDetected() {
        List<String> shared = randomWords(Fingerprinter.GUARANTEE_WORDS);
        List<String> a = new ArrayList<>(randomWords(RNG.nextInt(60)));
        a.addAll(shared);
        a.addAll(randomWords(RNG.nextInt(60)));
        List<String> b = new ArrayList<>(randomWords(RNG.nextInt(60)));
        b.addAll(shared);
        b.addAll(randomWords(RNG.nextInt(60)));

        Set<Long> common = new HashSet<>(fps(a));
        common.retainAll(fps(b));
        assertThat(common).isNotEmpty();
    }

    @Test
    void unrelatedTextsShareNothing() {
        Set<Long> common = new HashSet<>(fps(randomWords(500)));
        common.retainAll(fps(randomWords(500)));
        assertThat(common).isEmpty();
    }

    @Test
    void winnowingKeepsAboutTwoInEveryWindowPlusOneShingles() {
        long[] hashes = Fingerprinter.shingleHashes(randomWords(5_000));
        double density = (double) Fingerprinter.winnow(hashes).size() / hashes.length;
        // Expected density for random hashes is 2 / (w + 1) = 0.286 for w = 6.
        assertThat(density).isBetween(0.24, 0.33);
    }

    @Test
    void normalisationIgnoresCaseMarkupAndPunctuation() {
        String a = "<p>The QUICK brown fox—jumps over the lazy dog's back, again and again.</p>";
        String b = "<div>the quick <b>brown</b> fox jumps over the lazy dog s back again and again</div>";
        assertThat(Fingerprinter.fingerprints(a)).isEqualTo(Fingerprinter.fingerprints(b));
    }

    @Test
    void blocksTrackQuotesAndTokens() {
        ParsedDocument d = Fingerprinter.parse("<p>Intro line here.</p><blockquote>Quoted words, all of them.</blockquote>");
        assertThat(d.blocks()).hasSize(2);
        assertThat(d.blocks().get(0).quoted()).isFalse();
        assertThat(d.blocks().get(1).quoted()).isTrue();
        assertThat(d.blocks().get(1).tokens()).extracting(ParsedDocument.Token::text)
                .containsExactly("Quoted", "words,", "all", "of", "them.");
    }
}
