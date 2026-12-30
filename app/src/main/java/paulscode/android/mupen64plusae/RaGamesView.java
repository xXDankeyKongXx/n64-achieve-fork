package paulscode.android.mupen64plusae;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.List;

import paulscode.android.mupen64plusae.util.RaPlayers;

/** A small grid of games with their pictures and names */
public class RaGamesView extends LinearLayout {
    public RaGamesView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
    }

    /** @param openPages Whether tapping a game opens its page */
    void show(List<RaPlayers.Game> games, int columns, boolean openPages) {
        removeAllViews();
        setVisibility(games.isEmpty() ? GONE : VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(getContext());
        LinearLayout row = null;
        // Empty cells at the end keep the last row lined up with the others
        for (int i = 0; i < games.size() || i % columns != 0; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(getContext());
                addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            }
            View cell = inflater.inflate(R.layout.ra_game_item, row, false);
            row.addView(cell);
            if (i >= games.size()) {
                cell.setVisibility(INVISIBLE);
                continue;
            }
            RaPlayers.Game game = games.get(i);
            cell.<TextView>findViewById(R.id.raGameTitle).setText(game.title);
            ImageView picture = cell.findViewById(R.id.raGamePicture);
            picture.setClipToOutline(true);
            RaImages.show(picture, game.picture, R.drawable.ic_game_pak);
            if (openPages && game.id != 0) {
                cell.setOnClickListener(view -> ActivityHelper.launchUri(getContext(), game.page()));
                cell.setFocusable(true);
            }
        }
    }
}
