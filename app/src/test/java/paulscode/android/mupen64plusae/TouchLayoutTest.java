package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import paulscode.android.mupen64plusae.input.map.VisibleTouchMap;
import paulscode.android.mupen64plusae.persistent.AppData;
import paulscode.android.mupen64plusae.persistent.ConfigFile;
import paulscode.android.mupen64plusae.persistent.GlobalPrefs;
import paulscode.android.mupen64plusae.profile.TouchscreenProfileActivity;

/** Moves buttons in the real layout editor, held upright and sideways */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-port-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class TouchLayoutTest {
    private static final String LANDSCAPE = "w891dp-h411dp-land-night-xxhdpi";
    private static final String PORTRAIT = "w411dp-h891dp-port-night-xxhdpi";
    private final Context context = RuntimeEnvironment.getApplication();
    private String file;

    @Before
    public void createProfile() throws Exception {
        TestLibrary.create(context);
        AppData appData = new AppData(context);
        file = new GlobalPrefs(context, appData).touchscreenProfiles_cfg;
        new java.io.File(file).getParentFile().mkdirs();
        ConfigFile custom = new ConfigFile(file);
        ConfigFile.ConfigSection everything = appData.GetTouchscreenProfilesConfig().get("Everything");
        for (String key : everything.keySet()) custom.put("Mine", key, everything.get(key));
        custom.save();
    }

    private String saved(String key) {
        return new ConfigFile(file).get("Mine", key);
    }

    private ActivityController<TouchscreenProfileActivity> open(String qualifiers) throws Exception {
        RuntimeEnvironment.setQualifiers(qualifiers);
        ActivityController<TouchscreenProfileActivity> editor = Robolectric.buildActivity(TouchscreenProfileActivity.class,
                new Intent().putExtra(ActivityHelper.Keys.PROFILE_NAME, "Mine")).setup();
        TestLibrary.settle();
        return editor;
    }

    private static void touch(View view, int action, int x, int y) {
        MotionEvent event = MotionEvent.obtain(0, 0, action, x, y, 0);
        view.dispatchTouchEvent(event);
        event.recycle();
    }

    /** Drags Start by a fifth of the screen to the left */
    private static void dragStart(TouchscreenProfileActivity editor) {
        View overlay = editor.findViewById(R.id.gameOverlay);
        VisibleTouchMap map = ReflectionHelpers.getField(editor, "mTouchscreenMap");
        Rect start = map.getButtonFrame("buttonS");
        touch(overlay, MotionEvent.ACTION_DOWN, start.centerX(), start.centerY());
        touch(overlay, MotionEvent.ACTION_MOVE, start.centerX() - overlay.getWidth() / 5, start.centerY());
        touch(overlay, MotionEvent.ACTION_UP, start.centerX() - overlay.getWidth() / 5, start.centerY());
    }

    @Test
    public void portraitHasItsOwnLayoutOnceChanged() throws Exception {
        ActivityController<TouchscreenProfileActivity> editor = open(PORTRAIT);
        Screenshots.save(editor.get(), "touch-layout-portrait-before");
        dragStart(editor.get());
        Screenshots.save(editor.get(), "touch-layout-portrait");
        editor.pause().stop().destroy();
        assertEquals("50", saved("buttonS-x"));
        String portrait = saved("portrait-buttonS-x");
        assertNotEquals("50", portrait);
        assertEquals(saved("groupC-x"), saved("portrait-groupC-x"));

        // Changing landscape afterwards leaves portrait alone
        editor = open(LANDSCAPE);
        dragStart(editor.get());
        Screenshots.save(editor.get(), "touch-layout-landscape");
        editor.pause().stop().destroy();
        assertNotEquals("50", saved("buttonS-x"));
        assertEquals(portrait, saved("portrait-buttonS-x"));
    }

    @Test
    public void lookingAtPortraitChangesNothing() throws Exception {
        open(PORTRAIT).pause().stop().destroy();
        assertEquals(null, saved("portraitLayout"));
        ActivityController<TouchscreenProfileActivity> editor = open(LANDSCAPE);
        dragStart(editor.get());
        editor.pause().stop().destroy();
        assertNotEquals("50", saved("buttonS-x"));
        assertEquals(null, saved("portrait-buttonS-x"));
    }

    @Test
    public void theMenuTurnsTheEditorToTheOtherLayout() throws Exception {
        TouchscreenProfileActivity editor = open(PORTRAIT).get();
        View overlay = editor.findViewById(R.id.gameOverlay);
        // Between the controls
        touch(overlay, MotionEvent.ACTION_DOWN, overlay.getWidth() / 2, overlay.getHeight() / 2);
        TestLibrary.settle();
        androidx.fragment.app.DialogFragment menu = (androidx.fragment.app.DialogFragment)
                editor.getSupportFragmentManager().getFragments().get(0);
        View window = menu.getDialog().getWindow().getDecorView();
        MenuListView list = find(window);
        assertEquals("Edit landscape layout", list.getMenu().findItem(R.id.menuItem_switchLayout).getTitle().toString());
        editor.onDialogMenuItemSelected(0, list.getMenu().findItem(R.id.menuItem_switchLayout));
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, editor.getRequestedOrientation());
    }

    private static MenuListView find(View view) {
        if (view instanceof MenuListView) return (MenuListView) view;
        if (view instanceof android.view.ViewGroup) {
            for (int i = 0; i < ((android.view.ViewGroup) view).getChildCount(); i++) {
                MenuListView found = find(((android.view.ViewGroup) view).getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }
}
