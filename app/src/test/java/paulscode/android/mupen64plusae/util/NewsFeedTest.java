package paulscode.android.mupen64plusae.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.List;

public class NewsFeedTest {
    // Same shape as RetroAchievements' rss-news.xml.php produces
    private static final String FEED = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<rss version=\"2.0\"><channel xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
            + "<title>RetroAchievements.org news feed</title><link>https://retroachievements.org</link>"
            + "<item><title><![CDATA[Weekly Topic: Tom &amp; Jerry]]></title>"
            + "<link><![CDATA[https://retroachievements.org/viewtopic.php?t=1&c=2]]></link>"
            + "<description><![CDATA[\r\n\r\nFirst   line\r\n\r\n\r\nPokémon]]></description>"
            + "<pubDate>Sun, 27 Dec 2026 10:00:00 +0000</pubDate>"
            + "<guid isPermaLink=\"false\">retroachievements:news:2</guid></item>"
            + "<item><title><![CDATA[Older]]></title><link>https://retroachievements.org</link>"
            + "<description><![CDATA[]]></description><pubDate>nonsense</pubDate></item>"
            + "</channel></rss>";

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void readsStoriesInOrder() throws IOException {
        List<NewsFeed.Story> stories = NewsFeed.parse(FEED);
        assertEquals(2, stories.size());
        NewsFeed.Story first = stories.get(0);
        assertEquals("Weekly Topic: Tom & Jerry", first.title);
        assertEquals("https://retroachievements.org/viewtopic.php?t=1&c=2", first.link);
        assertEquals("First line\nPokémon", first.summary);
        assertEquals(Instant.parse("2026-12-27T10:00:00Z"), first.published);
    }

    @Test
    public void aBadDateDoesNotHideTheStory() throws IOException {
        NewsFeed.Story older = NewsFeed.parse(FEED).get(1);
        assertEquals("Older", older.title);
        assertNull(older.published);
    }

    @Test
    public void aStoryThatOnlyLinksToTheHomePageHasNoPage() throws IOException {
        assertNull(NewsFeed.parse(FEED).get(1).link);
        assertNull(NewsFeed.parse(FEED.replace("https://retroachievements.org</link><description>",
                "https://retroachievements.org/</link><description>")).get(1).link);
    }

    @Test
    public void linksOnlyEverOpenRetroAchievements() throws IOException {
        for (String bad : new String[] {"https://retroachievements.org.evil.com/x", "javascript:alert(1)",
                "intent://x", "http://example.com", ""}) {
            String feed = "<rss><channel><item><title>T</title><link><![CDATA[" + bad
                    + "]]></link></item></channel></rss>";
            assertNull(NewsFeed.parse(feed).get(0).link);
        }
    }

    @Test
    public void errorPagesAndUnsafeXmlAreRefused() {
        for (String bad : new String[] {"", "<html><body>Down for maintenance</body></html>", "<rss><channel>",
                "<!DOCTYPE rss [<!ENTITY a \"b\">]><rss><channel><item><title>&a;</title></item></channel></rss>"}) {
            assertThrows(IOException.class, () -> NewsFeed.parse(bad));
        }
    }

    @Test
    public void keepsTheLastNewsForOfflineUse() throws IOException {
        File file = new File(folder.getRoot(), "news/feed.xml");
        assertTrue(NewsFeed.cached(file).isEmpty());
        assertEquals(2, NewsFeed.refresh(file, () -> FEED).size());
        assertEquals("Older", NewsFeed.cached(file).get(1).title);
    }

    @Test
    public void aFailedRefreshKeepsTheLastNews() throws IOException {
        File file = new File(folder.getRoot(), "feed.xml");
        NewsFeed.refresh(file, () -> FEED);
        assertThrows(IOException.class, () -> NewsFeed.refresh(file, () -> "<html>"));
        assertThrows(IOException.class, () -> NewsFeed.refresh(file, () -> { throw new IOException("offline"); }));
        assertEquals(2, NewsFeed.cached(file).size());
        assertFalse(NewsFeed.cached(file).isEmpty());
    }
}
