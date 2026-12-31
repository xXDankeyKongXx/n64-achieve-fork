package paulscode.android.mupen64plusae.achievement;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import paulscode.android.mupen64plusae.R;

/** Lists a game's achievements, the unlocked ones first */
public final class AchievementsDialog {
    private AchievementsDialog() {}

    public static AlertDialog show(Context context, @Nullable String md5, String romUri, @Nullable String zipUri) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(context).setPositiveButton(android.R.string.ok, null);
        GameAchievements game = GameAchievements.find(context, md5);
        if (game == null) {
            return dialog.setTitle(R.string.achievements_title).setMessage(R.string.achievements_none).show();
        }
        UnlockStore store = new UnlockStore(context);
        List<GameAchievements.Achievement> rows = new ArrayList<>();
        int points = 0;
        for (GameAchievements.Achievement each : game.achievements) {
            if (!store.isUnlocked(game, each)) continue;
            rows.add(each);
            points += each.points;
        }
        int unlocked = rows.size();
        for (GameAchievements.Achievement each : game.achievements) if (!store.isUnlocked(game, each)) rows.add(each);
        Rows adapter = new Rows(context, game, store, rows);
        AchievementIcons.prepare(context.getApplicationContext(), game, romUri, zipUri, adapter::notifyDataSetChanged);
        return dialog
                .setTitle(context.getString(R.string.achievements_count, unlocked, rows.size(), points))
                .setAdapter(adapter, null)
                .show();
    }

    private static final class Rows extends BaseAdapter {
        private static final ColorFilter LOCKED = grey();

        private final Context mContext;
        private final GameAchievements mGame;
        private final UnlockStore mStore;
        private final List<GameAchievements.Achievement> mRows;

        Rows(Context context, GameAchievements game, UnlockStore store, List<GameAchievements.Achievement> rows) {
            mContext = context;
            mGame = game;
            mStore = store;
            mRows = rows;
        }

        private static ColorFilter grey() {
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(0);
            return new ColorMatrixColorFilter(matrix);
        }

        @Override
        public int getCount() {
            return mRows.size();
        }

        @Override
        public Object getItem(int position) {
            return mRows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public boolean isEnabled(int position) {
            return false;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View view = reused != null ? reused
                    : LayoutInflater.from(mContext).inflate(R.layout.achievement_item, parent, false);
            GameAchievements.Achievement achievement = mRows.get(position);
            long time = mStore.unlockedAt(mGame, achievement);
            TextView title = view.findViewById(R.id.achievementTitle);
            title.setText(achievement.title);
            title.setTextColor(mContext.getColor(time != 0 ? R.color.app_pink : R.color.app_cyan));
            view.<TextView>findViewById(R.id.achievementText).setText(achievement.text);
            String points = mContext.getString(R.string.achievements_points, achievement.points);
            view.<TextView>findViewById(R.id.achievementPoints).setText(time == 0 ? points : mContext.getString(
                    R.string.achievements_unlockedOn, points, DateFormat.getMediumDateFormat(mContext).format(new Date(time))));
            ImageView icon = view.findViewById(R.id.achievementIcon);
            Bitmap picture = AchievementIcons.load(mContext, mGame, achievement);
            if (picture != null) icon.setImageBitmap(picture);
            else icon.setImageResource(R.drawable.ic_trophy_pink);
            icon.setColorFilter(time != 0 ? null : LOCKED);
            icon.setAlpha(time != 0 ? 1f : 0.45f);
            return view;
        }
    }
}
