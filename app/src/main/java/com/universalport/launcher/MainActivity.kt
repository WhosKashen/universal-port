package com.universalport.launcher

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    private val cvm: ComponentsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crash = com.universalport.diagnostics.CrashReporter.read(this)
        if (crash != null) {
            // Show the saved crash first so it can be read and sent, then clear it.
            android.app.AlertDialog.Builder(this)
                .setTitle("The app crashed last time")
                .setMessage(crash)
                .setCancelable(false)
                .setPositiveButton("Continue") { _, _ ->
                    com.universalport.diagnostics.CrashReporter.clear(this)
                    start()
                }.show()
        } else start()
    }

    private fun start() {
        setContent { MaterialTheme { Tabs(vm, cvm) } }
    }
}

@Composable
private fun Tabs(vm: LauncherViewModel, cvm: ComponentsViewModel) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            listOf("Games", "Components", "Settings").forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        Surface(Modifier.weight(1f)) {
            when (tab) {
                0 -> Screen(vm)
                1 -> ComponentsScreen(cvm)
                else -> SettingsScreen(cvm)
            }
        }
    }
}

@Composable
private fun Screen(vm: LauncherViewModel) {
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u: Uri? -> if (u != null) vm.import(u, true) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> if (u != null) vm.import(u, false) }

    Surface(Modifier.fillMaxSize()) {
        val report = vm.openReport
        if (report != null) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text(report.first, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text(report.second, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                Button(onClick = vm::closeReport) { Text("Back") }
            }
            return@Surface
        }
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Universal Port", style = MaterialTheme.typography.headlineSmall)
            Text("Analysis only (Phase 1). No game is ported yet.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !vm.busy, onClick = { folder.launch(null) }) { Text("Import folder") }
                Button(enabled = !vm.busy, onClick = { file.launch(arrayOf("*/*")) }) { Text("Import ZIP / file") }
            }
            if (vm.busy) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(vm.progressText, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = vm::cancelImport) { Text("Cancel") }
            }
            vm.message?.let {
                Spacer(Modifier.height(8.dp))
                Card(Modifier.fillMaxWidth().clickable { vm.dismissMessage() }) { Text(it, Modifier.padding(12.dp)) }
            }
            Spacer(Modifier.height(12.dp))
            if (vm.games.isEmpty()) Text("No games imported yet.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(vm.games, key = { it.id }) { g ->
                    Card(Modifier.fillMaxWidth().clickable { vm.showReport(g) }) {
                        Column(Modifier.padding(12.dp)) {
                            Text(g.name, style = MaterialTheme.typography.titleMedium)
                            Text("${g.engine} · ${g.status.label} · ${g.sizeBytes / 1_000_000} MB")
                            TextButton(onClick = { vm.delete(g) }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }
}
