package io.github.hiruna_e46.imoladeck.diag

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20

/**
 * Reads GL_VENDOR / GL_RENDERER / GL_VERSION through a throwaway 1x1 pbuffer context.
 * glGetString needs a current context. Call off the main thread; the result is cached.
 * The default EGLDisplay is shared with HWUI in this process, so we never call eglTerminate.
 */
object GpuInfo {
    class Gl(val vendor: String, val renderer: String, val version: String)

    @Volatile private var cached: Gl? = null

    @Volatile private var tried = false

    @Synchronized
    fun query(): Gl? {
        if (tried) return cached
        tried = true
        cached = try {
            probe()
        } catch (_: Throwable) {
            null
        }
        return cached
    }

    private fun probe(): Gl? {
        val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (dpy == EGL14.EGL_NO_DISPLAY) return null
        val ver = IntArray(2)
        if (!EGL14.eglInitialize(dpy, ver, 0, ver, 1)) return null
        val attrs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val num = IntArray(1)
        if (!EGL14.eglChooseConfig(dpy, attrs, 0, configs, 0, 1, num, 0) || num[0] == 0) return null
        val config = configs[0] ?: return null
        val ctx = EGL14.eglCreateContext(
            dpy,
            config,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0,
        )
        if (ctx == EGL14.EGL_NO_CONTEXT) return null
        val surf = EGL14.eglCreatePbufferSurface(dpy, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        try {
            if (surf == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) return null
            return Gl(
                vendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: "?",
                renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "?",
                version = GLES20.glGetString(GLES20.GL_VERSION) ?: "?",
            )
        } finally {
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, surf)
            EGL14.eglDestroyContext(dpy, ctx)
            EGL14.eglReleaseThread()
        }
    }
}
