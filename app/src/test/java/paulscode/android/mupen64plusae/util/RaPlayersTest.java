package paulscode.android.mupen64plusae.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class RaPlayersTest {
    private final List<String> sent = new ArrayList<>();
    private String reply = "";

    private RaPlayers players(String key) {
        return new RaPlayers(new RaPlayers.Http() {
            @Override public String get(String url) {
                sent.add(url);
                return reply;
            }

            @Override public String post(String form) {
                sent.add(form);
                return reply;
            }
        }, "My Name", "tok&en", key);
    }

    @Test
    public void readsTheSignedInPlayer() throws Exception {
        reply = "{\"Success\":true,\"User\":\"NewName\",\"AvatarUrl\":\"https://media.retroachievements.org/UserPic/Old.png\","
                + "\"AvatarUpdatedAt\":7,\"Score\":1234}";
        RaPlayers.Player me = players("").me();
        assertEquals("r=login2&u=My+Name&t=tok%26en", sent.get(0));
        assertEquals("NewName", me.name);
        assertEquals("https://media.retroachievements.org/UserPic/Old.png?v=7", me.picture);
        assertEquals(1234, me.points);
        assertEquals("https://retroachievements.org/user/NewName", me.page());
    }

    @Test
    public void readsFriendsWithTheirLatestGame() throws Exception {
        reply = "{\"Success\":true,\"Friends\":[{\"Friend\":\"Ann\",\"AvatarUrl\":\"https://x/a.png\",\"RAPoints\":50,"
                + "\"LastSeen\":\"Racing in Wario Stadium\",\"LastGameId\":3,\"LastGameTitle\":\"Kart\",\"LastGameIconUrl\":\"https://x/k.png\"},"
                + "{\"Friend\":\"Bo\",\"AvatarUrl\":\"https://x/b.png\",\"RAPoints\":9,\"LastSeen\":\"Unknown\",\"LastGameId\":null,"
                + "\"LastGameTitle\":null,\"LastGameIconUrl\":null}]}";
        List<RaPlayers.Player> friends = players("").friends();
        assertEquals("r=getfriendlist&u=My+Name&t=tok%26en", sent.get(0));
        assertEquals("Ann", friends.get(0).name);
        assertEquals(50, friends.get(0).points);
        assertEquals("Racing in Wario Stadium", friends.get(0).activity);
        assertEquals("Kart", friends.get(0).games.get(0).title);
        assertEquals("https://retroachievements.org/game/3", friends.get(0).games.get(0).page());
        assertEquals("", friends.get(1).activity);
        assertTrue(friends.get(1).games.isEmpty());
    }

    @Test
    public void readsTheLastFiveGames() throws Exception {
        reply = "[{\"GameID\":10,\"Title\":\"Star Game\",\"ImageIcon\":\"/Images/1.png\"}]";
        List<RaPlayers.Game> games = players("key").recentGames("A b");
        assertEquals("https://retroachievements.org/API/API_GetUserRecentlyPlayedGames.php?y=key&u=A+b&c=5", sent.get(0));
        assertEquals("Star Game", games.get(0).title);
        assertEquals("https://media.retroachievements.org/Images/1.png", games.get(0).picture);
    }

    @Test
    public void readsTheTopPlayersAndMyRank() throws Exception {
        reply = "[{\"1\":\"Best\",\"2\":900,\"3\":1000,\"4\":\"ULID\"},{\"1\":\"Next\",\"2\":\"800\",\"3\":1,\"4\":\"X\"}]";
        List<RaPlayers.Player> top = players("key").top();
        assertEquals("Best", top.get(0).name);
        assertEquals(800, top.get(1).points);
        assertEquals("https://media.retroachievements.org/UserPic/Best.png", top.get(0).picture);
        reply = "{\"Score\":5,\"SoftcoreScore\":0,\"Rank\":77,\"TotalRanked\":1000}";
        assertEquals(Integer.valueOf(77), players("key").rank());
        reply = "{\"Score\":0,\"SoftcoreScore\":0,\"Rank\":null,\"TotalRanked\":1000}";
        assertNull(players("key").rank());
    }

    @Test
    public void aRefusalIsAnError() throws Exception {
        reply = "{\"Success\":false,\"Error\":\"Invalid user/token combination.\"}";
        for (int i = 0; i < 2; i++) {
            try {
                if (i == 0) players("").friends(); else players("").me();
                fail();
            } catch (IOException expected) {
                // Not an empty friends list
            }
        }
    }

    @Test
    public void knowsWhetherAKeyWasAdded() {
        assertFalse(players(" ").hasKey());
        assertTrue(players("key").hasKey());
    }
}
