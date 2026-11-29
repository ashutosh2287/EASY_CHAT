package com.chatterbox.easychat.utils;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LinkPreviewFetcherTest {

    @Test
    public void extractFirstUrlPrefersHttpsAndIgnoresTrailingProsePunctuation() {
        String text = "Read https://example.com/story?q=1, then http://example.org and "
                + "https://second.example/path).";
        assertEquals("https://example.com/story?q=1", LinkPreviewFetcher.extractFirstUrl(text));
    }

    @Test
    public void extractFirstUrlRejectsLocalAndNonHttpsTargets() {
        assertNull(LinkPreviewFetcher.extractFirstUrl("http://example.com"));
        assertNull(LinkPreviewFetcher.extractFirstUrl("https://localhost/admin"));
        assertNull(LinkPreviewFetcher.extractFirstUrl("https://192.168.1.4/admin"));
        assertNull(LinkPreviewFetcher.extractFirstUrl("no url here"));
    }

    @Test
    public void parseHandlesUnorderedQuotedMetaTagsAndEntities() {
        String html = "<html><head>"
                + "<meta content='Alice &amp; Bob' property='og:title'>"
                + "<meta name=\"og:site_name\" content=\"Example News\">"
                + "<meta property=\"og:image\" content=\"/img/a.png\">"
                + "<title>Ignored</title></head></html>";
        LinkPreviewFetcher.LinkPreview preview =
                LinkPreviewFetcher.parse(html, "https://example.com/story");
        assertEquals("Alice & Bob", preview.getTitle());
        assertEquals("Example News", preview.getSiteName());
        assertEquals("https://example.com/img/a.png", preview.getImageUrl());

        Map<String, Object> data = preview.toMap();
        assertEquals(4, data.size());
        assertTrue(data.containsKey("imageUrl"));
        assertFalse(data.containsKey("extra"));
    }

    @Test
    public void parseFallsBackToTitleTagAndHostWhenOgTagsAreMissing() {
        LinkPreviewFetcher.LinkPreview preview = LinkPreviewFetcher.parse(
                "<title>  Hello\n  World </title>", "https://example.com/story");
        assertEquals("Hello World", preview.getTitle());
        assertEquals("example.com", preview.getSiteName());
        assertNull(preview.getImageUrl());
    }

    @Test
    public void parseRejectsMissingTitleAndUnsafeImage() {
        assertNull(LinkPreviewFetcher.parse("<meta property='og:site_name' content='Example'>",
                "https://example.com"));
        LinkPreviewFetcher.LinkPreview preview = LinkPreviewFetcher.parse(
                "<title>T</title><meta property='og:image' content='http://tracker.example/i.png'>",
                "https://example.com");
        assertTrue(preview.getImageUrl() == null);
    }
}
