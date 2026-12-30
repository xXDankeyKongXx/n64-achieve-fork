package paulscode.android.mupen64plusae;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.preference.PreferenceManager;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import paulscode.android.mupen64plusae.jni.RaHttp;
import paulscode.android.mupen64plusae.util.AppUpdate;

/**
 * Offers new versions of the app over the library screen. Create one per activity. Everything
 * except the network and file work runs on the main thread.
 */
final class AppUpdater {
    private static final String TAG = "AppUpdater";
    private static final String LAST_CHECK = "appUpdateLastCheck";
    private static final long RETRY_MS = TimeUnit.HOURS.toMillis(1);

    private final AppCompatActivity mActivity;
    private final SharedPreferences mPrefs;
    private final File mFile;
    private AlertDialog mDialog;
    private boolean mBusy;
    private long mLastAttempt;
    private boolean mVisible;
    private Runnable mWaiting; // To show when the library is next on screen
    private volatile boolean mCancelled;

    AppUpdater(AppCompatActivity activity) {
        mActivity = activity;
        mPrefs = PreferenceManager.getDefaultSharedPreferences(activity);
        mFile = new File(activity.getCacheDir(), "updates/update.apk");
    }

    /** Checks if one is due. Says nothing unless there is an update. */
    void onResume() {
        mVisible = true;
        if (mWaiting != null) {
            Runnable action = mWaiting;
            mWaiting = null;
            action.run();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        boolean triedRecently = mLastAttempt != 0 && now - mLastAttempt < RETRY_MS;
        if (!BuildConfig.DEBUG && !triedRecently
                && AppUpdate.isCheckDue(System.currentTimeMillis(), mPrefs.getLong(LAST_CHECK, 0))) {
            check(false);
        }
    }

    void onPause() {
        mVisible = false;
    }

    /** Checks at once and always tells the player the result */
    void checkNow() {
        check(true);
    }

    void onDestroy() {
        mCancelled = true;
        if (mDialog != null) mDialog.dismiss();
    }

    private void check(boolean tellResult) {
        if (mBusy) return;
        mBusy = true;
        mLastAttempt = SystemClock.elapsedRealtime();
        if (tellResult) toast(R.string.update_checking);

        new Thread(() -> {
            try {
                AppUpdate update = AppUpdate.parse(fetchLatestRelease(), BuildConfig.VERSION_NAME);
                onMainThread(() -> {
                    if (update != null) {
                        whenVisible(() -> offer(update));
                    } else {
                        rememberCheck();
                        if (tellResult) toast(R.string.update_none);
                    }
                });
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w(TAG, "Update check failed: " + e);
                onMainThread(() -> {
                    if (tellResult) toast(R.string.update_checkFailed);
                });
            }
        }, TAG).start();
    }

    private void offer(AppUpdate update) {
        if (mDialog != null && mDialog.isShowing()) return;

        String notes = TextUtils.isEmpty(update.notes) ? "" : update.notes + "\n\n";
        mDialog = new AlertDialog.Builder(mActivity)
                .setTitle(mActivity.getString(R.string.update_title, update.version))
                .setMessage(notes + mActivity.getString(R.string.update_keepsData))
                .setPositiveButton(R.string.update_now, (dialog, which) -> {
                    rememberCheck();
                    download(update);
                })
                .setNegativeButton(R.string.update_later, (dialog, which) -> rememberCheck())
                .setOnCancelListener(dialog -> rememberCheck())
                .show();
    }

    private void download(AppUpdate update) {
        if (mBusy) return;
        mBusy = true;
        mCancelled = false;

        ProgressBar bar = new ProgressBar(mActivity, null, android.R.attr.progressBarStyleHorizontal);
        int padding = Math.round(24 * mActivity.getResources().getDisplayMetrics().density);
        bar.setPadding(padding, padding, padding, 0);
        mDialog = new AlertDialog.Builder(mActivity)
                .setTitle(R.string.update_downloading)
                .setView(bar)
                .setCancelable(false)
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> mCancelled = true)
                .show();

        new Thread(() -> {
            try {
                if (!fetchFile(update, bar)) {
                    onMainThread(() -> { });
                    return;
                }
                boolean genuine = isGenuineUpdate();
                if (!genuine) mFile.delete();
                onMainThread(() -> {
                    mDialog.dismiss();
                    if (mCancelled) return;
                    if (genuine) whenVisible(this::install); else toast(R.string.update_notGenuine);
                });
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Update download failed: " + e);
                onMainThread(() -> {
                    mDialog.dismiss();
                    if (!mCancelled) toast(R.string.update_downloadFailed);
                });
            }
        }, TAG).start();
    }

    private void install() {
        Uri uri = FileProvider.getUriForFile(mActivity, BuildConfig.APPLICATION_ID + ".filesprovider", mFile);
        try {
            // Android asks for the player's permission and confirmation
            mActivity.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "Can't open the installer: " + e);
            toast(R.string.update_downloadFailed);
        }
    }

    /** Android checks the key again on install, but this gives a clear answer before that */
    private boolean isGenuineUpdate() {
        PackageManager manager = mActivity.getPackageManager();
        PackageInfo update = manager.getPackageArchiveInfo(mFile.getPath(),
                PackageManager.GET_SIGNING_CERTIFICATES);
        if (update == null || !BuildConfig.APPLICATION_ID.equals(update.packageName)
                || update.getLongVersionCode() <= BuildConfig.VERSION_CODE) {
            return false;
        }
        try {
            Set<Signature> installed = signers(manager.getPackageInfo(BuildConfig.APPLICATION_ID,
                    PackageManager.GET_SIGNING_CERTIFICATES));
            return !installed.isEmpty() && installed.equals(signers(update));
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static Set<Signature> signers(PackageInfo info) {
        return info.signingInfo == null ? new HashSet<>()
                : new HashSet<>(Arrays.asList(info.signingInfo.getApkContentsSigners()));
    }

    private static String fetchLatestRelease() throws IOException {
        HttpURLConnection connection = open(AppUpdate.LATEST_RELEASE_URL);
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream response = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1; ) response.write(buffer, 0, n);
            return new String(response.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            connection.disconnect();
        }
    }

    private boolean fetchFile(AppUpdate update, ProgressBar bar) throws IOException {
        HttpURLConnection connection = open(update.url);
        try (InputStream in = connection.getInputStream()) {
            return AppUpdate.save(in, update.size, mFile, percent -> {
                bar.setProgress(percent); // ProgressBar allows this from any thread
                return !mCancelled;
            });
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(20_000);
        connection.setRequestProperty("User-Agent",
                RaHttp.userAgent(BuildConfig.VERSION_NAME, Build.VERSION.RELEASE));
        if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
            int code = connection.getResponseCode();
            connection.disconnect();
            throw new IOException("HTTP " + code);
        }
        return connection;
    }

    /** Ends the current network work. Does nothing more if the activity has gone. */
    private void onMainThread(Runnable action) {
        mActivity.runOnUiThread(() -> {
            mBusy = false;
            if (!mActivity.isDestroyed()) action.run();
        });
    }

    /** Android won't open the installer from the background, and an offer must not cover a game */
    private void whenVisible(Runnable action) {
        if (mVisible) action.run(); else mWaiting = action;
    }

    private void rememberCheck() {
        mPrefs.edit().putLong(LAST_CHECK, System.currentTimeMillis()).apply();
    }

    private void toast(@StringRes int message) {
        Toast.makeText(mActivity, message, Toast.LENGTH_LONG).show();
    }
}
