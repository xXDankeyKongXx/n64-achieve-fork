package paulscode.android.mupen64plusae;

import android.app.Activity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import paulscode.android.mupen64plusae.jni.RaHttp;
import paulscode.android.mupen64plusae.util.RaPlayers;

/**
 * The player's picture on the news page. The first tap shows their last games, the second opens
 * their page on RetroAchievements.
 */
final class ProfilePanel {
    private static final int WIDE_DP = 600;

    private final Activity mActivity;
    private final ImageButton mPicture;
    private final View mPanel;
    private final TextView mName;
    private final TextView mStatus;
    private final TextView mButton;
    private final RaGamesView mGames;
    private RaAccount mAccount;
    private RaPlayers.Player mPlayer; // Null until loaded
    private boolean mLoadingPlayer;

    ProfilePanel(Activity activity) {
        mActivity = activity;
        mPicture = activity.findViewById(R.id.newsProfile);
        mPanel = activity.findViewById(R.id.profilePanel);
        mName = activity.findViewById(R.id.profileName);
        mStatus = activity.findViewById(R.id.profileStatus);
        mButton = activity.findViewById(R.id.profileButton);
        mGames = activity.findViewById(R.id.profileGames);
        mPicture.setOnClickListener(view -> tap());
    }

    /** Call when the screen shows, as the player may have signed in or out since */
    void refresh() {
        RaAccount account = RaAccount.load(mActivity);
        if (!account.sameAs(mAccount)) {
            mAccount = account;
            mPlayer = null;
            mLoadingPlayer = false;
            setOpen(false);
            RaImages.show(mPicture, "", R.drawable.ic_person);
        }
        if (mPlayer == null) loadPlayer();
    }

    private void tap() {
        if (mPanel.getVisibility() != View.VISIBLE) {
            setOpen(true);
            showName();
            if (mPlayer == null) loadPlayer();
            loadGames();
        } else {
            // Closed again, so the next tap shows the games
            setOpen(false);
            if (mAccount.players.signedIn()) {
                ActivityHelper.launchUri(mActivity, RaPlayers.userPage(mAccount.user));
            }
        }
    }

    private void setOpen(boolean open) {
        mPanel.setVisibility(open ? View.VISIBLE : View.GONE);
        mPicture.setContentDescription(mActivity.getString(
                open && mAccount.players.signedIn() ? R.string.profile_page : R.string.profile_show));
    }

    private void showName() {
        mName.setVisibility(mAccount.players.signedIn() ? View.VISIBLE : View.GONE);
        mName.setText(mPlayer == null ? mAccount.user
                : mPlayer.name + " · " + PlayersActivity.points(mActivity, mPlayer.points));
    }

    private void loadPlayer() {
        final RaAccount account = mAccount;
        if (mLoadingPlayer || !account.players.signedIn()) return;
        mLoadingPlayer = true;
        new Thread(() -> {
            RaPlayers.Player player = null;
            try {
                player = account.players.me();
            } catch (IOException | RuntimeException e) {
                // The plain icon stays, and the next visit tries again
            }
            final RaPlayers.Player loaded = player;
            mActivity.runOnUiThread(() -> {
                if (account != mAccount || mActivity.isDestroyed()) return;
                mLoadingPlayer = false;
                if (loaded == null) return;
                mPlayer = loaded;
                showName();
                RaImages.show(mPicture, loaded.picture, R.drawable.ic_person);
            });
        }, "RA-Profile").start();
    }

    private void loadGames() {
        final RaAccount account = mAccount;
        if (!account.players.signedIn()) {
            show(R.string.ra_signInNeeded, R.string.ra_signIn, Collections.emptyList());
            return;
        }
        if (!account.players.hasKey()) {
            show(R.string.profile_addKey, R.string.ra_addKey, Collections.emptyList());
            return;
        }
        show(R.string.ra_loading, 0, Collections.emptyList());
        new Thread(() -> {
            List<RaPlayers.Game> games = Collections.emptyList();
            int message = R.string.ra_failed;
            int button = 0;
            try {
                games = account.players.recentGames(account.user);
                message = games.isEmpty() ? R.string.profile_noGames : 0;
            } catch (RaHttp.Refused e) {
                if (e.badKey()) {
                    message = R.string.ra_badKey;
                    button = R.string.ra_changeKey;
                }
            } catch (IOException | RuntimeException e) {
                // Says it couldn't be reached
            }
            final List<RaPlayers.Game> loaded = games;
            final int status = message;
            final int action = button;
            mActivity.runOnUiThread(() -> {
                if (account == mAccount && !mActivity.isDestroyed()) show(status, action, loaded);
            });
        }, "RA-Games").start();
    }

    private void show(int message, int button, List<RaPlayers.Game> games) {
        mStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) mStatus.setText(message);
        mButton.setVisibility(button == 0 ? View.GONE : View.VISIBLE);
        if (button != 0) mButton.setText(button);
        mButton.setOnClickListener(view -> ActivityHelper.startRetroAchievementsPrefsActivity(mActivity));
        boolean wide = mActivity.getResources().getConfiguration().screenWidthDp >= WIDE_DP;
        mGames.show(games, wide ? 5 : 3, true);
    }
}
