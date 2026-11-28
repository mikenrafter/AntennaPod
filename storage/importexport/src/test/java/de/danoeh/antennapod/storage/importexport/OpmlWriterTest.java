package de.danoeh.antennapod.storage.importexport;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Date;
import java.util.TimeZone;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

@RunWith(RobolectricTestRunner.class)
public class OpmlWriterTest {

    private Feed createFeed(String title, String downloadUrl, String link, String type) {
        return new Feed(0, null, title, link, null, null, null, null, type, null, null, null, downloadUrl, 0);
    }

    @Test
    public void testWriteSimple() throws Exception {
        Feed feed1 = createFeed("Feed One", "https://example.com/feed1.xml", "https://example.com/1", "rss");
        Feed feed2 = createFeed("Feed Two", "https://example.com/feed2.xml", "https://example.com/2", null);
        StringWriter writer = new StringWriter();
        OpmlWriter.writeDocument(Arrays.asList(feed1, feed2), writer);

        List<OpmlElement> elements = new OpmlReader().readDocument(new StringReader(writer.toString()));
        assertEquals(2, elements.size());
        assertEquals("Feed One", elements.get(0).getText());
        assertEquals("https://example.com/feed1.xml", elements.get(0).getXmlUrl());
        assertEquals("https://example.com/1", elements.get(0).getHtmlUrl());
        assertEquals("rss", elements.get(0).getType());
        assertEquals("Feed Two", elements.get(1).getText());
        assertEquals("https://example.com/feed2.xml", elements.get(1).getXmlUrl());
    }

    @Test
    public void testOnlySubscribedFeedsExported() throws Exception {
        Feed subscribed = createFeed("Subscribed", "https://example.com/sub.xml", null, null);
        Feed notSubscribed = createFeed("Not Subscribed", "https://example.com/unsub.xml", null, null);
        notSubscribed.setState(Feed.STATE_NOT_SUBSCRIBED);
        Feed archived = createFeed("Archived", "https://example.com/archived.xml", null, null);
        archived.setState(Feed.STATE_ARCHIVED);
        StringWriter writer = new StringWriter();
        OpmlWriter.writeDocument(Arrays.asList(subscribed, notSubscribed, archived), writer);

        List<OpmlElement> elements = new OpmlReader().readDocument(new StringReader(writer.toString()));
        assertEquals(1, elements.size());
        assertEquals("Subscribed", elements.get(0).getText());
    }

    @Test
    public void testEmptyFeedList() throws Exception {
        StringWriter writer = new StringWriter();
        OpmlWriter.writeDocument(Collections.emptyList(), writer);

        List<OpmlElement> elements = new OpmlReader().readDocument(new StringReader(writer.toString()));
        assertEquals(0, elements.size());
    }

    @Test
    public void testPlaylistExportPreservesOrderAndWritesExactEpisodeAttributes() throws Exception {
        Feed feed = createFeed("Feed <B & A>", "https://example.com/feed?a=1&b=2", null, "rss");
        FeedItem full = new FeedItem(100, "How we test \"XML\" & Unicode 🎙", "id<&2",
                "https://example.com/episode?tab=main&lang=en", new Date(1795564800001L), FeedItem.PLAYED, feed);
        FeedMedia media = new FeedMedia(full, "https://example.com/episode.mp3?file=1&ext=mp3", 1000, "audio/mpeg");
        media.setDuration(4324999);
        full.setMedia(media);
        FeedItem sparse = new FeedItem(5, "No metadata" + (char) 1, "", null, new Date(0), FeedItem.UNPLAYED, null);

        StringWriter writer = new StringWriter();
        TimeZone originalZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Denver"));
            OpmlWriter.writePlaylist("A & B <C>", Arrays.asList(full, sparse), writer);
        } finally {
            TimeZone.setDefault(originalZone);
        }

        Document xml = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new InputSource(new StringReader(writer.toString())));
        assertEquals("opml", xml.getDocumentElement().getTagName());
        assertEquals("2.0", xml.getDocumentElement().getAttribute("version"));
        assertEquals("A & B <C>", xml.getElementsByTagName("title").item(0).getTextContent());
        NodeList outlines = xml.getElementsByTagName("outline");
        assertEquals(2, outlines.getLength());

        Element first = (Element) outlines.item(0);
        assertEquals("body", first.getParentNode().getNodeName());
        assertEquals(9, first.getAttributes().getLength());
        assertEquals("episode", first.getAttribute("type"));
        assertEquals("How we test \"XML\" & Unicode 🎙", first.getAttribute("text"));
        assertEquals("Feed <B & A>", first.getAttribute("feedTitle"));
        assertEquals("https://example.com/feed?a=1&b=2", first.getAttribute("xmlUrl"));
        assertEquals("id<&2", first.getAttribute("guid"));
        assertEquals("https://example.com/episode.mp3?file=1&ext=mp3", first.getAttribute("enclosureUrl"));
        assertEquals("2026-11-25", first.getAttribute("pubDate"));
        assertEquals("4324", first.getAttribute("duration"));
        assertEquals("https://example.com/episode?tab=main&lang=en", first.getAttribute("episodeUrl"));

        Element second = (Element) outlines.item(1);
        assertEquals(2, second.getAttributes().getLength());
        assertEquals("episode", second.getAttribute("type"));
        assertEquals("No metadata", second.getAttribute("text"));
        assertFalse(second.hasAttribute("guid"));
    }
}
