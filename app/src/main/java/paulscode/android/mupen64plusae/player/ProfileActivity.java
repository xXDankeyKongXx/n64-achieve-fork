package paulscode.android.mupen64plusae.player;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import paulscode.android.mupen64plusae.R;
import paulscode.android.mupen64plusae.VaporwaveBackground;
import paulscode.android.mupen64plusae.achievement.Milestone;
import paulscode.android.mupen64plusae.persistent.AppData;
import paulscode.android.mupen64plusae.persistent.GlobalPrefs;
import paulscode.android.mupen64plusae.util.LocaleContextWrapper;

/** The player's full profile. They tap its parts to change them. */
public class ProfileActivity extends AppCompatActivity {
    private GlobalPrefs mPrefs;
    private PlayerProfile mProfile;

    private final ActivityResultLauncher<String> mPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::choosePicture);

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
        setContentView(R.layout.profile_activity);
        mPrefs = new GlobalPrefs(this, new AppData(this));
        this.<VaporwaveBackground>findViewById(R.id.profileBackground).setMoving(mPrefs.isBackgroundMoving);
        findViewById(R.id.profilePictureFrame).setOnClickListener(view -> changePicture());
        findViewById(R.id.profileName).setOnClickListener(view -> changeName());
        findViewById(R.id.profileChange).setOnClickListener(view -> changeShowcase());
        findViewById(R.id.profileHistory).setOnClickListener(view -> showHistory());
    }

    @Override
    protected void onResume() {
        super.onResume();
        mProfile = new PlayerProfile(this, mPrefs);
        fill();
        mProfile.prepareIcons(mPrefs, () -> {
            if (!isDestroyed()) fill();
        });
    }

    private void fill() {
        ProfileViews.nameAndPicture(getWindow().getDecorView(), mProfile);
        number(R.id.profilePoints, mProfile.points);
        number(R.id.profileUnlocked, mProfile.unlocks.size());
        number(R.id.profileMastered, mProfile.mastered.size());
        fillMilestone();

        ProfileViews.unlocks(findViewById(R.id.profileShowcase), mProfile.showcase(), 62, this::show);
        findViewById(R.id.profileChange).setVisibility(mProfile.unlocks.isEmpty() ? View.GONE : View.VISIBLE);

        LinearLayout badges = findViewById(R.id.profileBadges);
        badges.removeAllViews();
        Milestone milestone = Milestone.reached(mProfile.points);
        if (milestone != null) {
            ImageView badge = new ImageView(this);
            badge.setImageBitmap(milestone.draw(ProfileViews.dp(this, 56)));
            badge.setContentDescription(getString(milestone.title));
            badge.setOnClickListener(view -> new AlertDialog.Builder(this).setTitle(milestone.title)
                    .setMessage(getString(R.string.achievements_points, milestone.points))
                    .setPositiveButton(android.R.string.ok, null).show());
            addBadge(badges, badge);
        }
        for (PlayerProfile.Unlock each : mProfile.mastered) addBadge(badges, ProfileViews.icon(this, each, this::show));
        findViewById(R.id.profileBadgesSection).setVisibility(badges.getChildCount() == 0 ? View.GONE : View.VISIBLE);

        LinearLayout played = findViewById(R.id.profilePlayed);
        played.removeAllViews();
        for (PlayerProfile.PlayedGame each : ProfileViews.latest(mProfile)) {
            ProfileViews.addCell(played, ProfileViews.game(played, each), 70, 0);
        }
        ProfileViews.fillUp(played, R.string.profile_noGames);
        findViewById(R.id.profileHistory).setVisibility(mProfile.played.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void number(int view, int number) {
        this.<TextView>findViewById(view).setText(String.format(java.util.Locale.getDefault(), "%,d", number));
    }

    private void fillMilestone() {
        Milestone reached = Milestone.reached(mProfile.points);
        Milestone next = Milestone.next(mProfile.points);
        ImageView badge = findViewById(R.id.profileBadge);
        badge.setImageBitmap((reached != null ? reached : Milestone.DUSK).draw(ProfileViews.dp(this, 64)));
        badge.setAlpha(reached != null ? 1f : 0.35f);
        this.<TextView>findViewById(R.id.profileMilestone).setText(reached != null ? reached.title : R.string.milestone_none);
        this.<TextView>findViewById(R.id.profileNext).setText(next == null ? getString(R.string.milestone_last)
                : getString(R.string.milestone_next, next.points - mProfile.points, getString(next.title)));
        ProgressBar progress = findViewById(R.id.profileProgress);
        int from = reached == null ? 0 : reached.points;
        progress.setMax(next == null ? 1 : next.points - from);
        progress.setProgress(next == null ? 1 : mProfile.points - from);
    }

    /** Badges scroll out of the row's end only after dozens of mastered games, so they are simply side by side */
    private void addBadge(LinearLayout row, View badge) {
        int size = ProfileViews.dp(this, 56);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(size, size);
        place.setMarginEnd(ProfileViews.dp(this, 12));
        row.addView(badge, place);
    }

    private void show(PlayerProfile.Unlock unlock) {
        new AlertDialog.Builder(this)
                .setTitle(unlock.achievement.title)
                .setMessage(unlock.game.title + "\n\n" + unlock.achievement.text + "\n\n" + when(unlock))
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private String when(PlayerProfile.Unlock unlock) {
        return getString(R.string.achievements_unlockedOn, getString(R.string.achievements_points, unlock.achievement.points),
                DateFormat.getMediumDateFormat(this).format(new Date(unlock.time)));
    }

    private void changeName() {
        EditText name = new EditText(this);
        name.setSingleLine();
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        name.setFilters(new InputFilter[] {new InputFilter.LengthFilter(PlayerProfile.MAX_NAME)});
        name.setText(mProfile.name());
        name.selectAll();
        FrameLayout space = new FrameLayout(this);
        int side = ProfileViews.dp(this, 20);
        space.setPadding(side, side / 2, side, 0);
        space.addView(name);
        new AlertDialog.Builder(this)
                .setTitle(R.string.profile_name)
                .setView(space)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    mProfile.setName(name.getText().toString());
                    fill();
                })
                .show();
    }

    private void changePicture() {
        if (mProfile.picture() == null) {
            pick();
            return;
        }
        String[] choices = {getString(R.string.profile_pictureChoose), getString(R.string.folder_removePicture)};
        new AlertDialog.Builder(this)
                .setItems(choices, (dialog, which) -> {
                    if (which == 0) {
                        pick();
                    } else {
                        mProfile.removePicture();
                        fill();
                    }
                })
                .show();
    }

    private void pick() {
        try {
            mPicker.launch("image/*");
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.folder_pictureFailed, Toast.LENGTH_LONG).show();
        }
    }

    @VisibleForTesting
    void choosePicture(Uri uri) {
        if (uri == null) return;
        PlayerProfile profile = mProfile != null ? mProfile : new PlayerProfile(this, mPrefs);
        new Thread(() -> {
            try {
                profile.choosePicture(uri);
                runOnUiThread(() -> {
                    if (!isDestroyed() && mProfile != null) fill();
                });
            } catch (IOException | RuntimeException e) {
                Log.w("ProfileActivity", "Picture not loaded: " + e);
                runOnUiThread(() -> Toast.makeText(this, R.string.folder_pictureFailed, Toast.LENGTH_LONG).show());
            }
        }, "ProfilePicture").start();
    }

    private abstract class Rows extends BaseAdapter {
        @Override
        public Object getItem(int position) {
            return position;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View view = reused != null ? reused : getLayoutInflater().inflate(R.layout.achievement_item, parent, false);
            fill(position, view, view.findViewById(R.id.achievementIcon), view.findViewById(R.id.achievementTitle),
                    view.findViewById(R.id.achievementText), view.findViewById(R.id.achievementPoints));
            return view;
        }

        abstract void fill(int position, View row, ImageView icon, TextView title, TextView text, TextView detail);
    }

    @VisibleForTesting
    AlertDialog changeShowcase() {
        List<PlayerProfile.Unlock> chosen = new ArrayList<>(mProfile.showcase());
        List<PlayerProfile.Unlock> all = mProfile.unlocks;
        Rows rows = new Rows() {
            @Override
            public int getCount() {
                return all.size();
            }

            @Override
            void fill(int position, View row, ImageView icon, TextView title, TextView text, TextView detail) {
                PlayerProfile.Unlock unlock = all.get(position);
                boolean shown = chosen.contains(unlock);
                ProfileViews.icon(icon, unlock);
                title.setText(unlock.achievement.title);
                title.setTextColor(getColor(shown ? R.color.app_pink : R.color.app_cyan));
                title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, shown ? R.drawable.ic_check : 0, 0);
                text.setText(unlock.achievement.text);
                detail.setText(unlock.game.title);
                row.setBackgroundColor(shown ? getColor(R.color.app_field) : 0);
                row.setSelected(shown);
            }
        };
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.profile_chooseUpTo, PlayerProfile.SHOWN))
                .setAdapter(rows, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (which, button) -> {
                    mProfile.setShowcase(chosen);
                    fill();
                })
                .show();
        // Stays open, unlike a usual list
        dialog.getListView().setOnItemClickListener((parent, view, position, id) -> {
            PlayerProfile.Unlock unlock = all.get(position);
            if (!chosen.remove(unlock)) {
                if (chosen.size() < PlayerProfile.SHOWN) chosen.add(unlock);
                else Toast.makeText(this, getString(R.string.profile_chooseUpTo, PlayerProfile.SHOWN), Toast.LENGTH_SHORT).show();
            }
            rows.notifyDataSetChanged();
        });
        return dialog;
    }

    private void showHistory() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.profile_history)
                .setAdapter(new Rows() {
                    @Override
                    public int getCount() {
                        return mProfile.played.size();
                    }

                    @Override
                    public boolean isEnabled(int position) {
                        return false;
                    }

                    @Override
                    void fill(int position, View row, ImageView icon, TextView title, TextView text, TextView detail) {
                        PlayerProfile.PlayedGame game = mProfile.played.get(position);
                        ProfileViews.art(icon, game.art);
                        title.setText(game.name);
                        title.setTextColor(getColor(R.color.app_pink));
                        text.setText(DateFormat.getMediumDateFormat(ProfileActivity.this).format(new Date(game.lastPlayed * 1000)));
                        detail.setText(getString(R.string.achievements_progress, game.unlocked, game.achievements));
                    }
                }, null)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}
