package paulscode.android.mupen64plusae.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import paulscode.android.mupen64plusae.jni.RaHttp;

public class RaRecentGamesTest {
    private static final List<RaPlayers.Game> GAMES =
            Collections.singletonList(new RaPlayers.Game(1, "Star Game", ""));
    private final List<String> asked = new CopyOnWriteArrayList<>();
    private final List<Long> waits = new CopyOnWriteArrayList<>();
    private final BlockingQueue<String> events = new LinkedBlockingQueue<>();

    private RaRecentGames create(RaRecentGames.Source source) {
        return new RaRecentGames(user -> {
            asked.add(user);
            return source.load(user);
        }, new RaRecentGames.Listener() {
            @Override public void loaded(String user) {
                events.add(user);
            }

            @Override public void badKey() {
                events.add("bad key");
            }
        }, waits::add);
    }

    private String event() throws InterruptedException {
        return events.poll(10, TimeUnit.SECONDS);
    }

    @Test
    public void loadsEachPlayerOnce() throws Exception {
        RaRecentGames recent = create(user -> GAMES);
        recent.want("Ann");
        assertEquals("Ann", event());
        assertEquals(GAMES, recent.get("Ann"));
        recent.want("Ann");
        recent.want("Bo");
        assertEquals("Bo", event());
        assertEquals(Arrays.asList("Ann", "Bo"), asked);
    }

    @Test
    public void aPlayerWhoLeftTheScreenIsSkipped() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        RaRecentGames recent = create(user -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                throw new IOException(e);
            }
            return GAMES;
        });
        recent.want("Ann");
        recent.want("Bo");
        recent.want("Cy");
        recent.cancel("Bo");
        release.countDown();
        assertEquals("Ann", event());
        assertEquals("Cy", event());
        assertNull(recent.get("Bo"));
    }

    @Test
    public void waitsLongerEachTimeItIsToldToSlowDown() throws Exception {
        int[] refusals = {0, 0, 7};
        RaRecentGames recent = create(user -> {
            if (asked.size() <= refusals.length) throw new RaHttp.Refused(429, refusals[asked.size() - 1]);
            return GAMES;
        });
        recent.want("Ann");
        assertEquals("Ann", event());
        assertEquals(Arrays.asList(2_000L, 4_000L, 7_000L), waits);
    }

    @Test
    public void aBadKeyStopsEverything() throws Exception {
        RaRecentGames recent = create(user -> { throw new RaHttp.Refused(401, 0); });
        recent.want("Ann");
        assertEquals("bad key", event());
        recent.want("Bo");
        assertNull(events.poll(200, TimeUnit.MILLISECONDS));
        assertEquals(Collections.singletonList("Ann"), asked);
    }

    @Test
    public void oneFailureDoesNotStopTheOthers() throws Exception {
        RaRecentGames recent = create(user -> {
            if (user.equals("Ann")) throw new IOException("offline");
            return GAMES;
        });
        recent.want("Ann");
        recent.want("Bo");
        assertEquals("Bo", event());
        assertNull(recent.get("Ann"));
        assertTrue(waits.isEmpty());
    }
}
