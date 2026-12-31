package paulscode.android.mupen64plusae;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Stands in for the emulator engine, which only runs on Android */
@Implements(className = "paulscode.android.mupen64plusae.jni.CoreInterface")
public class ShadowCoreInterface {
    @Implementation
    protected static void __staticInitializer__() {}

    @Implementation
    protected void __constructor__() {}
}
