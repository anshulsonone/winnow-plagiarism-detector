package io.github.anshulsonone.winnow.core;

import java.time.Instant;

/**
 * An article as the detector sees it.
 *
 * @param id          article id; a submission that links to a source by id counts as citing it
 * @param title       title; mentioning a source's title (3+ words) counts as citing it
 * @param authorId    reusing your own earlier paragraphs is never plagiarism
 * @param authorName  used to recognise attributed quotes ("As Priya Raman wrote: ...")
 * @param publishedOn sources published after this are skipped, so a later copy can't make the original look copied
 * @param html        article body
 */
public record Article(String id, String title, String authorId, String authorName, Instant publishedOn, String html) {
}
