package com.universalport.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.universalport.components.InstallState
import com.universalport.settings.AppSettings

@Composable
fun ComponentsScreen(vm: ComponentsViewModel) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        vm.device?.let { d ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("This device (detected)", style = MaterialTheme.typography.titleSmall)
                    Text("ABIs: ${d.abis.joinToString()} · Android ${d.androidRelease} (API ${d.androidApi})")
                    Text("CPU: ${d.socModel ?: "chip name not reported"} · ${d.cpuCores} cores · RAM: ${d.totalRamBytes / 1_000_000} MB · Free: ${d.freeStorageBytes / 1_000_000} MB")
                    Text("GPU: ${d.glRenderer ?: "not detected"} (${d.gpuVendor ?: "vendor unknown"})")
                    Text("OpenGL ES: ${d.glVersion ?: "not detected"} · Vulkan: ${d.vulkanVersion ?: "not reported"}")
                    d.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        vm.message?.let {
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth().clickable { vm.dismissMessage() }) { Text(it, Modifier.padding(12.dp)) }
        }
        vm.busyId?.let {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = vm::pause) { Text("Pause") }
        }
        Spacer(Modifier.height(8.dp))
        if (vm.repoConfigured) OutlinedButton(onClick = vm::refresh) { Text("Refresh catalog") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.rows, key = { it.manifest.id }) { r ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${r.manifest.name} ${r.manifest.version}", style = MaterialTheme.typography.titleMedium)
                        Text(r.manifest.description, style = MaterialTheme.typography.bodySmall)
                        Text("${formatSize(r.manifest.sizeBytes)} · ${r.state.name.lowercase().replace('_', ' ')} · ${r.compat.state.name.lowercase()}")
                        Text(r.compat.reason, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val canInstall = r.state == InstallState.AVAILABLE || r.state == InstallState.UPDATE_AVAILABLE
                            if (canInstall) Button(enabled = vm.busyId == null, onClick = { vm.install(r.manifest.id) }) {
                                Text(if (r.state == InstallState.AVAILABLE) "Install" else "Update")
                            }
                            if (r.installedVersion != null) TextButton(onClick = { vm.uninstall(r.manifest.id) }) { Text("Remove") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: ComponentsViewModel) {
    val s: AppSettings = vm.settings
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SwitchRow("Wi-Fi-only downloads", s.wifiOnlyDownloads) { vm.updateSettings(s.copy(wifiOnlyDownloads = it)) }
        SwitchRow("Automatic component updates", s.autoUpdateComponents) { vm.updateSettings(s.copy(autoUpdateComponents = it)) }
        SwitchRow("Download notifications", s.notifyDownloads) { vm.updateSettings(s.copy(notifyDownloads = it)) }
        SwitchRow("Shader cache", s.shaderCache) { vm.updateSettings(s.copy(shaderCache = it)) }
        SwitchRow("Low-end optimization (off unless you enable it)", s.lowEndEnabled) { vm.updateSettings(s.copy(lowEndEnabled = it)) }
        Text("Diagnostics", style = MaterialTheme.typography.titleSmall)
        OutlinedButton(onClick = vm::runExecSpike) { Text("Run executable test") }
        OutlinedButton(onClick = vm::runCompatSpike) { Text("Run Box64 test") }
        vm.spikeResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Text("Settings are saved and survive restarts. Low-end options only take effect once a backend that supports them exists.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

fun formatSize(bytes: Long): String = when {
    bytes < 1_000 -> "$bytes B"
    bytes < 1_000_000 -> "%.1f KB".format(bytes / 1_000.0)
    bytes < 1_000_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
    else -> "%.2f GB".format(bytes / 1_000_000_000.0)
}
