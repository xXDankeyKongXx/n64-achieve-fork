package paulscode.android.mupen64plusae.achievement;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.ArrayDeque;

import paulscode.android.mupen64plusae.R;

/** The message at the top of the game, one at a time */
public final class AchievementPopup {
    private static final long SHOWN_MS = 5000;
    private static final long FADE_MS = 250;

    private static final class Message {
        final String title;
        final String text;
        final Bitmap icon;

        Message(String title, String text, Bitmap icon) {
            this.title = title;
            this.text = text;
            this.icon = icon;
        }
    }

    private final View mView;
    private final ArrayDeque<Message> mWaiting = new ArrayDeque<>();
    private boolean mShowing;

    /** Adds itself to the screen, so that it works in every layout, upright and sideways */
    public AchievementPopup(Activity activity) {
        ViewGroup screen = activity.findViewById(android.R.id.content);
        mView = activity.getLayoutInflater().inflate(R.layout.achievement_popup, screen, false);
        screen.addView(mView);
    }

    /** @param icon null for the trophy */
    public void show(String title, String text, @Nullable Bitmap icon) {
        mWaiting.add(new Message(title, text, icon));
        if (!mShowing) next();
    }

    private void next() {
        Message message = mWaiting.poll();
        mShowing = message != null;
        if (message == null) {
            mView.setVisibility(View.GONE);
            return;
        }
        mView.<TextView>findViewById(R.id.popupTitle).setText(message.title);
        mView.<TextView>findViewById(R.id.popupText).setText(message.text);
        ImageView icon = mView.findViewById(R.id.popupIcon);
        if (message.icon != null) icon.setImageBitmap(message.icon);
        else icon.setImageResource(R.drawable.ic_trophy_pink);
        mView.setAlpha(0);
        mView.setVisibility(View.VISIBLE);
        mView.animate().alpha(1).setDuration(FADE_MS);
        mView.announceForAccessibility(message.title + ". " + message.text);
        mView.postDelayed(() -> mView.animate().alpha(0).setDuration(FADE_MS).withEndAction(this::next), SHOWN_MS);
    }
}
