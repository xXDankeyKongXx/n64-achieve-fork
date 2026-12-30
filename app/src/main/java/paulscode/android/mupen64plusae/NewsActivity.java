package paulscode.android.mupen64plusae;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

import paulscode.android.mupen64plusae.jni.RaHttp;
import paulscode.android.mupen64plusae.util.LocaleContextWrapper;
import paulscode.android.mupen64plusae.util.NewsFeed;

/** RetroAchievements news, shown over the library when the app opens. Closing it shows the library. */
public class NewsActivity extends AppCompatActivity {
    private final NewsAdapter mAdapter = new NewsAdapter();
    private TextView mStatus;
    private View mRetry;
    private boolean mLoading;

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
        setContentView(R.layout.news_activity);
        mStatus = findViewById(R.id.newsStatus);
        mRetry = findViewById(R.id.newsRetry);
        mRetry.setOnClickListener(view -> load());
        RecyclerView list = findViewById(R.id.newsList);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(mAdapter);
        View games = findViewById(R.id.newsGames);
        games.setOnClickListener(view -> finish());
        games.requestFocus(); // So one press on a controller goes to the games
        load();
    }

    private void load() {
        if (mLoading) return;
        mLoading = true;
        showStatus(R.string.news_loading, false);
        final File file = new File(getFilesDir(), "retroachievements/news.xml");
        new Thread(() -> {
            // Show the last news at once, so a slow connection doesn't mean a blank page
            final List<NewsFeed.Story> last = NewsFeed.cached(file);
            if (!last.isEmpty()) runOnUiThread(() -> mAdapter.show(last));
            try {
                final List<NewsFeed.Story> latest = NewsFeed.refresh(file, () -> RaHttp.get(NewsFeed.URL));
                runOnUiThread(() -> {
                    mLoading = false;
                    mAdapter.show(latest);
                    if (latest.isEmpty()) showStatus(R.string.news_none, false);
                    else mStatus.setVisibility(View.GONE);
                });
            } catch (IOException | RuntimeException e) {
                Log.w("NewsActivity", "News not loaded: " + e);
                runOnUiThread(() -> {
                    mLoading = false;
                    showStatus(last.isEmpty() ? R.string.news_failed : R.string.news_old, true);
                });
            }
        }, "News").start();
    }

    private void showStatus(int message, boolean canRetry) {
        mStatus.setText(message);
        mStatus.setVisibility(View.VISIBLE);
        mRetry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
    }

    private static final class StoryHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView date;
        final TextView summary;

        StoryHolder(View view) {
            super(view);
            title = view.findViewById(R.id.newsTitle);
            date = view.findViewById(R.id.newsDate);
            summary = view.findViewById(R.id.newsSummary);
        }
    }

    private static final class NewsAdapter extends RecyclerView.Adapter<StoryHolder> {
        private List<NewsFeed.Story> mStories = Collections.emptyList();

        void show(List<NewsFeed.Story> stories) {
            mStories = stories;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public StoryHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new StoryHolder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.news_item, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull StoryHolder holder, int position) {
            final NewsFeed.Story story = mStories.get(position);
            holder.title.setText(story.title);
            holder.summary.setText(story.summary);
            holder.summary.setVisibility(story.summary.isEmpty() ? View.GONE : View.VISIBLE);
            holder.date.setVisibility(story.published == null ? View.GONE : View.VISIBLE);
            if (story.published != null) {
                holder.date.setText(DateUtils.formatDateTime(holder.itemView.getContext(),
                        story.published.toEpochMilli(), DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR));
            }
            holder.itemView.setOnClickListener(view -> ActivityHelper.launchUri(view.getContext(), story.link));
        }

        @Override
        public int getItemCount() {
            return mStories.size();
        }
    }
}
