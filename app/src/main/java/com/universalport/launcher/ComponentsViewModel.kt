package com.universalport.launcher

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.universalport.components.*
import com.universalport.device.DeviceDetector
import com.universalport.device.DeviceInfo
import com.universalport.settings.AppSettings
import com.universalport.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

class ComponentsViewModel(app: Application) : AndroidViewModel(app) {
    private val root = File(app.filesDir, "universalport")
    private val settingsStore = SettingsStore(app)
    private val logLines = mutableListOf<String>()
    private val installer: ComponentInstaller?
    private val service: ComponentService?
    private var catalog: List<ComponentManifest> = emptyList()
    @Volatile private var cancel = false

    var settings by mutableStateOf(settingsStore.load()); private set
    var device by mutableStateOf<DeviceInfo?>(null); private set
    var rows by mutableStateOf<List<ComponentRow>>(emptyList()); private set
    var message by mutableStateOf<String?>(null); private set
    var spikeResult by mutableStateOf<String?>(null); private set
    var busyId by mutableStateOf<String?>(null); private set
    var progress by mutableStateOf(0f); private set
    val repoConfigured = RepoConfig.configured

    init {
        if (repoConfigured) {
            val key = Verifier.publicKeyFromBase64(RepoConfig.PUBLIC_KEY_X509_B64)
            installer = ComponentInstaller(root, key, { logLines += it })
            service = ComponentService(root, installer, Downloader(), { logLines += it })
        } else { installer = null; service = null }
        viewModelScope.launch(Dispatchers.IO) {
            val d = DeviceDetector.detect(getApplication())
            withContext(Dispatchers.Main) { device = d } // Compose state must only be written on the main thread
        }
        if (repoConfigured) refresh() else message = "No component repository is configured in this build yet, so there is nothing to download."
    }

    fun updateSettings(s: AppSettings) { settings = s.sanitized(); settingsStore.save(settings) }

    fun refresh() {
        val svc = service ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val key = Verifier.publicKeyFromBase64(RepoConfig.PUBLIC_KEY_X509_B64)
                val idx = RepositoryClient(RepoConfig.INDEX_URL, key) { URL(it).readBytes() }.load()
                catalog = idx.components
                val dev = DeviceDetector.detect(getApplication()).toProfile()
                withContext(Dispatchers.Main) { rows = svc.rows(catalog, dev); message = null }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { message = "Catalog refresh failed: ${e.message}" }
            }
        }
    }

    fun install(id: String) {
        val svc = service ?: return
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (settings.wifiOnlyDownloads && cm.isActiveNetworkMetered) {
            message = "Wi-Fi-only downloads is on and this connection is metered. Change it in Settings."
            return
        }
        cancel = false; lastPosted = -1f; busyId = id; progress = 0f
        viewModelScope.launch(Dispatchers.IO) {
            val dev = DeviceDetector.detect(getApplication()).toProfile()
            val r = svc.install(id, catalog, dev, { _, d, t -> postProgress(if (t > 0) d.toFloat() / t else 0f) }, { cancel })
            withContext(Dispatchers.Main) {
                busyId = null
                message = when (r) {
                    is InstallResult.Success -> "Installed ${r.id} ${r.version}"
                    is InstallResult.Failure -> "Install failed at ${r.step}: ${r.reason}"
                }
                rows = svc.rows(catalog, dev)
            }
        }
    }

    private var lastPosted = -1f
    private fun postProgress(p: Float) {
        if (p - lastPosted < 0.01f && p < 1f) return // throttle: at most ~100 updates
        lastPosted = p
        viewModelScope.launch(Dispatchers.Main) { progress = p }
    }

    fun pause() { cancel = true }

    fun uninstall(id: String) {
        val inst = installer ?: return
        viewModelScope.launch(Dispatchers.IO) {
            inst.uninstall(id)
            val dev = DeviceDetector.detect(getApplication()).toProfile()
            withContext(Dispatchers.Main) { rows = service!!.rows(catalog, dev); message = "Removed $id" }
        }
    }

    fun runExecSpike() {
        spikeResult = "Running..."
        viewModelScope.launch(Dispatchers.IO) {
            val r = com.universalport.components.ExecSpike.run(getApplication())
            withContext(Dispatchers.Main) { spikeResult = (if (r.ok) "PASS\n" else "FAIL\n") + r.detail }
        }
    }

    fun runCompatSpike() {
        spikeResult = "Running Box64 test (this can take a while)..."
        viewModelScope.launch(Dispatchers.IO) {
            val r = com.universalport.components.CompatSpike.run(getApplication())
            withContext(Dispatchers.Main) { spikeResult = (if (r.ok) "PASS\n" else "FAIL\n") + r.detail }
        }
    }

    fun dismissMessage() { message = null }
    fun log(): String = logLines.takeLast(200).joinToString("\n")
}
