package paulscode.android.mupen64plusae.util;

import org.apache.commons.text.StringEscapeUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

/** The public news from RetroAchievements. The last news is kept for offline use. */
public final class NewsFeed {
    public static final String URL = "https://retroachievements.org/rss-news";
    private static final String SITE = "https://retroachievements.org/";

    public interface Fetcher {
        String fetch() throws IOException;
    }

    public static final class Story {
        public final String title;
        public final String summary;
        public final String link; // Null if the story has no page of its own
        public final Instant published; // Null if unknown

        private Story(String title, String summary, String link, Instant published) {
            this.title = title;
            this.summary = summary;
            this.link = link;
            this.published = published;
        }
    }

    private NewsFeed() {}

    /** @return The last news, or an empty list if there is none */
    public static List<Story> cached(File file) {
        try {
            return parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return Collections.emptyList();
        }
    }

    /** Gets the news and keeps it. If this fails, the last news stays as it was. */
    public static List<Story> refresh(File file, Fetcher fetcher) throws IOException {
        String xml = fetcher.fetch();
        List<Story> stories = parse(xml);
        Files.createDirectories(file.getParentFile().toPath());
        Files.write(file.toPath(), xml.getBytes(StandardCharsets.UTF_8));
        return stories;
    }

    static List<Story> parse(String xml) throws IOException {
        // The feed has no document type. Refusing one rules out entity attacks on every parser.
        if (xml.contains("<!DOCTYPE")) throw new IOException("Not a news feed");
        Document document;
        try {
            DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
            builder.setErrorHandler(null);
            document = builder.parse(new InputSource(new StringReader(xml)));
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("Not a news feed", e);
        }
        if (!"rss".equals(document.getDocumentElement().getTagName())) {
            throw new IOException("Not a news feed");
        }

        List<Story> stories = new ArrayList<>();
        NodeList items = document.getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            String title = text(item, "title");
            if (title.isEmpty()) continue;
            String link = text(item, "link");
            stories.add(new Story(title, text(item, "description"),
                    link.startsWith(SITE) && !link.equals(SITE) ? link : null, date(text(item, "pubDate"))));
        }
        return stories;
    }

    private static String text(Element item, String tag) {
        NodeList found = item.getElementsByTagName(tag);
        if (found.getLength() == 0) return "";
        return StringEscapeUtils.unescapeHtml4(found.item(0).getTextContent())
                .replaceAll("[ \\t\\u00a0]+", " ").replaceAll(" ?\\R\\s*", "\n").trim();
    }

    private static Instant date(String text) {
        try {
            return Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(text));
        } catch (DateTimeException e) {
            return null;
        }
    }
}
