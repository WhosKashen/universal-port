package com.universalport.device

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.opengl.EGL14
import android.opengl.GLES20
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.universalport.components.DeviceProfile

data class DeviceInfo(
    val abis: List<String>,
    val socModel: String?,
    val cpuCores: Int,
    val totalRamBytes: Long,
    val androidRelease: String,
    val androidApi: Int,
    val glVendor: String?,
    val glRenderer: String?,
    val glVersion: String?,
    val gpuVendor: String?,
    /** Vulkan API version from system features; null when Vulkan is not reported. */
    val vulkanVersion: String?,
    val freeStorageBytes: Long,
    val notes: List<String>,
) {
    fun toProfile() = DeviceProfile(abis, androidApi, gpuVendor, freeStorageBytes)
}

/** Reads real values from the running device. No device-name tables. */
object DeviceDetector {
    fun detect(ctx: Context): DeviceInfo {
        val notes = mutableListOf<String>()
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val gl = queryGl() ?: run { notes += "OpenGL ES strings could not be read (EGL context failed)"; null }
        val gpu = GpuVendor.fromGlStrings(gl?.first, gl?.second)
        if (gpu == null) notes += "GPU vendor not recognised; GPU-specific components stay 'Unknown'"
        notes += "Vulkan extension list is not read yet; only the system-reported Vulkan version is shown"
        val stat = StatFs(Environment.getDataDirectory().path)
        return DeviceInfo(
            abis = Build.SUPPORTED_ABIS.toList(),
            socModel = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.takeIf { it.isNotBlank() } else null,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamBytes = mem.totalMem,
            androidRelease = Build.VERSION.RELEASE,
            androidApi = Build.VERSION.SDK_INT,
            glVendor = gl?.first, glRenderer = gl?.second, glVersion = gl?.third,
            gpuVendor = gpu,
            vulkanVersion = vulkanVersion(ctx.packageManager),
            freeStorageBytes = stat.availableBytes,
            notes = notes,
        )
    }

    private fun vulkanVersion(pm: PackageManager): String? {
        val f = pm.systemAvailableFeatures.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
            ?: return null
        val v = f.version
        return "${(v shr 22) and 0x3FF}.${(v shr 12) and 0x3FF}.${v and 0xFFF}"
    }

    /** Creates a throwaway pbuffer GLES2 context to read driver strings. Returns (vendor, renderer, version). */
    private fun queryGl(): Triple<String?, String?, String?>? {
        val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (dpy == EGL14.EGL_NO_DISPLAY) return null
        val ver = IntArray(2)
        if (!EGL14.eglInitialize(dpy, ver, 0, ver, 1)) return null
        var ctx = EGL14.EGL_NO_CONTEXT
        var surf = EGL14.EGL_NO_SURFACE
        try {
            val cfgAttr = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE,
                EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE)
            val cfgs = arrayOfNulls<android.opengl.EGLConfig>(1)
            val n = IntArray(1)
            if (!EGL14.eglChooseConfig(dpy, cfgAttr, 0, cfgs, 0, 1, n, 0) || n[0] == 0) return null
            ctx = EGL14.eglCreateContext(dpy, cfgs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            surf = EGL14.eglCreatePbufferSurface(dpy, cfgs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
            if (!EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) return null
            return Triple(GLES20.glGetString(GLES20.GL_VENDOR), GLES20.glGetString(GLES20.GL_RENDERER),
                GLES20.glGetString(GLES20.GL_VERSION))
        } finally {
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, surf)
            if (ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, ctx)
            EGL14.eglTerminate(dpy)
        }
    }
}
