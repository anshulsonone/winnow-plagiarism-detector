# winnow-plagiarism-detector

[![CI](https://github.com/anshulsonone/winnow-plagiarism-detector/actions/workflows/ci.yml/badge.svg)](https://github.com/anshulsonone/winnow-plagiarism-detector/actions/workflows/ci.yml)

I'm building InfoRead, a platform where people publish long-form articles. Pretty early on I needed a way to stop
people from pasting someone else's article and publishing it as their own. This repo pulls that check out of the
main backend into something small you can run and poke at.

![screenshot](docs/screenshot.png)

## The problem

Comparing every new article against every old one, word by word, doesn't scale. Plain embeddings (which I do use
elsewhere) are good at "this whole article is basically the same as that one". They're bad at "paragraphs 3 and 4
were lifted from someone else and the rest is original".

I also didn't want to punish people for quoting properly. If you link to the original, mention its title, or put
it in a blockquote and say who wrote it, that's a citation, not plagiarism.

## How it works

It uses winnowing, the same idea behind Stanford's MOSS tool
([paper](https://theory.stanford.edu/~aiken/publications/papers/sigmod03.pdf)):

1. Strip the HTML and normalise the text (lowercase, drop punctuation), so formatting tricks don't help.
2. Hash every run of 8 consecutive words.
3. Slide a window over 6 of those hashes at a time and keep only the smallest one in each window.

That keeps roughly 30% of the hashes, but it guarantees that any copied run of 13 or more words shows up as a shared
fingerprint. That's small enough to store on each article and look up with an index.

When a new article comes in:

- find earlier articles that share any fingerprints
- skip ones by the same author (reusing your own writing is fine) and ones published *after* this article
- for each paragraph, work out what fraction of its words were covered by shared fingerprints
- if a paragraph is 60%+ copied and not cited, it counts against the article
- flag the article if those paragraphs add up to 40+ words, so one borrowed sentence doesn't sink anyone

The demo has a handful of scenarios you can click through: straight copy-paste, light rewording, copying with a
link, an attributed quote vs. an anonymous one, and an author reusing their own paragraphs. There's also a little
"winnowing explorer" at the bottom where you can type text and see which hashes get kept.

![winnowing explorer](docs/explorer.png)

## Running it

You need Java 21. The Maven wrapper is included.

```bash
./mvnw spring-boot:run
```

Then open http://localhost:8080.

If you just want the API:

```bash
curl -s localhost:8080/api/check -H 'Content-Type: application/json' \
  -d '{"title":"Test","authorId":"u-you","html":"<p>your article here</p>"}'
```

## Tests

`./mvnw test`. The one I like most is a property test: it generates 200 random pairs of documents that share a
13-word run and checks that winnowing always finds it. There's another that checks unrelated documents share
nothing, plus tests for each scenario and citation rule.

## Notes

- In InfoRead the fingerprints live on each article document in Firestore and the lookup is an
  `array-contains-any` query. Here it's an in-memory index so you don't need any cloud setup. The detection logic
  is the same.
- This runs before the AI scoring step, which is in [ai-article-scorer](https://github.com/anshulsonone/ai-article-scorer).
- Code layout: `core/` has the algorithm, `demo/` has the sample data and REST endpoints, and the UI is plain
  HTML/JS in `resources/static`.
