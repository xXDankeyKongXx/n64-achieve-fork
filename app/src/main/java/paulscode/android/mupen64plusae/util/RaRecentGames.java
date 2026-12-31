package paulscode.android.mupen64plusae.util;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import paulscode.android.mupen64plusae.jni.RaHttp;

/**
 * Loads the last games of many players, one player at a time so RetroAchievements isn't flooded.
 * Ask for a player when their row comes into view and cancel when it leaves.
 */
public final class RaRecentGames {
    private static final long FIRST_WAIT_MS = 2_000;
    private static final long LONGEST_WAIT_MS = 60_000;
    private static final int MAX_WAITS = 5;

    public interface Source {
        List<RaPlayers.Game> load(String user) throws IOException;
    }

    /** Called on the loading thread */
    public interface Listener {
        void loaded(String user);

        void badKey();
    }

    interface Sleeper {
        void sleep(long ms) throws InterruptedException;
    }

    private final Source mSource;
    private final Listener mListener;
    private final Sleeper mSleeper;
    private final Deque<String> mWanted = new ArrayDeque<>();
    private final Map<String, List<RaPlayers.Game>> mGames = new HashMap<>();
    private final Set<String> mFailed = new HashSet<>();
    private Thread mThread;
    private boolean mStopped;

    public RaRecentGames(Source source, Listener listener) {
        this(source, listener, Thread::sleep);
    }

    RaRecentGames(Source source, Listener listener, Sleeper sleeper) {
        mSource = source;
        mListener = listener;
        mSleeper = sleeper;
    }

    /** @return The player's games, or null if they aren't loaded */
    public synchronized List<RaPlayers.Game> get(String user) {
        return mGames.get(user);
    }

    public synchronized void want(String user) {
        if (mStopped || mGames.containsKey(user) || mFailed.contains(user) || mWanted.contains(user)) return;
        mWanted.add(user);
        if (mThread == null) {
            mThread = new Thread(this::run, "RA-RecentGames");
            mThread.start();
        }
    }

    public synchronized void cancel(String user) {
        mWanted.remove(user);
    }

    public synchronized void stop() {
        mStopped = true;
        mWanted.clear();
        if (mThread != null) mThread.interrupt();
    }

    private synchronized String next() {
        String user = mWanted.poll();
        if (user == null) mThread = null;
        return user;
    }

    private void run() {
        int waits = 0;
        for (String user; (user = next()) != null; ) {
            try {
                List<RaPlayers.Game> games = Collections.unmodifiableList(mSource.load(user));
                waits = 0;
                synchronized (this) {
                    if (mStopped) continue;
                    mGames.put(user, games);
                }
                mListener.loaded(user);
            } catch (RaHttp.Refused e) {
                if (e.badKey()) {
                    stop();
                    mListener.badKey();
                } else if (e.tooMany() && waits < MAX_WAITS) {
                    synchronized (this) {
                        if (mStopped) continue;
                        mWanted.addFirst(user);
                    }
                    long wait = e.waitSeconds > 0 ? e.waitSeconds * 1000L : FIRST_WAIT_MS << waits;
                    waits++;
                    try {
                        mSleeper.sleep(Math.min(wait, LONGEST_WAIT_MS));
                    } catch (InterruptedException stopped) {
                        // stop() emptied the list, so the loop ends
                    }
                } else if (e.tooMany()) {
                    stop();
                } else {
                    failed(user);
                }
            } catch (IOException | RuntimeException e) {
                failed(user);
            }
        }
    }

    private synchronized void failed(String user) {
        mFailed.add(user);
    }
}
