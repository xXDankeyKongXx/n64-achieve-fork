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
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import paulscode.android.mupen64plusae.util.LocaleContextWrapper;
import paulscode.android.mupen64plusae.util.RaPlayers;

/** The achievements of one game in the library, the unlocked ones first */
public class AchievementsActivity extends AppCompatActivity {
    static final String GAME_MD5 = "GAME_MD5";
    static final String GAME_NAME = "GAME_NAME";

    private final Adapter mAdapter = new Adapter();
    private RaAccount mAccount;
    private int mLoad; // Replies to an older load are ignored
    private TextView mStatus;
    private View mRetry;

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
        this.<TextView>findViewById(R.id.raTitle).setText(getIntent().getStringExtra(GAME_NAME));
        this.<TextView>findViewById(R.id.raHintText).setText(R.string.ra_signInNeeded);
        TextView signIn = findViewById(R.id.raHintButton);
        signIn.setText(R.string.ra_signIn);
        signIn.setOnClickListener(view -> ActivityHelper.startRetroAchievementsPrefsActivity(this));
        mStatus = findViewById(R.id.raStatus);
        mRetry = findViewById(R.id.raRetry);
        mRetry.setOnClickListener(view -> load());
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
        load();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mLoad++;
    }

    private void load() {
        final int load = ++mLoad;
        final RaPlayers players = mAccount.players;
        final String md5 = getIntent().getStringExtra(GAME_MD5);
        mAdapter.show(Collections.emptyList());
        findViewById(R.id.raHint).setVisibility(players.signedIn() ? View.GONE : View.VISIBLE);
        showStatus(players.signedIn() ? R.string.ra_loading : 0, false);
        if (!players.signedIn()) return;
        new Thread(() -> {
            List<RaPlayers.Achievement> achievements = null;
            try {
                achievements = players.achievements(md5);
            } catch (IOException | RuntimeException e) {
                // Says it couldn't be reached
            }
            final List<RaPlayers.Achievement> loaded = achievements;
            runOnUiThread(() -> {
                if (load != mLoad) return;
                if (loaded == null) {
                    showStatus(R.string.ra_failed, true);
                    return;
                }
                showStatus(loaded.isEmpty() ? R.string.achievements_none : 0, false);
                mAdapter.show(rows(loaded));
            });
        }, "RA-Achievements").start();
    }

    private void showStatus(int message, boolean canRetry) {
        if (message != 0) mStatus.setText(message);
        mStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        mRetry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
    }

    /** @return Headings, which are text, and achievements */
    private List<Object> rows(List<RaPlayers.Achievement> achievements) {
        List<Object> unlocked = new ArrayList<>();
        List<Object> locked = new ArrayList<>();
        for (RaPlayers.Achievement each : achievements) (each.unlocked ? unlocked : locked).add(each);
        List<Object> rows = new ArrayList<>();
        if (!unlocked.isEmpty()) rows.add(getString(R.string.achievements_unlocked, unlocked.size(), achievements.size()));
        rows.addAll(unlocked);
        if (!locked.isEmpty()) rows.add(getString(R.string.achievements_locked, locked.size()));
        rows.addAll(locked);
        return rows;
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        Holder(View view) {
            super(view);
        }
    }

    private static final class Adapter extends RecyclerView.Adapter<Holder> {
        private List<Object> mRows = Collections.emptyList();

        void show(List<Object> rows) {
            mRows = rows;
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            return mRows.get(position) instanceof String ? R.layout.ra_heading_item : R.layout.ra_achievement_item;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(viewType, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            final View view = holder.itemView;
            if (mRows.get(position) instanceof String) {
                ((TextView) view).setText((String) mRows.get(position));
                return;
            }
            final Context context = view.getContext();
            final RaPlayers.Achievement achievement = (RaPlayers.Achievement) mRows.get(position);
            TextView title = view.findViewById(R.id.raAchievementTitle);
            title.setText(achievement.title);
            title.setTextColor(context.getColor(achievement.unlocked ? R.color.ra_gold : R.color.ra_blue));
            view.<TextView>findViewById(R.id.raAchievementText).setText(achievement.description);
            String points = PlayersActivity.points(context, achievement.points);
            view.<TextView>findViewById(R.id.raAchievementPoints).setText(achievement.hardcore
                    ? context.getString(R.string.achievements_hardcore, points) : points);
            ImageView badge = view.findViewById(R.id.raBadge);
            badge.setClipToOutline(true);
            RaImages.show(badge, achievement.badge, R.drawable.ic_trophy);
            view.setOnClickListener(v -> ActivityHelper.launchUri(context, achievement.page()));
        }

        @Override
        public int getItemCount() {
            return mRows.size();
        }
    }
}
