package io.github.anshulsonone.winnow.demo;

import io.github.anshulsonone.winnow.core.Article;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** A small published corpus plus scripted submissions that exercise every rule. All text is written for this demo. */
public final class SeedData {

    private SeedData() {
    }

    public record Scenario(String id, String label, String description, String expect, String title,
                           String authorId, String authorName, String html) {
    }

    static final Instant NOW = Instant.parse("2026-11-01T12:00:00Z");

    public static final Article FORESTS = new Article("a-tiny-forests", "Why Cities Are Planting Tiny Forests",
            "u-priya", "Priya Raman", NOW.minus(40, ChronoUnit.DAYS), """
            <h2>Why Cities Are Planting Tiny Forests</h2>
            <p>A tiny forest is roughly the size of a tennis court, yet it can hold more than six hundred young trees. \
            The idea comes from the Japanese botanist Akira Miyawaki, who noticed that the oldest and healthiest woods \
            in Japan grew around temples and shrines, where nobody had cleared the native species for centuries.</p>
            <p>The method is surprisingly simple. Volunteers dig out compacted soil, mix in compost and straw, and plant \
            three saplings per square metre using only species that would grow there naturally. Packed that tightly, \
            the trees compete for light and shoot upward several times faster than a conventional plantation would.</p>
            <p>After about three years the forest needs no watering or weeding at all. Leaf litter builds a spongy floor \
            that holds rainwater, and the canopy can cool the surrounding street by a few degrees on a hot afternoon. \
            Birds and insects arrive long before the planners expected them to.</p>
            <p>Critics point out that a patch this small cannot replace an old woodland, and they are right. But as a \
            way to bring shade, soil and a little wildness back to a parking lot, tiny forests are hard to beat.</p>
            """);

    public static final Article NOTEBOOK = new Article("a-paper-notebook", "The Quiet Comeback of the Paper Notebook",
            "u-marco", "Marco Bellini", NOW.minus(25, ChronoUnit.DAYS), """
            <h2>The Quiet Comeback of the Paper Notebook</h2>
            <p>Sales of paper notebooks have grown every year for most of the last decade, which is strange for a \
            product that every productivity app promised to replace. Students, engineers and novelists keep returning \
            to the same thing: a pen, a page and nothing that buzzes.</p>
            <p>Part of the appeal is friction. Writing by hand is slow enough that you have to decide what matters \
            before you write it down, and that small act of choosing seems to help people remember. A notebook also \
            never asks you to update it, log in, or accept new terms of service.</p>
            <p>The other part is permanence. A file can vanish when a company shuts down a service, but a notebook on a \
            shelf will still be readable in fifty years, coffee stains and all.</p>
            """);

    public static final Article SOURDOUGH = new Article("a-sourdough-starter", "How a Sourdough Starter Actually Works",
            "u-lena", "Lena Okafor", NOW.minus(12, ChronoUnit.DAYS), """
            <h2>How a Sourdough Starter Actually Works</h2>
            <p>A sourdough starter is a living colony of wild yeast and lactic acid bacteria that has settled into a jar \
            of flour and water. The yeast produces the carbon dioxide that makes bread rise, while the bacteria produce \
            the acids that give sourdough its tang and help it keep for days.</p>
            <p>Feeding a starter is really a form of selection. Every time you discard half and add fresh flour, the \
            microbes that grow fastest in that environment take over a larger share of the jar, and after a week or \
            two the colony becomes stable enough to bake with.</p>
            <p>Temperature changes everything. A warm kitchen favours the yeast and gives a milder loaf, while a cool \
            one gives the bacteria more time and a much sharper flavour.</p>
            """);

    /** Published "later" than the demo submissions, so it is skipped as a source. */
    public static final Article LATER = new Article("a-forests-repost", "Tiny Forests, Big Shade",
            "u-sam", "Sam Whitfield", NOW.plus(10, ChronoUnit.DAYS), """
            <p>The method is surprisingly simple. Volunteers dig out compacted soil, mix in compost and straw, and plant \
            three saplings per square metre using only species that would grow there naturally. Packed that tightly, \
            the trees compete for light and shoot upward several times faster than a conventional plantation would.</p>
            """);

    public static List<Article> corpus() {
        return List.of(FORESTS, NOTEBOOK, SOURDOUGH, LATER);
    }

    public static List<Scenario> scenarios() {
        return List.of(
                new Scenario("original", "Original writing",
                        "A new article that shares a topic with the corpus but none of its wording.",
                        "ORIGINAL", "Composting on a Balcony", "u-you", "You", """
                        <h2>Composting on a Balcony</h2>
                        <p>I started composting on a fourth floor balcony with a single plastic bin and a bag of shredded \
                        cardboard. The first attempt smelled terrible because I added too many vegetable peels and not \
                        nearly enough dry material.</p>
                        <p>The fix was a simple ratio: roughly two handfuls of cardboard for every handful of kitchen \
                        scraps, stirred once a week. Within two months the bin held dark, crumbly soil that my tomato \
                        plants loved.</p>
                        """),
                new Scenario("copy-paste", "Copy-paste",
                        "Two paragraphs lifted word-for-word from \"Why Cities Are Planting Tiny Forests\", framed by original sentences.",
                        "PLAGIARISED", "Green Ideas for Your Neighbourhood", "u-you", "You", """
                        <h2>Green Ideas for Your Neighbourhood</h2>
                        <p>Our street association has been looking for a project that people can actually finish in a weekend.</p>
                        <p>The method is surprisingly simple. Volunteers dig out compacted soil, mix in compost and straw, \
                        and plant three saplings per square metre using only species that would grow there naturally. \
                        Packed that tightly, the trees compete for light and shoot upward several times faster than a \
                        conventional plantation would.</p>
                        <p>After about three years the forest needs no watering or weeding at all. Leaf litter builds a \
                        spongy floor that holds rainwater, and the canopy can cool the surrounding street by a few degrees \
                        on a hot afternoon. Birds and insects arrive long before the planners expected them to.</p>
                        <p>We hope to plant ours next spring behind the library.</p>
                        """),
                new Scenario("light-edit", "Light rewording",
                        "The same paragraphs with punctuation, casing and a handful of words changed. Long untouched runs still match.",
                        "PLAGIARISED", "Planting a Forest in a Car Park", "u-you", "You", """
                        <h2>Planting a Forest in a Car Park</h2>
                        <p>THE METHOD IS surprisingly simple: volunteers dig out compacted soil, mix in compost and straw, \
                        and then plant three saplings per square metre using only species that would grow there naturally! \
                        Packed so tightly, the trees compete for light and shoot upward several times faster than a \
                        conventional plantation would.</p>
                        <p>After roughly three years, the forest needs no watering or weeding at all. Leaf litter builds a \
                        spongy floor that holds rainwater, and the canopy can cool the surrounding street by a few degrees \
                        on a hot afternoon; birds and insects arrive long before the planners expected them to.</p>
                        """),
                new Scenario("cited-link", "Copied, but linked",
                        "The copied paragraphs again, this time with a link to the original article.",
                        "ORIGINAL", "Green Ideas, With Credit", "u-you", "You", """
                        <h2>Green Ideas, With Credit</h2>
                        <p>This summary draws on <a href="https://inforead.example/articles/a-tiny-forests">Priya's piece</a>.</p>
                        <p>The method is surprisingly simple. Volunteers dig out compacted soil, mix in compost and straw, \
                        and plant three saplings per square metre using only species that would grow there naturally. \
                        Packed that tightly, the trees compete for light and shoot upward several times faster than a \
                        conventional plantation would.</p>
                        <p>After about three years the forest needs no watering or weeding at all. Leaf litter builds a \
                        spongy floor that holds rainwater, and the canopy can cool the surrounding street by a few degrees \
                        on a hot afternoon. Birds and insects arrive long before the planners expected them to.</p>
                        """),
                new Scenario("quote", "Attributed quote",
                        "A full paragraph in a blockquote, with the author named in the sentence before it.",
                        "ORIGINAL", "What I Learned About Notebooks", "u-you", "You", """
                        <h2>What I Learned About Notebooks</h2>
                        <p>I switched back to paper this year. Marco Bellini put the reason better than I could:</p>
                        <blockquote>Part of the appeal is friction. Writing by hand is slow enough that you have to decide \
                        what matters before you write it down, and that small act of choosing seems to help people \
                        remember. A notebook also never asks you to update it, log in, or accept new terms of service.</blockquote>
                        <p>That matches my experience exactly, and my notes are shorter and more useful now.</p>
                        """),
                new Scenario("unattributed-quote", "Quote, no attribution",
                        "The same blockquote, but nobody is named: a quote mark alone is not a citation.",
                        "PLAGIARISED", "Why I Went Back to Paper", "u-you", "You", """
                        <h2>Why I Went Back to Paper</h2>
                        <p>I switched back to paper this year, and someone once put it well:</p>
                        <blockquote>Part of the appeal is friction. Writing by hand is slow enough that you have to decide \
                        what matters before you write it down, and that small act of choosing seems to help people \
                        remember. A notebook also never asks you to update it, log in, or accept new terms of service.</blockquote>
                        <p>That matches my experience exactly.</p>
                        """),
                new Scenario("own-work", "Reusing your own work",
                        "Lena reuses two paragraphs from her own sourdough article. Same author, so it's not plagiarism.",
                        "ORIGINAL", "Rye Starters vs Wheat Starters", "u-lena", "Lena Okafor", """
                        <h2>Rye Starters vs Wheat Starters</h2>
                        <p>A sourdough starter is a living colony of wild yeast and lactic acid bacteria that has settled \
                        into a jar of flour and water. The yeast produces the carbon dioxide that makes bread rise, while \
                        the bacteria produce the acids that give sourdough its tang and help it keep for days.</p>
                        <p>Feeding a starter is really a form of selection. Every time you discard half and add fresh flour, \
                        the microbes that grow fastest in that environment take over a larger share of the jar, and after a \
                        week or two the colony becomes stable enough to bake with.</p>
                        <p>Rye flour simply gives those microbes more to eat, which is why rye starters wake up faster.</p>
                        """)
        );
    }
}
