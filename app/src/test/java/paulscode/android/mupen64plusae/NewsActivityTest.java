package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.IOException;

import paulscode.android.mupen64plusae.util.NewsFeed;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-night-xxhdpi")
public class NewsActivityTest {
    private static final String PAGE = "https://retroachievements.org/forums/topic/1";

    private static String story(String title, String link, String text) {
        return "<item><title><![CDATA[" + title + "]]></title><link><![CDATA[" + link + "]]></link><description><![CDATA["
                + text + "]]></description><pubDate>Tue, 29 Dec 2026 18:12:39 +0000</pubDate></item>";
    }

    // The first two share a link, which happens in the real feed
    private static final String FEED = "<rss><channel>"
            + story("Bounty Hunters Board 6", PAGE, "The sixth board has arrived! Take on new challenges.")
            + story("Bounty Hunters Board 5", PAGE, "The fifth board has arrived!")
            + story("Site update without its own page", "https://retroachievements.org", "Hidden text")
            + "</channel></rss>";

    private NewsActivity open(NewsFeed.Fetcher fetcher) throws InterruptedException {
        NewsActivity.sFetcher = fetcher;
        NewsActivity activity = Robolectric.buildActivity(NewsActivity.class).setup().get();
        // The news loads on its own thread
        TextView status = activity.findViewById(R.id.newsStatus);
        String loading = activity.getString(R.string.news_loading);
        for (int i = 0; i < 500; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (status.getVisibility() == View.GONE || !loading.contentEquals(status.getText())) break;
            Thread.sleep(10);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        return activity;
    }

    private static View row(NewsActivity activity, int position) {
        RecyclerView list = activity.findViewById(R.id.newsList);
        return list.findViewHolderForAdapterPosition(position).itemView;
    }

    private static boolean isOpen(View row) {
        return row.findViewById(R.id.newsDetails).getVisibility() == View.VISIBLE;
    }

    @Test
    public void tappingAHeadlineOpensAndClosesOnlyThatStory() throws Exception {
        NewsActivity activity = open(() -> FEED);
        assertFalse(isOpen(row(activity, 0)));
        Screenshots.save(activity, "news");
        row(activity, 0).performClick();
        assertTrue(isOpen(row(activity, 0)));
        activity.<RecyclerView>findViewById(R.id.newsList).getAdapter().notifyDataSetChanged();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(isOpen(row(activity, 0)));
        assertFalse(isOpen(row(activity, 1)));
        Screenshots.save(activity, "news-story-open");
        row(activity, 0).performClick();
        assertFalse(isOpen(row(activity, 0)));
    }

    @Test
    public void aStoryWithoutAPageIsOnlyAHeadline() throws Exception {
        View row = row(open(() -> FEED), 2);
        assertFalse(row.isClickable());
        row.performClick();
        assertFalse(isOpen(row));
    }

    @Test
    public void readOnTheWebsiteOpensTheStorysPage() throws Exception {
        NewsActivity activity = open(() -> FEED);
        row(activity, 0).performClick();
        row(activity, 0).findViewById(R.id.newsReadMore).performClick();
        Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();
        assertEquals(PAGE, intent.getDataString());
    }

    @Test
    public void theGamePakGoesToTheLibraryBehindIt() throws Exception {
        NewsActivity activity = open(() -> FEED);
        activity.findViewById(R.id.newsGames).performClick();
        assertTrue(activity.isFinishing());
        assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
    }

    @Test
    public void offlineShowsTheLastNewsAndTryAgain() throws Exception {
        open(() -> FEED);
        NewsActivity activity = open(() -> { throw new IOException("offline"); });
        assertEquals("Bounty Hunters Board 6",
                ((TextView) row(activity, 0).findViewById(R.id.newsTitle)).getText().toString());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.newsRetry).getVisibility());
        Screenshots.save(activity, "news-offline");
    }
}
