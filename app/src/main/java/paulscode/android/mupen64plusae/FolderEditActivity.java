package paulscode.android.mupen64plusae;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.UUID;

import paulscode.android.mupen64plusae.util.GameFolders;
import paulscode.android.mupen64plusae.util.LocaleContextWrapper;

/** Makes a folder for the library, or changes the one in {@link #FOLDER_ID} */
public class FolderEditActivity extends AppCompatActivity {
    static final String FOLDER_ID = "FOLDER_ID";
    private static final String STATE_PICTURE = "STATE_PICTURE";
    private static final int MAX_PICTURE = 768;

    private GameFolders mFolders;
    private GameFolders.Folder mFolder;
    /** File name of the picture shown, or null. A new one is saved at once and kept only on Save. */
    private String mPicture;
    private EditText mName;

    private final ActivityResultLauncher<String> mPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::showPicture);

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
        setContentView(R.layout.folder_edit_activity);
        mFolders = GameFolders.load(GameFolders.file(getFilesDir()));
        mFolder = mFolders.find(getIntent().getStringExtra(FOLDER_ID));
        mName = findViewById(R.id.folderName);
        if (mFolder != null) {
            ((TextView) findViewById(R.id.folderTitle)).setText(R.string.folder_edit);
            findViewById(R.id.folderDelete).setVisibility(View.VISIBLE);
            if (savedInstanceState == null) mName.setText(mFolder.name);
        }
        mPicture = savedInstanceState != null ? savedInstanceState.getString(STATE_PICTURE)
                : mFolder != null ? mFolder.picture : null;
        findViewById(R.id.folderPicture).setOnClickListener(view -> pick());
        findViewById(R.id.folderChoosePicture).setOnClickListener(view -> pick());
        findViewById(R.id.folderRemovePicture).setOnClickListener(view -> setPicture(null));
        findViewById(R.id.folderSave).setOnClickListener(view -> save());
        findViewById(R.id.folderDelete).setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle(R.string.folder_delete)
                .setMessage(R.string.folder_deleteMessage)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.folder_delete, (dialog, which) -> delete())
                .show());
        setPicture(mPicture);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(STATE_PICTURE, mPicture);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) deleteUnusedPictures();
    }

    private void pick() {
        try {
            mPicker.launch("image/*");
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, R.string.folder_pictureFailed, Toast.LENGTH_LONG).show();
        }
    }

    /** Copies a chosen picture, made smaller, so it stays if the original is deleted */
    @VisibleForTesting
    void showPicture(Uri uri) {
        if (uri == null) return;
        new Thread(() -> {
            String name = UUID.randomUUID() + ".png";
            File file = new File(GameFolders.pictures(getFilesDir()), name);
            try {
                Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri),
                        (decoder, info, source) -> {
                            int width = info.getSize().getWidth();
                            int height = info.getSize().getHeight();
                            float scale = Math.min(1f, MAX_PICTURE / (float) Math.max(width, height));
                            decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
                                    Math.max(1, Math.round(height * scale)));
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                file.getParentFile().mkdirs();
                try (FileOutputStream out = new FileOutputStream(file)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("Not saved");
                }
                runOnUiThread(() -> {
                    if (!isDestroyed()) setPicture(name);
                });
            } catch (IOException | RuntimeException e) {
                Log.w("FolderEditActivity", "Picture not loaded: " + e);
                file.delete();
                runOnUiThread(() -> Toast.makeText(this, R.string.folder_pictureFailed, Toast.LENGTH_LONG).show());
            }
        }, "FolderPicture").start();
    }

    private void setPicture(String name) {
        mPicture = name;
        ImageView view = findViewById(R.id.folderPicture);
        Bitmap bitmap = name == null ? null
                : BitmapFactory.decodeFile(new File(GameFolders.pictures(getFilesDir()), name).getPath());
        if (bitmap != null) view.setImageBitmap(bitmap);
        else view.setImageResource(R.drawable.ic_folder_gold);
        findViewById(R.id.folderRemovePicture).setVisibility(name == null ? View.GONE : View.VISIBLE);
    }

    private void save() {
        String name = mName.getText().toString().trim();
        if (name.isEmpty()) {
            mName.setError(getString(R.string.folder_nameMissing));
            mName.requestFocus();
            return;
        }
        if (mFolder == null) {
            mFolder = mFolders.create(name, mPicture);
        } else {
            mFolder.name = name;
            mFolder.picture = mPicture;
        }
        saveAndClose();
    }

    private void delete() {
        mFolders.delete(mFolder.id);
        saveAndClose();
    }

    private void saveAndClose() {
        if (mFolders.save()) finish();
        else Toast.makeText(this, R.string.folder_saveFailed, Toast.LENGTH_LONG).show();
    }

    private void deleteUnusedPictures() {
        File[] files = GameFolders.pictures(getFilesDir()).listFiles();
        if (files == null) return;
        GameFolders saved = GameFolders.load(GameFolders.file(getFilesDir()));
        for (File file : files) {
            boolean used = false;
            for (GameFolders.Folder folder : saved.folders()) used |= file.getName().equals(folder.picture);
            if (!used) file.delete();
        }
    }
}
