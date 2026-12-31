#include <GL/EGLLoader.h>
#include "ae_bridge.h"
#include "achievements.h"
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <string.h>
#include <stdio.h>
#include <time.h>
#include <zstd.h>
#include <math.h>
#include <mutex>
#include <pthread.h>
#include <thread>
#include <unistd.h>
#include <dlfcn.h>
#include <m64p_frontend.h>
#include <m64p_debugger.h>

EGLDisplay display = EGL_NO_DISPLAY;
EGLConfig config;
EGLContext context = EGL_NO_CONTEXT;
EGLSurface surface = EGL_NO_SURFACE;
ANativeWindow* native_window = nullptr;
std::mutex nativeWindowAccess;
int isGLES2 = 1;
bool new_surface = false;
int FPSRecalcPeriod = 0;
uint32_t frameCount = 0;
int64_t oldTime;
int vsync = 0;
int oldVsync = 1;
bool isPaused = false;
static bool surfaceWaitCancelled = false;
static bool detachOnQuitCore = false;
static pthread_t attachedFpsThread;

m64p_dynlib_handle CoreHandle = NULL;
ptr_CoreOverrideVidExt  CoreOverrideVidExt = NULL;
ptr_DebugMemGetPointer  DebugMemGetPointer = NULL;

void (*fpsCounterCallback)(int);


EGLint const defaultAttributeList[] = {
        EGL_BUFFER_SIZE, 0,
        EGL_BLUE_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_RED_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_DEPTH_SIZE, 16,
        EGL_SAMPLE_BUFFERS, 0,
        EGL_SAMPLES, 0,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_NONE
};

EGLint const defaultContextAttribs[] = {
        EGL_CONTEXT_MAJOR_VERSION_KHR, 2,
        EGL_CONTEXT_MINOR_VERSION_KHR, 0,
        EGL_NONE
};

EGLint const defaultGlEs3ContextAttribs[] = {
		EGL_CONTEXT_CLIENT_VERSION, 3,
		EGL_NONE
};

EGLint const defaultGlEsContextAttribs[] = {
		EGL_CONTEXT_CLIENT_VERSION, 2,
		EGL_NONE
};

EGLint const defaultWindowAttribs[] = {
        EGL_RENDER_BUFFER, EGL_BACK_BUFFER,
        EGL_NONE
};

EGLint attribList[sizeof(defaultAttributeList) / sizeof(EGLint)];
EGLint windowAttribList[sizeof(defaultWindowAttribs) / sizeof(EGLint)];
EGLint contextAttribs[sizeof(defaultContextAttribs) / sizeof(EGLint)];

size_t FindIndex( const EGLint a[], size_t size, int value )
{
    size_t index = 0;

    while ( index < (size/sizeof(EGLint)) && a[index] != value ) ++index;

    return ( index == (size/sizeof(EGLint)) ? -1 : index );
}


JavaVM* mJavaVM;

// Library init
extern jint JNI_OnLoad(JavaVM* vm, void* reserved)
{
	mJavaVM = vm;
	return JNI_VERSION_1_6;
}

extern DECLSPEC m64p_error VidExtFuncInit()
{
	std::unique_lock<std::mutex> guard(nativeWindowAccess);

    frameCount = 0;
    struct timespec spec;
    clock_gettime(CLOCK_MONOTONIC, &spec);
    oldTime = (int64_t) spec.tv_sec * 1000000000LL + spec.tv_nsec;
    isPaused = false;
    isGLES2 = 1;
    oldVsync = 1;
    surfaceWaitCancelled = false;
    surface = EGL_NO_SURFACE;
    context = EGL_NO_CONTEXT;
    display = EGL_NO_DISPLAY;
    memcpy(attribList, defaultAttributeList, sizeof(defaultAttributeList));
    memcpy(windowAttribList, defaultWindowAttribs, sizeof(defaultWindowAttribs));
    memcpy(contextAttribs, defaultContextAttribs, sizeof(defaultContextAttribs));

    if ((display = eglGetDisplay(EGL_DEFAULT_DISPLAY)) == EGL_NO_DISPLAY) {
        LOGE("eglGetDisplay() returned error %d", eglGetError());
        return M64ERR_INVALID_STATE;
    }
    if (!eglInitialize(display, 0, 0)) {
        LOGE("eglInitialize() returned error %d", eglGetError());
        return M64ERR_INVALID_STATE;
    }

    return M64ERR_SUCCESS;
}

extern DECLSPEC m64p_error VidExtFuncListModes(m64p_2d_size *SizeArray, int *NumSizes)
{
    return M64ERR_SUCCESS;
}


extern DECLSPEC m64p_error VidExtFuncListRates(m64p_2d_size, int *, int *)
{
	return M64ERR_SUCCESS;
}

extern DECLSPEC m64p_error VidExtFuncSetMode(int Width, int Height, int BitsPerPixel, int ScreenMode, int Flags)
{
	{
		std::unique_lock<std::mutex> guard(nativeWindowAccess);

		EGLint num_config;
		if (!eglChooseConfig(display, attribList, &config, 1, &num_config)) {
			LOGE("eglChooseConfig() returned error %d", eglGetError());
			return M64ERR_INVALID_STATE;
		}
		if (num_config == 0) {
			//Try to fallback to GLES context
			eglBindAPI(EGL_OPENGL_ES_API);
			attribList[FindIndex(attribList, sizeof(attribList), EGL_RENDERABLE_TYPE) + 1] = EGL_OPENGL_ES2_BIT;
			if (!eglChooseConfig(display, attribList, &config, 1, &num_config)) {
				LOGE("eglChooseConfig() returned error %d", eglGetError());
				return M64ERR_INVALID_STATE;
			}
		}

		if (!(context = eglCreateContext(display, config, EGL_NO_CONTEXT, contextAttribs))) {
			// If creating the context failed (e.g., GLideN64/ParaLLEl request OpenGL 3.3 core),
			// try creating a GLES 3 context first, then fall back to GLES 2.
			size_t rtIdx = FindIndex(attribList, sizeof(attribList), EGL_RENDERABLE_TYPE);
			if (rtIdx != static_cast<size_t>(-1)) {
				EGLint origRt = attribList[rtIdx + 1];
				attribList[rtIdx + 1] = EGL_OPENGL_ES3_BIT;
				EGLConfig es3Config = nullptr;
				EGLint es3NumConfig = 0;
				if (eglChooseConfig(display, attribList, &es3Config, 1, &es3NumConfig) && es3NumConfig > 0) {
					context = eglCreateContext(display, es3Config, EGL_NO_CONTEXT, defaultGlEs3ContextAttribs);
					if (context != EGL_NO_CONTEXT) {
						config = es3Config;
					}
				}
				if (context == EGL_NO_CONTEXT) {
					attribList[rtIdx + 1] = origRt;
				}
			}
			if (context == EGL_NO_CONTEXT &&
				!(context = eglCreateContext(display, config, EGL_NO_CONTEXT, defaultGlEs3ContextAttribs)) &&
				!(context = eglCreateContext(display, config, EGL_NO_CONTEXT, defaultGlEsContextAttribs))) {
				LOGE("eglCreateContext() returned error %d", eglGetError());
				return M64ERR_INVALID_STATE;
			}
		}
	}

	// Wait for the native window to be set before continuing
	for (int waitAttempts = 0; waitAttempts < 5000; ++waitAttempts) {
		{
			std::unique_lock<std::mutex> guard(nativeWindowAccess);
			if (native_window != nullptr) {
				break;
			}
			if (surfaceWaitCancelled) {
				LOGW("VidExtFuncSetMode: Aborting wait for native window due to shutdown");
				return M64ERR_INVALID_STATE;
			}
		}
		usleep(1000);
	}

	{
		std::unique_lock<std::mutex> guard(nativeWindowAccess);
		if(new_surface && native_window != nullptr)
		{
			LOGI("VidExtFuncSetMode: Initializing surface");

			if (!(surface = eglCreateWindowSurface(display, config, (EGLNativeWindowType)native_window, windowAttribList)))
			{
				LOGE("eglCreateWindowSurface() returned error %d", eglGetError());
				return M64ERR_INVALID_STATE;
			}

			if (!eglMakeCurrent(display, surface, surface, context))
			{
				LOGE("eglMakeCurrent() returned error %d", eglGetError());
				return M64ERR_INVALID_STATE;
			}

			new_surface = false;
		} else {
			LOGE("VidExtFuncSetMode called before surface has been set");
			return M64ERR_INVALID_STATE;
		}

		EGLLoader::loadEGLFunctions();

		const char * strVersion = reinterpret_cast<const char*>(g_glGetString(GL_VERSION));
		LOGI("VidExtFuncSetMode: GL_VERSION=%s", strVersion ? strVersion : "(null)");
		isGLES2 = strVersion != nullptr && strstr(strVersion, "OpenGL ES 2") != nullptr;
	}

    return M64ERR_SUCCESS;
}

extern DECLSPEC m64p_error VidExtFuncSetModeWithRate(int, int, int, int, int, int)
{
	return M64ERR_SUCCESS;
}

extern DECLSPEC m64p_error VidExtFuncSetCaption(const char *Title)
{
    return M64ERR_SUCCESS;
}

extern DECLSPEC m64p_error VidExtFuncToggleFS()
{
    return M64ERR_SUCCESS;
}

extern DECLSPEC m64p_error VidExtFuncResizeWindow(int Width, int Height)
{
    return M64ERR_SUCCESS;
}

extern DECLSPEC m64p_function VidExtFuncGLGetProc(const char* Proc)
{
    return reinterpret_cast<m64p_function>(eglGetProcAddress(Proc));
}

extern DECLSPEC m64p_error VidExtFuncGLSetAttr(m64p_GLattr Attr, int Value)
{
	std::unique_lock<std::mutex> guard(nativeWindowAccess);

    int my_index;
    switch (Attr) {
        case M64P_GL_DOUBLEBUFFER:
            my_index = FindIndex(windowAttribList, sizeof(windowAttribList), EGL_RENDER_BUFFER);
            if (Value == 0)
                windowAttribList[my_index + 1] = EGL_SINGLE_BUFFER;
            else
                windowAttribList[my_index + 1] = EGL_BACK_BUFFER;
            break;
        case M64P_GL_BUFFER_SIZE:
            my_index = FindIndex(attribList, sizeof(attribList), EGL_BUFFER_SIZE);
            attribList[my_index + 1] = Value;
            break;
        case M64P_GL_DEPTH_SIZE:
            my_index = FindIndex(attribList, sizeof(attribList), EGL_DEPTH_SIZE);
            attribList[my_index + 1] = Value;
            break;
        case M64P_GL_RED_SIZE:
            my_index = FindIndex(attribList, sizeof(attribList), EGL_RED_SIZE);
            attribList[my_index + 1] = Value;
            break;
        case M64P_GL_GREEN_SIZE:
            my_index = FindIndex(attribList, sizeof(attribList), EGL_GREEN_SIZE);
            attribList[my_index + 1] = Value;
            break;
        case M64P_GL_BLUE_SIZE:
            my_index = FindIndex(attribList, sizeof(attribList), EGL_BLUE_SIZE);
            attribList[my_index + 1] = Value;
            break;
        case M64P_GL_ALPHA_SIZE:
            my_index = FindIndex(attribList, sizeof(attribList), EGL_ALPHA_SIZE);
            attribList[my_index + 1] = Value;
            break;
        case M64P_GL_SWAP_CONTROL:
            break;
        case M64P_GL_MULTISAMPLEBUFFERS:
            my_index = FindIndex(attribList, sizeof(attribList), EGL_SAMPLE_BUFFERS);
            attribList[my_index + 1] = Value;
            break;
        case M64P_GL_MULTISAMPLESAMPLES:
            my_index = FindIndex(attribList, sizeof(attribList), EGL_SAMPLES);
            attribList[my_index + 1] = Value;
            break;
        case M64P_GL_CONTEXT_MAJOR_VERSION:
            my_index = FindIndex(contextAttribs, sizeof(contextAttribs), EGL_CONTEXT_MAJOR_VERSION_KHR);
            contextAttribs[my_index + 1]= Value;
            break;
        case M64P_GL_CONTEXT_MINOR_VERSION:
            my_index = FindIndex(contextAttribs, sizeof(contextAttribs), EGL_CONTEXT_MINOR_VERSION_KHR);
            contextAttribs[my_index + 1]= Value;
            break;
        case M64P_GL_CONTEXT_PROFILE_MASK:
            switch (Value) {
                case M64P_GL_CONTEXT_PROFILE_ES:
                    eglBindAPI(EGL_OPENGL_ES_API);
                    my_index = FindIndex(attribList, sizeof(attribList), EGL_RENDERABLE_TYPE);
                    //attribList[my_index + 1] = EGL_OPENGL_ES2_BIT;
                    attribList[my_index + 1] = EGL_OPENGL_ES3_BIT;
                    break;
                case M64P_GL_CONTEXT_PROFILE_CORE:
                case M64P_GL_CONTEXT_PROFILE_COMPATIBILITY:
                    if (eglBindAPI(EGL_OPENGL_API)) {
                        my_index = FindIndex(attribList, sizeof(attribList), EGL_RENDERABLE_TYPE);
                        attribList[my_index + 1] = EGL_OPENGL_BIT;
                    }
                    break;
            }
            break;
    }
    return M64ERR_SUCCESS;
}

extern DECLSPEC m64p_error VidExtFuncGLGetAttr(m64p_GLattr Attr, int *pValue)
{
	std::unique_lock<std::mutex> guard(nativeWindowAccess);

    int value;
    switch (Attr) {
        case M64P_GL_DOUBLEBUFFER:
            eglQueryContext(display, context, EGL_RENDER_BUFFER, &value);
            if (value == EGL_SINGLE_BUFFER)
                *pValue = 0;
            else
                *pValue = 1;
            break;
        case M64P_GL_BUFFER_SIZE:
            eglGetConfigAttrib(display, config, EGL_BUFFER_SIZE, pValue);
            break;
        case M64P_GL_DEPTH_SIZE:
            eglGetConfigAttrib(display, config, EGL_DEPTH_SIZE, pValue);
            break;
        case M64P_GL_RED_SIZE:
            eglGetConfigAttrib(display, config, EGL_RED_SIZE, pValue);
            break;
        case M64P_GL_GREEN_SIZE:
            eglGetConfigAttrib(display, config, EGL_GREEN_SIZE, pValue);
            break;
        case M64P_GL_BLUE_SIZE:
            eglGetConfigAttrib(display, config, EGL_BLUE_SIZE, pValue);
            break;
        case M64P_GL_ALPHA_SIZE:
            eglGetConfigAttrib(display, config, EGL_ALPHA_SIZE, pValue);
            break;
        case M64P_GL_SWAP_CONTROL:
            break;
        case M64P_GL_MULTISAMPLEBUFFERS:
            eglGetConfigAttrib(display, config, EGL_SAMPLE_BUFFERS, pValue);
            break;
        case M64P_GL_MULTISAMPLESAMPLES:
            eglGetConfigAttrib(display, config, EGL_SAMPLES, pValue);
            break;
        case M64P_GL_CONTEXT_MAJOR_VERSION:
            if (!isGLES2)
                g_glGetIntegerv(GL_MAJOR_VERSION, pValue);
            else
                *pValue = 2;
            break;
        case M64P_GL_CONTEXT_MINOR_VERSION:
            if (!isGLES2)
                g_glGetIntegerv(GL_MINOR_VERSION, pValue);
            else
                *pValue = 0;
            break;
        case M64P_GL_CONTEXT_PROFILE_MASK:
            eglQueryContext(display, context, EGL_CONTEXT_CLIENT_TYPE, &value);
            if (value != EGL_OPENGL_ES_API) {
                g_glGetIntegerv(GL_CONTEXT_PROFILE_MASK, &value);
                if (value == GL_CONTEXT_CORE_PROFILE_BIT)
                    *pValue = M64P_GL_CONTEXT_PROFILE_CORE;
                else
                    *pValue = M64P_GL_CONTEXT_PROFILE_COMPATIBILITY;
            } else
                *pValue = M64P_GL_CONTEXT_PROFILE_ES;
            break;
    }
    return M64ERR_SUCCESS;
}

extern "C" DECLSPEC void registerFpsCounterCallback(void (*callback)(int))
{
	fpsCounterCallback = callback;
}

void FPSCounter(int fps)
{
	JNIEnv *env;
	if (mJavaVM->GetEnv((void**) &env, JNI_VERSION_1_6) != JNI_OK) {
		if (mJavaVM->AttachCurrentThread(&env, nullptr) == JNI_OK) {
			attachedFpsThread = pthread_self();
			detachOnQuitCore = true;
		}
		return;
	}

	if (fpsCounterCallback) {
		fpsCounterCallback(fps);
	}
}

extern DECLSPEC m64p_error VidExtFuncGLSwapBuf()
{
	std::unique_lock<std::mutex> guard(nativeWindowAccess);

	if(native_window != nullptr && display != EGL_NO_DISPLAY)
	{
		if (new_surface) {

			new_surface = false;

			LOGI("VidExtFuncGLSwapBuf: New surface has been detected");

			// Unbind and destroy any previous surface before creating a new one
			if (!eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)) {
				LOGE("eglMakeCurrent() returned error %d", eglGetError());
				return M64ERR_INVALID_STATE;
			}

			if (surface != EGL_NO_SURFACE) {
				eglDestroySurface(display, surface);
				surface = EGL_NO_SURFACE;
			}

			if (!(surface = eglCreateWindowSurface(display, config, (EGLNativeWindowType)native_window, windowAttribList))) {
				LOGE("eglCreateWindowSurface() returned error %d", eglGetError());
				return M64ERR_INVALID_STATE;
			}

			if (!eglMakeCurrent(display, surface, surface, context)) {
				LOGE("eglMakeCurrent() returned error %d", eglGetError());
				return M64ERR_INVALID_STATE;
			}

			eglSwapInterval(display, vsync);
		}

		if(surface != EGL_NO_SURFACE)
		{
			if (vsync != oldVsync) {
				eglSwapInterval(display, vsync);
				oldVsync = vsync;
			}

			if (!isPaused) {
				eglSwapBuffers(display, surface);
			}
		}
	}

	if (!isPaused && DebugMemGetPointer != NULL)
		achievementsFrame((const uint8_t*) DebugMemGetPointer(M64P_DBG_PTR_RDRAM));

	if (FPSRecalcPeriod > 0) {
		frameCount++;
		if (frameCount >= FPSRecalcPeriod) {
			struct timespec spec;
			clock_gettime(CLOCK_MONOTONIC, &spec);
			int64_t currentTime = (int64_t) spec.tv_sec * 1000000000LL + spec.tv_nsec;
			float fFPS = ((float) frameCount / (float) (currentTime - oldTime)) * 1000000000.0f;
			FPSCounter(lround(fFPS));
			frameCount = 0;
			oldTime = currentTime;
		}
	}

    return M64ERR_SUCCESS;
}

extern "C" DECLSPEC void setNativeWindow(JNIEnv* env, jobject native_surface)
{
	std::unique_lock<std::mutex> guard(nativeWindowAccess);

	LOGI("setNativeWindow: New surface has been set");

	if (native_window != nullptr) {
		ANativeWindow_release(native_window);
		native_window = nullptr;
	}

	native_window = ANativeWindow_fromSurface(env, native_surface);
	new_surface = (native_window != nullptr);
	surfaceWaitCancelled = false;
}

extern "C" DECLSPEC void unsetNativeWindow(void)
{
	std::unique_lock<std::mutex> guard(nativeWindowAccess);

	LOGI("unsetNativeWindow: Native window has been unset");
	surfaceWaitCancelled = true;

	if(native_window != nullptr)
	{
		ANativeWindow_release(native_window);
		native_window = nullptr;

		//sleep for 50 ms to allow all queued swap buffer calls to finish
		usleep(50000);
	}
}

extern "C" DECLSPEC void emuDestroySurface(void)
{
	LOGI("emuDestroySurface: Deleting surface");

	std::unique_lock<std::mutex> guard(nativeWindowAccess);
	surfaceWaitCancelled = true;

	if(native_window != nullptr)
	{
		ANativeWindow_release(native_window);
		native_window = nullptr;

		//sleep for 50 ms to allow all queued swap buffer calls to finish
		usleep(50000);
	}

	// Only destroy the EGLSurface if it is not currently bound on another thread.
	// When called from the main thread during shutdown, VidExtFuncQuit() on the
	// emulation thread will unbind and destroy the surface safely.
	if (display != EGL_NO_DISPLAY && surface != EGL_NO_SURFACE &&
	    (context == EGL_NO_CONTEXT || eglGetCurrentContext() == context)) {
		eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
		eglDestroySurface(display, surface);
		surface = EGL_NO_SURFACE;
	}
}

extern DECLSPEC m64p_error VidExtFuncQuit()
{
	std::unique_lock<std::mutex> guard(nativeWindowAccess);

	LOGI("VidExtFuncQuit");

	if (display != EGL_NO_DISPLAY) {
		eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);

		if (surface != EGL_NO_SURFACE) {
			eglDestroySurface(display, surface);
			surface = EGL_NO_SURFACE;
		}

		if (context != EGL_NO_CONTEXT) {
			eglDestroyContext(display, context);
			context = EGL_NO_CONTEXT;
		}

		// Do not call eglTerminate() on EGL_DEFAULT_DISPLAY: the default display is
		// process-global and shared with GameSurface, PixelBuffer, and Android HWUI.
		display = EGL_NO_DISPLAY;
	}

	if(native_window != nullptr) {
		ANativeWindow_release(native_window);
		native_window = nullptr;
	}

	new_surface = false;
	isPaused = false;
	oldVsync = 1;

	if (detachOnQuitCore && pthread_equal(pthread_self(), attachedFpsThread)) {
		detachOnQuitCore = false;
		JNIEnv *env = nullptr;
		if (mJavaVM != nullptr && mJavaVM->GetEnv((void**)&env, JNI_VERSION_1_6) == JNI_OK) {
			mJavaVM->DetachCurrentThread();
		}
	}

	return M64ERR_SUCCESS;
}

extern DECLSPEC uint32_t VidExtFuncGLGetDefaultFramebuffer(void)
{
    return 0;
}

extern DECLSPEC m64p_error VidExtFuncInitWithRenderMode(m64p_render_mode RenderMode)
{
    if (RenderMode == M64P_RENDER_VULKAN)
        return M64ERR_SUCCESS;
    return VidExtFuncInit();
}

extern DECLSPEC m64p_error VidExtFuncVKGetSurface(void** Surface, void* Instance)
{
    return M64ERR_UNSUPPORTED;
}

extern DECLSPEC m64p_error VidExtFuncVKGetInstanceExtensions(const char** Extensions[], uint32_t* NumExtensions)
{
    return M64ERR_UNSUPPORTED;
}

extern "C" DECLSPEC void FPSEnabled(int recalc)
{
    FPSRecalcPeriod = recalc;
}

extern DECLSPEC void vsyncEnabled(int enabled)
{
    //vsync = enabled;
}

extern DECLSPEC void pauseEmulator()
{
    isPaused = true;
}

extern DECLSPEC void resumeEmulator()
{
    isPaused = false;
}

extern "C" DECLSPEC void overrideAeVidExtFuncs(void)
{
	if (CoreHandle == NULL) {
		CoreHandle = dlopen("libmupen64plus-core.so", RTLD_NOW);
		if (CoreHandle != NULL) {
			CoreOverrideVidExt = (ptr_CoreOverrideVidExt) dlsym(CoreHandle, "CoreOverrideVidExt");
			DebugMemGetPointer = (ptr_DebugMemGetPointer) dlsym(CoreHandle, "DebugMemGetPointer");
		}
	}
	if (CoreOverrideVidExt != NULL) {
		CoreOverrideVidExt(&vidExtFunctions);
	}
}

void checkLibraryError(const char* message)
{
	const char* error = dlerror();
	if (error)
		LOGE("%s: %s", message, error);
}

extern "C" DECLSPEC void* loadLibrary(const char* libName)
{
	char path[256];
	sprintf(path, "lib%s.so", libName);
	void* handle = dlopen(path, RTLD_NOW);
	if (!handle)
		LOGE("Failed to load lib%s.so", libName);
	checkLibraryError(libName);

	return handle;
}

extern "C" DECLSPEC int unloadLibrary(void* handle, const char* libName)
{
	if (!handle)
		return 0;

	int code = dlclose(handle);
	if (code)
		LOGE("Failed to unload lib%s.so", libName);
	checkLibraryError(libName);
	return code;
}

extern "C" DECLSPEC int readZstdFilePrefix(const char* path, uint8_t* outBuf, int outLen)
{
	if (!path || !outBuf || outLen <= 0)
		return -1;

	FILE* fp = fopen(path, "rb");
	if (!fp)
		return -1;

	ZSTD_DStream* dstream = ZSTD_createDStream();
	if (!dstream) {
		fclose(fp);
		return -1;
	}

	size_t initResult = ZSTD_initDStream(dstream);
	if (ZSTD_isError(initResult)) {
		ZSTD_freeDStream(dstream);
		fclose(fp);
		return -1;
	}

	uint8_t inBuf[4096];
	ZSTD_outBuffer output = { outBuf, static_cast<size_t>(outLen), 0 };
	int result = -1;

	while (output.pos < output.size) {
		size_t bytesRead = fread(inBuf, 1, sizeof(inBuf), fp);
		if (bytesRead == 0)
			break;

		ZSTD_inBuffer input = { inBuf, bytesRead, 0 };
		while (input.pos < input.size && output.pos < output.size) {
			size_t ret = ZSTD_decompressStream(dstream, &output, &input);
			if (ZSTD_isError(ret)) {
				LOGE("readZstdFilePrefix: ZSTD_decompressStream error: %s", ZSTD_getErrorName(ret));
				ZSTD_freeDStream(dstream);
				fclose(fp);
				return -1;
			}
			if (ret == 0) {
				// End of frame reached
				break;
			}
		}
	}

	result = static_cast<int>(output.pos);
	ZSTD_freeDStream(dstream);
	fclose(fp);
	return result;
}
