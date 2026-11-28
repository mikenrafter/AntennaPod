package de.danoeh.antennapod.storage.importexport;

import android.util.Log;
import android.util.Xml;

import org.xmlpull.v1.XmlSerializer;

import java.io.IOException;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;

/** Writes OPML documents. */
public class OpmlWriter {

    private static final String TAG = "OpmlWriter";
    private static final String ENCODING = "UTF-8";
    private static final String OPML_VERSION = "2.0";
    private static final Pattern INVALID_XML_CHARACTERS = Pattern.compile(
            "[^\\x{9}\\x{a}\\x{d}\\x{20}-\\x{d7ff}\\x{e000}-\\x{fffd}\\x{10000}-\\x{10ffff}]");
    private static final String OPML_TITLE = "AntennaPod Subscriptions";

    /**
     * Takes a list of feeds and a writer and writes those into an OPML
     * document.
     */
    public static void writeDocument(List<Feed> feeds, Writer writer)
            throws IllegalArgumentException, IllegalStateException, IOException {
        Log.d(TAG, "Starting to write document");
        XmlSerializer xs = startDocument(OPML_TITLE, writer);
        for (Feed feed : feeds) {
            if (feed.getState() != Feed.STATE_SUBSCRIBED) {
                continue;
            }
            xs.startTag(null, OpmlSymbols.OUTLINE);
            xs.attribute(null, OpmlSymbols.TEXT, feed.getTitle());
            xs.attribute(null, OpmlSymbols.TITLE, feed.getTitle());
            if (feed.getType() != null) {
                xs.attribute(null, OpmlSymbols.TYPE, feed.getType());
            }
            xs.attribute(null, OpmlSymbols.XMLURL, feed.getDownloadUrl());
            if (feed.getLink() != null) {
                xs.attribute(null, OpmlSymbols.HTMLURL, feed.getLink());
            }
            xs.endTag(null, OpmlSymbols.OUTLINE);
        }
        endDocument(xs);
        Log.d(TAG, "Finished writing document");
    }

    public static void writePlaylist(String name, List<FeedItem> episodes, Writer writer) throws IOException {
        XmlSerializer xs = startDocument(xmlText(name), writer);
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        for (FeedItem episode : episodes) {
            xs.startTag(null, OpmlSymbols.OUTLINE);
            xs.attribute(null, OpmlSymbols.TYPE, "episode");
            writeAttribute(xs, OpmlSymbols.TEXT, episode.getTitle());
            Feed feed = episode.getFeed();
            if (feed != null) {
                writeAttribute(xs, "feedTitle", feed.getTitle());
                writeAttribute(xs, OpmlSymbols.XMLURL, feed.getDownloadUrl());
            }
            writeAttribute(xs, "guid", episode.getItemIdentifier());
            FeedMedia media = episode.getMedia();
            if (media != null) {
                writeAttribute(xs, "enclosureUrl", media.getDownloadUrl());
                if (media.getDuration() > 0) {
                    xs.attribute(null, "duration", Integer.toString(media.getDuration() / 1000));
                }
            }
            Date published = episode.getPubDate();
            if (published != null && published.getTime() != 0) {
                xs.attribute(null, "pubDate", format.format(published));
            }
            writeAttribute(xs, "episodeUrl", episode.getLink());
            xs.endTag(null, OpmlSymbols.OUTLINE);
        }
        endDocument(xs);
    }

    private static void writeAttribute(XmlSerializer xs, String key, String value) throws IOException {
        if (value != null) {
            String text = xmlText(value);
            if (!text.isEmpty()) {
                xs.attribute(null, key, text);
            }
        }
    }

    private static String xmlText(String text) {
        return INVALID_XML_CHARACTERS.matcher(text).replaceAll("");
    }

    private static XmlSerializer startDocument(String title, Writer writer) throws IOException {
        XmlSerializer xs = Xml.newSerializer();
        xs.setFeature(OpmlSymbols.XML_FEATURE_INDENT_OUTPUT, true);
        xs.setOutput(writer);

        xs.startDocument(ENCODING, false);
        xs.startTag(null, OpmlSymbols.OPML);
        xs.attribute(null, OpmlSymbols.VERSION, OPML_VERSION);

        xs.startTag(null, OpmlSymbols.HEAD);
        xs.startTag(null, OpmlSymbols.TITLE);
        xs.text(title);
        xs.endTag(null, OpmlSymbols.TITLE);
        xs.startTag(null, OpmlSymbols.DATE_CREATED);
        xs.text(formatRfc822Date(new Date()));
        xs.endTag(null, OpmlSymbols.DATE_CREATED);
        xs.endTag(null, OpmlSymbols.HEAD);

        xs.startTag(null, OpmlSymbols.BODY);
        return xs;
    }

    private static void endDocument(XmlSerializer xs) throws IOException {
        xs.endTag(null, OpmlSymbols.BODY);
        xs.endTag(null, OpmlSymbols.OPML);
        xs.endDocument();
    }

    private static String formatRfc822Date(Date date) {
        SimpleDateFormat format = new SimpleDateFormat("dd MMM yy HH:mm:ss Z", Locale.US);
        return format.format(date);
    }
}
