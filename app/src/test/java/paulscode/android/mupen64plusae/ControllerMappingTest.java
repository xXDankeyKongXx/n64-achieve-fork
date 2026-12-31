package paulscode.android.mupen64plusae;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.view.KeyEvent;

import com.google.android.material.tabs.TabLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import paulscode.android.mupen64plusae.input.AbstractController;
import paulscode.android.mupen64plusae.input.PeripheralController;
import paulscode.android.mupen64plusae.input.map.InputMap;
import paulscode.android.mupen64plusae.input.map.PlayerMap;
import paulscode.android.mupen64plusae.jni.CoreFragment;
import paulscode.android.mupen64plusae.persistent.AppData;
import paulscode.android.mupen64plusae.persistent.ConfigFile;
import paulscode.android.mupen64plusae.persistent.GlobalPrefs;
import paulscode.android.mupen64plusae.profile.ControllerProfile;
import paulscode.android.mupen64plusae.profile.ControllerProfileActivityBigScreen;

/** Physical controllers with their own buttons for portrait */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, application = Application.class, qualifiers = "w411dp-h891dp-port-night-xxhdpi",
        shadows = ShadowCoreInterface.class, instrumentedPackages = "paulscode.android.mupen64plusae.jni")
public class ControllerMappingTest {
    private static final int A = AbstractController.BTN_A;
    private static final int B = AbstractController.BTN_B;

    private final Context context = RuntimeEnvironment.getApplication();
    private String file;

    @Before
    public void createProfile() throws Exception {
        TestLibrary.create(context);
        file = new GlobalPrefs(context, new AppData(context)).controllerProfiles_cfg;
        new java.io.File(file).getParentFile().mkdirs();
        InputMap map = new InputMap();
        map.map(KeyEvent.KEYCODE_BUTTON_A, A);
        map.map(KeyEvent.KEYCODE_BUTTON_X, B);
        ConfigFile custom = new ConfigFile(file);
        custom.put("Mine", "map", map.serialize());
        custom.save();
    }

    private ControllerProfile saved() {
        return new ControllerProfile(false, new ConfigFile(file).get("Mine"));
    }

    private int command(boolean portrait, int key) {
        return saved().getMap(portrait).get(key);
    }

    private static ActivityController<ControllerProfileActivityBigScreen> open() throws Exception {
        ActivityController<ControllerProfileActivityBigScreen> editor = Robolectric.buildActivity(
                ControllerProfileActivityBigScreen.class,
                new Intent().putExtra(ActivityHelper.Keys.PROFILE_NAME, "Mine")).setup();
        TestLibrary.settle();
        return editor;
    }

    private static void tab(ControllerProfileActivityBigScreen editor, int tab) throws Exception {
        TabLayout tabs = editor.findViewById(R.id.orientationTabs);
        tabs.selectTab(tabs.getTabAt(tab));
        TestLibrary.settle();
    }

    /** Taps a control in the list and presses a button for it */
    private static void map(ControllerProfileActivityBigScreen editor, int command, int key) {
        int[] values = java.util.Arrays.stream(editor.getResources().getStringArray(R.array.inputMapActivity_values))
                .mapToInt(Integer::parseInt).toArray();
        for (int i = 0; i < values.length; i++) if (values[i] == command) editor.onItemClick(null, null, i, i);
        editor.onDialogClosed(key, 0, DialogInterface.BUTTON_POSITIVE);
    }

    @Test
    public void portraitFollowsLandscapeUntilChanged() throws Exception {
        ActivityController<ControllerProfileActivityBigScreen> editor = open();
        assertFalse(editor.get().findViewById(R.id.portraitHint).isShown());
        Screenshots.save(editor.get(), "controller-landscape");
        map(editor.get(), A, KeyEvent.KEYCODE_BUTTON_R1);
        tab(editor.get(), 1);
        assertTrue(editor.get().findViewById(R.id.portraitHint).isShown());
        Screenshots.save(editor.get(), "controller-portrait-before");
        editor.pause();
        assertFalse(saved().hasPortraitMap());
        assertEquals(A, command(true, KeyEvent.KEYCODE_BUTTON_R1));

        editor.resume();
        map(editor.get(), B, KeyEvent.KEYCODE_BUTTON_A);
        assertFalse(editor.get().findViewById(R.id.portraitHint).isShown());
        Screenshots.save(editor.get(), "controller-portrait");
        tab(editor.get(), 0);
        map(editor.get(), A, KeyEvent.KEYCODE_BUTTON_Y);
        editor.pause();
        assertEquals(A, command(false, KeyEvent.KEYCODE_BUTTON_A));
        assertEquals(B, command(true, KeyEvent.KEYCODE_BUTTON_A));
        assertEquals(A, command(false, KeyEvent.KEYCODE_BUTTON_Y));
        assertEquals(InputMap.UNMAPPED, command(true, KeyEvent.KEYCODE_BUTTON_Y));
    }

    @Test
    public void portraitCanGoBackToTheLandscapeButtons() throws Exception {
        ActivityController<ControllerProfileActivityBigScreen> editor = open();
        tab(editor.get(), 1);
        map(editor.get(), B, KeyEvent.KEYCODE_BUTTON_A);
        editor.get().onPromptDialogClosed(1, DialogInterface.BUTTON_POSITIVE);
        assertTrue(editor.get().findViewById(R.id.portraitHint).isShown());
        editor.pause();
        assertEquals(A, command(true, KeyEvent.KEYCODE_BUTTON_A));
    }

    @Test
    public void turningThePhoneKeepsTheTab() throws Exception {
        ActivityController<ControllerProfileActivityBigScreen> editor = open();
        tab(editor.get(), 1);
        editor.recreate();
        TabLayout tabs = editor.get().findViewById(R.id.orientationTabs);
        assertEquals(1, tabs.getSelectedTabPosition());
        assertTrue(editor.get().findViewById(R.id.portraitHint).isShown());
        map(editor.get(), B, KeyEvent.KEYCODE_BUTTON_A);
        editor.pause();
        assertEquals(A, command(false, KeyEvent.KEYCODE_BUTTON_A));
        assertEquals(B, command(true, KeyEvent.KEYCODE_BUTTON_A));
    }

    /** Remembers what the game was last told */
    public static class Core extends CoreFragment {
        boolean[] buttons;
        double axisX;
        boolean fast;

        @Override public void setControllerState(int player, boolean[] state, double x, double y, boolean digital) {
            buttons = state.clone();
            axisX = x;
        }

        @Override public void fastForward(boolean pressed) {
            fast = pressed;
        }
    }

    @Test
    public void turningThePhoneLetsGoOfWhatIsHeld() {
        InputMap map = new InputMap();
        map.map(KeyEvent.KEYCODE_BUTTON_A, A);
        map.map(KeyEvent.KEYCODE_DPAD_RIGHT, InputMap.AXIS_R);
        map.map(KeyEvent.KEYCODE_BUTTON_R1, InputMap.FUNC_FAST_FORWARD);
        Core core = new Core();
        PeripheralController controller = new PeripheralController(core, null, null, "", 1, new PlayerMap(), map,
                false, 0, 100, 100, false, null, null, null);
        for (int key : new int[] {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_R1}) {
            controller.onInput(key, 1, 1, 0, 0);
        }
        assertTrue(core.buttons[A]);
        assertEquals(1, core.axisX, 0);
        assertTrue(core.fast);
        controller.releaseAll();
        assertFalse(core.buttons[A]);
        assertEquals(0, core.axisX, 0);
        assertFalse(core.fast);
    }
}
