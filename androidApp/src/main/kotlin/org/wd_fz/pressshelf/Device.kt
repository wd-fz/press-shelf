package org.wd_fz.pressshelf

import android.app.Activity
import android.app.job.*
import android.content.*
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.*
import kotlinx.coroutines.*
import java.io.File
import java.io.ByteArrayInputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

private const val REFRESH_JOB_ID = 71
private val Preferences.shouldSchedule get() = background && online && interval > 0

internal fun Context.scheduleRefresh(prefs: Preferences): Boolean {
    // Some systems refuse a job via RESULT_FAILURE, others throw inside the
    // binder call. Either can also happen when reopening a saved configuration.
    return try {
        val scheduler = getSystemService(JobScheduler::class.java) ?: return !prefs.shouldSchedule
        val pending = scheduler.getPendingJob(REFRESH_JOB_ID)
        if (prefs.shouldSchedule) {
            val interval = prefs.interval * 3600_000L
            if (pending?.intervalMillis == interval) return true
            val job = JobInfo.Builder(REFRESH_JOB_ID, ComponentName(this, IndexJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresBatteryNotLow(true)
                .setPeriodic(interval)
                .build()
            scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
        } else {
            if (pending != null) scheduler.cancel(REFRESH_JOB_ID)
            true
        }
    } catch (_: RuntimeException) {
        false
    }
}

internal fun Context.syncBackgroundRefresh(shelf: Workspace) {
    val prefs = shelf.prefs
    if (!scheduleRefresh(prefs) && prefs.shouldSchedule) {
        shelf.configure(prefs.copy(background = false))
        shelf.notify("Android could not schedule background refresh. You can still refresh manually.", true)
    }
}

class IndexJob : JobService() {
    private var task: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        task = CoroutineScope(Dispatchers.IO).launch {
            try {
                Library.open(File(noBackupFilesDir, "library.db").absolutePath).use { db ->
                    val prefs = db.preferences()
                    if (prefs.shouldSchedule) {
                        Refresh().use { it.run(db, nowMillis() - prefs.interval * 3600_000L) }
                        db.expire(prefs.retention)
                    }
                }
                jobFinished(params, false)
            } catch (_: Exception) { if (isActive) jobFinished(params, true) }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        task?.cancel()
        return true
    }
}

internal fun Context.credential(value: String?): String {
    val alias = "pressshelf.brave"
    val store = getSharedPreferences("private", Context.MODE_PRIVATE)
    if (value == "") {
        check(store.edit().remove(alias).commit())
        return ""
    }
    if (value == null && !store.contains(alias)) return ""
    val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val key = keys.getKey(alias, null) ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        generateKey()
    }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    if (value != null) {
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val data = cipher.iv + cipher.doFinal(value.encodeToByteArray())
        check(store.edit().putString(alias, Base64.encodeToString(data, Base64.NO_WRAP)).commit())
        return ""
    }
    val data = Base64.decode(store.getString(alias, ""), Base64.NO_WRAP)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
    return cipher.doFinal(data, 12, data.size - 12).decodeToString()
}

class PublisherActivity : Activity() {
    private var reader: WebView? = null
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val url = intent.data ?: return finish()
        if (url.scheme != "https" || url.host == null || url.userInfo != null) return finish()
        try {
            val view = WebView(this)
            reader = view
            view.settings.apply {
                allowFileAccess = false
                allowContentAccess = false
                javaScriptEnabled = false
                domStorageEnabled = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                safeBrowsingEnabled = true
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
            view.setDownloadListener { _, _, _, _, _ -> }
            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    request.url.scheme != "https" || request.url.host != url.host || request.url.userInfo != null
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    if (request.url.scheme == "https") null else WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(byteArrayOf()))
            }
            view.setOnApplyWindowInsetsListener { v, bars ->
                @Suppress("DEPRECATION")
                v.setPadding(bars.systemWindowInsetLeft, bars.systemWindowInsetTop, bars.systemWindowInsetRight, bars.systemWindowInsetBottom)
                bars
            }
            setContentView(view)
            view.loadUrl(url.toString())
        } catch (_: RuntimeException) {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, url)) }
            finish()
        }
    }
    override fun onDestroy() {
        reader?.destroy()
        super.onDestroy()
    }
}
