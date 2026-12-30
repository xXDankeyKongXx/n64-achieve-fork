package paulscode.android.mupen64plusae;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import paulscode.android.mupen64plusae.util.LocaleContextWrapper;
import paulscode.android.mupen64plusae.util.RaPlayers;
import paulscode.android.mupen64plusae.util.RaRecentGames;

/** A list of RetroAchievements players. Loads again when the sign-in or Web API key changes. */
abstract class PlayersActivity extends AppCompatActivity {
    /** A heading, or a player if there is one */
    static final class Row {
        final String heading;
        final RaPlayers.Player player;
        final int place; // 0 to leave out
        final boolean me;

        Row(String heading) {
            this(heading, null, 0, false);
        }

        Row(RaPlayers.Player player, int place, boolean me) {
            this(null, player, place, me);
        }

        private Row(String heading, RaPlayers.Player player, int place, boolean me) {
            this.heading = heading;
            this.player = player;
            this.place = place;
            this.me = me;
        }
    }

    static final class Page {
        final List<Row> rows = new ArrayList<>();
        boolean failed;
        boolean badKey;
    }

    private final PlayersAdapter mAdapter = new PlayersAdapter();
    private RaAccount mAccount;
    private RaRecentGames mRecentGames; // Null without a key
    private int mLoad; // Replies to an older load are ignored
    private TextView mStatus;
    private View mRetry;

    @StringRes abstract int title();

    /** What a Web API key would add here */
    @StringRes abstract int addKeyMessage();

    @StringRes abstract int emptyMessage();

    abstract boolean showsGames();

    /** Called on a background thread */
    abstract Page load(RaAccount account);

    @Override
    protected void attachBaseContext(Context newBase) {
        if (TextUtils.isEmpty(LocaleContextWrapper.getLocalCode())) {
            super.attachBaseContext(newBase);
        } else {
            super.attachBaseContext(LocaleContextWrapper.wrap(newBase, LocaleContextWrapper.getLocalCode()));
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.ra_players_activity);
        this.<TextView>findViewById(R.id.raTitle).setText(title());
        mStatus = findViewById(R.id.raStatus);
        mRetry = findViewById(R.id.raRetry);
        mRetry.setOnClickListener(view -> reload());
        RecyclerView list = findViewById(R.id.raPlayers);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(mAdapter);
    }

    @Override
    protected void onStart() {
        super.onStart();
        RaAccount account = RaAccount.load(this);
        if (account.sameAs(mAccount)) return;
        mAccount = account;
        reload();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mLoad++;
        if (mRecentGames != null) mRecentGames.stop();
    }

    private void reload() {
        final int load = ++mLoad;
        final RaAccount account = mAccount;
        if (mRecentGames != null) mRecentGames.stop();
        mRecentGames = null;
        mAdapter.show(Collections.emptyList());
        if (!account.players.signedIn()) {
            showHint(R.string.ra_signInNeeded, R.string.ra_signIn);
            showStatus(0, false);
            return;
        }
        if (account.players.hasKey()) hideHint();
        else showHint(addKeyMessage(), R.string.ra_addKey);
        showStatus(R.string.ra_loading, false);

        if (showsGames() && account.players.hasKey()) {
            mRecentGames = new RaRecentGames(account.players::recentGames, new RaRecentGames.Listener() {
                @Override
                public void loaded(String user) {
                    runOnUiThread(() -> {
                        if (load == mLoad) mAdapter.changed(user);
                    });
                }

                @Override
                public void badKey() {
                    runOnUiThread(() -> {
                        if (load == mLoad) showHint(R.string.ra_badKey, R.string.ra_changeKey);
                    });
                }
            });
        }
        new Thread(() -> {
            final Page page = load(account);
            runOnUiThread(() -> {
                if (load != mLoad) return;
                mAdapter.show(page.rows);
                if (page.badKey) showHint(R.string.ra_badKey, R.string.ra_changeKey);
                if (page.failed) showStatus(page.rows.isEmpty() ? R.string.ra_failed : R.string.ra_someFailed, true);
                else showStatus(page.rows.isEmpty() && !page.badKey ? emptyMessage() : 0, false);
            });
        }, "RA-Players").start();
    }

    private void showStatus(int message, boolean canRetry) {
        if (message != 0) mStatus.setText(message);
        mStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        mRetry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
    }

    private void hideHint() {
        findViewById(R.id.raHint).setVisibility(View.GONE);
    }

    private void showHint(int message, int button) {
        findViewById(R.id.raHint).setVisibility(View.VISIBLE);
        this.<TextView>findViewById(R.id.raHintText).setText(message);
        TextView buttonView = findViewById(R.id.raHintButton);
        buttonView.setText(button);
        buttonView.setOnClickListener(view -> ActivityHelper.startRetroAchievementsPrefsActivity(this));
    }

    static String points(Context context, int points) {
        return context.getResources().getQuantityString(R.plurals.ra_points, points,
                NumberFormat.getIntegerInstance().format(points));
    }

    private static final class RowHolder extends RecyclerView.ViewHolder {
        final TextView place;
        final ImageView picture;
        final TextView name;
        final TextView activity;
        final TextView points;
        final RaGamesView games;
        String user;

        RowHolder(View view) {
            super(view);
            place = view.findViewById(R.id.raPlayerPlace);
            picture = view.findViewById(R.id.raPlayerPicture);
            name = view.findViewById(R.id.raPlayerName);
            activity = view.findViewById(R.id.raPlayerActivity);
            points = view.findViewById(R.id.raPlayerPoints);
            games = view.findViewById(R.id.raPlayerGames);
            if (picture != null) picture.setClipToOutline(true);
        }
    }

    private final class PlayersAdapter extends RecyclerView.Adapter<RowHolder> {
        private List<Row> mRows = Collections.emptyList();

        void show(List<Row> rows) {
            mRows = rows;
            notifyDataSetChanged();
        }

        void changed(String user) {
            for (int i = 0; i < mRows.size(); i++) {
                if (mRows.get(i).player != null && mRows.get(i).player.name.equals(user)) notifyItemChanged(i);
            }
        }

        @Override
        public int getItemViewType(int position) {
            return mRows.get(position).player == null ? R.layout.ra_heading_item : R.layout.ra_player_item;
        }

        @NonNull
        @Override
        public RowHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new RowHolder(LayoutInflater.from(parent.getContext()).inflate(viewType, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RowHolder holder, int position) {
            final Row row = mRows.get(position);
            if (row.player == null) {
                ((TextView) holder.itemView).setText(row.heading);
                return;
            }
            final Context context = holder.itemView.getContext();
            final RaPlayers.Player player = row.player;
            holder.user = player.name;
            holder.place.setVisibility(row.place == 0 ? View.GONE : View.VISIBLE);
            holder.place.setText(NumberFormat.getIntegerInstance().format(row.place));
            holder.name.setText(player.name);
            holder.name.setTextColor(context.getColor(row.me ? R.color.ra_gold : R.color.ra_blue));
            holder.activity.setText(player.activity);
            holder.activity.setVisibility(player.activity.isEmpty() ? View.GONE : View.VISIBLE);
            holder.points.setText(points(context, player.points));
            RaImages.show(holder.picture, player.picture, R.drawable.ic_person);
            holder.itemView.setOnClickListener(view -> ActivityHelper.launchUri(context, player.page()));

            // The latest game shows until the last five arrive
            List<RaPlayers.Game> games = mRecentGames == null ? null : mRecentGames.get(player.name);
            if (games == null) games = player.games;
            holder.games.show(showsGames() ? games : Collections.emptyList(), 5, false);
        }

        @Override
        public void onViewAttachedToWindow(@NonNull RowHolder holder) {
            if (mRecentGames != null && holder.user != null) mRecentGames.want(holder.user);
        }

        @Override
        public void onViewDetachedFromWindow(@NonNull RowHolder holder) {
            if (mRecentGames != null && holder.user != null) mRecentGames.cancel(holder.user);
        }

        @Override
        public int getItemCount() {
            return mRows.size();
        }
    }
}
