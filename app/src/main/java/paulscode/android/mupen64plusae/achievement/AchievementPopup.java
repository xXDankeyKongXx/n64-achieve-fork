package paulscode.android.mupen64plusae.achievement;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayDeque;

import paulscode.android.mupen64plusae.R;

/** The message at the top of the game, one at a time */
public final class AchievementPopup {
    private static final long SHOWN_MS = 5000;
    private static final long FADE_MS = 250;

    private final View mView;
    private final ArrayDeque<String[]> mWaiting = new ArrayDeque<>();
    private boolean mShowing;

    /** Adds itself to the screen, so that it works in every layout, upright and sideways */
    public AchievementPopup(Activity activity) {
        ViewGroup screen = activity.findViewById(android.R.id.content);
        mView = activity.getLayoutInflater().inflate(R.layout.achievement_popup, screen, false);
        screen.addView(mView);
    }

    public void show(String title, String text) {
        mWaiting.add(new String[] {title, text});
        if (!mShowing) next();
    }

    private void next() {
        String[] message = mWaiting.poll();
        mShowing = message != null;
        if (message == null) {
            mView.setVisibility(View.GONE);
            return;
        }
        mView.<TextView>findViewById(R.id.popupTitle).setText(message[0]);
        mView.<TextView>findViewById(R.id.popupText).setText(message[1]);
        mView.setAlpha(0);
        mView.setVisibility(View.VISIBLE);
        mView.animate().alpha(1).setDuration(FADE_MS);
        mView.announceForAccessibility(message[0] + ". " + message[1]);
        mView.postDelayed(() -> mView.animate().alpha(0).setDuration(FADE_MS).withEndAction(this::next), SHOWN_MS);
    }
}
