package paulscode.android.mupen64plusae.player;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Outline;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.List;

import paulscode.android.mupen64plusae.R;
import paulscode.android.mupen64plusae.achievement.AchievementIcons;
import paulscode.android.mupen64plusae.achievement.Milestone;

/** Parts that the small profile in the menu and the full one share */
public final class ProfileViews {
    interface UnlockListener {
        void onTapped(PlayerProfile.Unlock unlock);
    }

    private static final ViewOutlineProvider CIRCLE = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            outline.setOval(0, 0, view.getWidth(), view.getHeight());
        }
    };

    private ProfileViews() {}

    /** Fills in the small profile */
    public static void fill(View card, PlayerProfile profile) {
        Context context = card.getContext();
        nameAndPicture(card, profile);
        card.<TextView>findViewById(R.id.profilePoints).setText(
                context.getString(R.string.achievements_points, profile.points));
        ImageView badge = card.findViewById(R.id.profileBadge);
        Milestone milestone = Milestone.reached(profile.points);
        badge.setVisibility(milestone == null ? View.GONE : View.VISIBLE);
        if (milestone != null) {
            badge.setImageBitmap(milestone.draw(dp(context, 46)));
            badge.setContentDescription(context.getString(milestone.title));
        }
        unlocks(card.findViewById(R.id.profileShowcase), profile.showcase(), 42, null);
        LinearLayout played = card.findViewById(R.id.profilePlayed);
        played.removeAllViews();
        for (PlayerProfile.PlayedGame game : latest(profile)) {
            ImageView art = new ImageView(context);
            art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.setContentDescription(game.name);
            art(art, game.art);
            addCell(played, art, 42, 30);
        }
        fillUp(played, R.string.profile_noGames);
    }

    static List<PlayerProfile.PlayedGame> latest(PlayerProfile profile) {
        return profile.played.subList(0, Math.min(PlayerProfile.SHOWN, profile.played.size()));
    }

    /** The picture is in a circle, or the first letter of the name if there isn't one */
    static void nameAndPicture(View view, PlayerProfile profile) {
        String name = profile.name();
        view.<TextView>findViewById(R.id.profileName).setText(name);
        view.<TextView>findViewById(R.id.profileInitial).setText(
                name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase());
        ImageView picture = view.findViewById(R.id.profilePicture);
        picture.setOutlineProvider(CIRCLE);
        picture.setClipToOutline(true);
        File file = profile.picture();
        if (file != null && file.equals(picture.getTag())) return; // Lets a GIF go on
        picture.setTag(file);
        Drawable drawable = null;
        if (file != null) {
            try {
                drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file));
            } catch (IOException | RuntimeException e) {
                Log.w("ProfileViews", "Can't show the picture", e);
            }
        }
        picture.setImageDrawable(drawable);
        if (drawable instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) drawable).start();
    }

    static void art(ImageView view, @Nullable File art) {
        Bitmap bitmap = null;
        if (art != null) {
            BitmapFactory.Options smaller = new BitmapFactory.Options();
            smaller.inSampleSize = 2;
            bitmap = BitmapFactory.decodeFile(art.getPath(), smaller);
        }
        if (bitmap != null) view.setImageBitmap(bitmap);
        else view.setImageResource(R.drawable.default_coverart);
        rounded(view);
    }

    private static void rounded(ImageView view) {
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(view.getContext(), 5));
            }
        });
        view.setClipToOutline(true);
    }

    static void icon(ImageView view, PlayerProfile.Unlock unlock) {
        Bitmap icon = AchievementIcons.load(view.getContext(), unlock.game, unlock.achievement);
        if (icon != null) view.setImageBitmap(icon);
        else view.setImageResource(R.drawable.ic_trophy_pink);
    }

    /** Fills a row with up to 5 icons */
    static void unlocks(LinearLayout row, List<PlayerProfile.Unlock> unlocks, int size, @Nullable UnlockListener listener) {
        row.removeAllViews();
        for (PlayerProfile.Unlock each : unlocks) addCell(row, icon(row.getContext(), each, listener), size, size);
        fillUp(row, R.string.profile_noUnlocks);
    }

    static ImageView icon(Context context, PlayerProfile.Unlock unlock, @Nullable UnlockListener listener) {
        ImageView icon = new ImageView(context);
        icon(icon, unlock);
        icon.setContentDescription(unlock.achievement.title);
        if (listener != null) icon.setOnClickListener(view -> listener.onTapped(unlock));
        return icon;
    }

    static void addCell(LinearLayout row, View view, int width, int height) {
        Context context = row.getContext();
        FrameLayout cell = new FrameLayout(context);
        cell.addView(view, new FrameLayout.LayoutParams(dp(context, width),
                height == 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : dp(context, height), Gravity.CENTER_HORIZONTAL));
        row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    }

    /** Keeps the cells of short rows as wide as those of full ones */
    static void fillUp(LinearLayout row, int ifEmpty) {
        Context context = row.getContext();
        if (row.getChildCount() == 0) {
            TextView empty = new TextView(context);
            empty.setText(ifEmpty);
            empty.setTextSize(14);
            empty.setTextColor(context.getColor(R.color.gray1));
            row.addView(empty);
            return;
        }
        while (row.getChildCount() < PlayerProfile.SHOWN) row.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
    }

    static View game(LinearLayout row, PlayerProfile.PlayedGame game) {
        View view = LayoutInflater.from(row.getContext()).inflate(R.layout.profile_game, row, false);
        art(view.findViewById(R.id.profileGameArt), game.art);
        view.<TextView>findViewById(R.id.profileGameName).setText(game.name);
        TextView count = view.findViewById(R.id.profileGameCount);
        count.setText(row.getContext().getString(R.string.achievements_tile, game.unlocked, game.achievements));
        return view;
    }

    static int dp(Context context, int size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }
}
