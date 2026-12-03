package com.aliasmaker

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.aliasmaker.alias.AliasBuilder
import com.aliasmaker.alias.IconRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var aliases by mutableStateOf(emptyList<AliasInfo>())

    data class AliasInfo(
        val pkg: String,
        val label: String,
        val target: String,
        val targetLabel: String,
        val icon: androidx.compose.ui.graphics.ImageBitmap,
    )
    inner class AppInfo(val pkg: String, val label: String, private val ri: android.content.pm.ResolveInfo) {
        val icon: Drawable by lazy { ri.loadIcon(packageManager) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Screen() } }
    }

    private val packageChanges = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            aliases = loadAliases()
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        registerReceiver(packageChanges, filter)
    }

    override fun onStop() {
        unregisterReceiver(packageChanges)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        aliases = loadAliases()
    }

    @Suppress("DEPRECATION")
    private fun loadAliases(): List<AliasInfo> =
        packageManager.getInstalledPackages(PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA)
            .filter { it.packageName.startsWith(AliasBuilder.STUB_PREFIX) }
            .map {
                val target = it.activities?.firstOrNull()?.metaData?.getString("target") ?: "?"
                val targetLabel = try {
                    packageManager.getApplicationInfo(target, 0).loadLabel(packageManager).toString()
                } catch (e: PackageManager.NameNotFoundException) {
                    "$target (not installed)"
                }
                val icon = it.applicationInfo!!.loadIcon(packageManager)
                val bmp = android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888)
                icon.setBounds(0, 0, 144, 144)
                icon.draw(android.graphics.Canvas(bmp))
                AliasInfo(
                    it.packageName,
                    it.applicationInfo!!.loadLabel(packageManager).toString(),
                    target,
                    targetLabel,
                    bmp.asImageBitmap(),
                )
            }.sortedBy { it.label.lowercase() }

    private fun loadApps(): List<AppInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .filter { !it.activityInfo.packageName.startsWith(AliasBuilder.STUB_PREFIX) && it.activityInfo.packageName != packageName }
            .map { AppInfo(it.activityInfo.packageName, it.loadLabel(packageManager).toString(), it) }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    @Composable
    private fun Screen() {
        var creating by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Text("Alias Maker", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = {
                if (packageManager.canRequestPackageInstalls()) creating = true
                else {
                    Toast.makeText(this@MainActivity, "Allow installing apps from Alias Maker, then come back", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                }
            }, Modifier.padding(vertical = 8.dp)) { Text("New alias") }
            if (aliases.isEmpty()) Text("No aliases yet")
            LazyColumn {
                items(aliases, key = { it.pkg }) { a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(a.icon, null, Modifier.padding(end = 12.dp).size(48.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.label, style = MaterialTheme.typography.titleMedium)
                            Text("Opens: ${a.targetLabel}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = {
                            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
                        }) { Text("Delete") }
                    }
                }
            }
        }
        if (creating) CreateDialog { creating = false }
    }

    @Composable
    private fun CreateDialog(onDismiss: () -> Unit) {
        val scope = rememberCoroutineScope()
        var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
        var loaded by remember { mutableStateOf(false) }
        if (!loaded) {
            loaded = true
            scope.launch { apps = withContext(Dispatchers.IO) { loadApps() } }
        }
        var name by remember { mutableStateOf("") }
        var search by remember { mutableStateOf("") }
        var selected by remember { mutableStateOf<AppInfo?>(null) }
        var badge by remember { mutableStateOf(true) }
        var busy by remember { mutableStateOf(false) }
        val filtered = apps.filter { it.label.contains(search, true) || it.pkg.contains(search, true) }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("New alias") },
            text = {
                Column {
                    OutlinedTextField(search, { search = it }, label = { Text("Search apps") }, singleLine = true)
                    OutlinedTextField(name, { name = it }, label = { Text("Alias name") }, singleLine = true)
                    LazyColumn(Modifier.height(240.dp)) {
                        items(filtered, key = { it.pkg }) { app ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selected = app
                                    if (name.isBlank()) name = app.label
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val bmp = remember(app.pkg) { IconRenderer.preview(app.icon, false).asImageBitmap() }
                                Image(bmp, null, Modifier.size(36.dp))
                                Text(
                                    app.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected?.pkg == app.pkg) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(badge, { badge = it })
                        Text("Shortcut arrow badge")
                        selected?.let { s ->
                            val prev = remember(s.pkg, badge) { IconRenderer.preview(s.icon, badge).asImageBitmap() }
                            Image(prev, null, Modifier.padding(start = 12.dp).size(48.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && selected != null && name.isNotBlank(), onClick = {
                    val target = selected!!
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                val (_, apk) = AliasBuilder.build(this@MainActivity, name.trim(), target.pkg, target.icon, badge)
                                AliasBuilder.install(this@MainActivity, apk)
                            }
                            onDismiss()
                        } catch (e: Exception) {
                            busy = false
                            Toast.makeText(this@MainActivity, "Failed: $e", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text(if (busy) "Working…" else "Create") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }
}
