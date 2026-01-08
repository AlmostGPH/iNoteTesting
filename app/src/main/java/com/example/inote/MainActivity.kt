package com.example.inote

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.example.inote.ui.theme.INoteTheme
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            INoteTheme {
                INoteApp()
            }
        }
    }
}

// simplify destinations to avoid unavailable icons in some compose versions
enum class AppDestinations(val label: String) {
    NOTES("Notes"),
    SETTINGS("Settings"),
}

data class Note(
    val id: Long,
    var title: String = "",
    var content: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Composable
fun INoteApp() {
    // current tab
    var currentDestination by remember { mutableStateOf(AppDestinations.NOTES) }

    // in-memory notes list for this session
    val notes = remember { mutableStateListOf<Note>() } // SnapshotStateList<Note>

    // settings (ad configuration) - kept in memory for the session
    var adText by remember { mutableStateOf("This is a sample banner ad") }
    var adUrl by remember { mutableStateOf("https://www.example.com") }
    var adEnabled by remember { mutableStateOf(true) }

    // 新增：广告按钮文本与是否打开链接的行为设置
    var adButtonText by remember { mutableStateOf("Skip") }
    var adOpenExternal by remember { mutableStateOf(true) } // true 表示点击按钮会尝试打开链接，否则仅关闭广告

    // 新增：广告字体大小（sp）
    var adTextSize by remember { mutableStateOf(16f) }

    // id of note being edited; null if none
    var editingNoteId by remember { mutableStateOf<Long?>(null) }

    // 供持久化使用的 context
    val context = LocalContext.current

    // -- 持久化辅助函数（使用 SharedPreferences + JSON） --
    fun saveNotesToPrefs(list: List<Note>) {
        val prefs = context.getSharedPreferences("inote_prefs", Context.MODE_PRIVATE)
        val arr = JSONArray()
        for (n in list) {
            val obj = JSONObject()
            obj.put("id", n.id)
            obj.put("title", n.title)
            obj.put("content", n.content)
            obj.put("createdAt", n.createdAt)
            arr.put(obj)
        }
        prefs.edit().putString("notes_json", arr.toString()).apply()
    }

    fun loadNotesFromPrefs(): List<Note> {
        val prefs = context.getSharedPreferences("inote_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("notes_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<Note>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("id", System.currentTimeMillis())
                val title = o.optString("title", "")
                val content = o.optString("content", "")
                val createdAt = o.optLong("createdAt", System.currentTimeMillis())
                out.add(Note(id = id, title = title, content = content, createdAt = createdAt))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveSettingsToPrefs(
        adTextArg: String, adUrlArg: String, adEnabledArg: Boolean,
        adButtonTextArg: String, adOpenExternalArg: Boolean, adTextSizeArg: Float
    ) {
        val prefs = context.getSharedPreferences("inote_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("adText", adTextArg)
            .putString("adUrl", adUrlArg)
            .putBoolean("adEnabled", adEnabledArg)
            .putString("adButtonText", adButtonTextArg)
            .putBoolean("adOpenExternal", adOpenExternalArg)
            .putFloat("adTextSize", adTextSizeArg)
            .apply()
    }

    fun loadSettingsFromPrefs() {
        val prefs = context.getSharedPreferences("inote_prefs", Context.MODE_PRIVATE)
        adText = prefs.getString("adText", adText) ?: adText
        adUrl = prefs.getString("adUrl", adUrl) ?: adUrl
        adEnabled = prefs.getBoolean("adEnabled", adEnabled)
        adButtonText = prefs.getString("adButtonText", adButtonText) ?: adButtonText
        adOpenExternal = prefs.getBoolean("adOpenExternal", adOpenExternal)
        adTextSize = prefs.getFloat("adTextSize", adTextSize)
    }
    // -- end 持久化辅助函数 --

    // 启动时加载已保存的数据
    LaunchedEffect(Unit) {
        val loadedNotes = loadNotesFromPrefs()
        if (loadedNotes.isNotEmpty()) {
            notes.clear()
            notes.addAll(loadedNotes)
        }
        loadSettingsFromPrefs()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                AppDestinations.values().forEach { dest ->
                    NavigationBarItem(
                        icon = {
                            // choose a simple icon available in this project
                            val icon = when (dest) {
                                AppDestinations.NOTES -> Icons.Default.Add
                                AppDestinations.SETTINGS -> Icons.Default.Settings
                            }
                            Icon(icon, contentDescription = dest.label)
                        },
                        label = { Text(dest.label) },
                        selected = dest == currentDestination,
                        onClick = { currentDestination = dest }
                    )
                }
            }
        },
        floatingActionButton = {
            if (currentDestination == AppDestinations.NOTES) {
                FloatingActionButton(onClick = {
                    // create new blank note and switch to edit
                    val newNote = Note(id = System.currentTimeMillis())
                    notes.add(0, newNote)
                    // persist after create
                    saveNotesToPrefs(notes)
                    editingNoteId = newNote.id
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Create note")
                }
            }
        }
    ) { innerPadding ->
        when {
            // Edit screen active
            editingNoteId != null -> {
                val id = editingNoteId as Long
                // 找到当前 note 实例（有可能刚创建）
                val noteIndex = notes.indexOfFirst { it.id == id }
                val currentNote = if (noteIndex >= 0) notes[noteIndex] else null
                if (currentNote != null) {
                    // 传入 note 与保存回调；父级负责替换并持久化
                    EditNoteScreen(
                        note = currentNote,
                        onSave = { updated ->
                            val idx = notes.indexOfFirst { it.id == updated.id }
                            if (idx >= 0) {
                                notes[idx] = updated
                                // persist on save
                                saveNotesToPrefs(notes)
                            }
                            editingNoteId = null
                        },
                        onClose = { editingNoteId = null },
                        adText = adText,
                        adUrl = adUrl,
                        adEnabled = adEnabled,
                        adButtonText = adButtonText,
                        adOpenExternal = adOpenExternal,
                        adTextSize = adTextSize
                    )
                } else {
                    // 如果找不到 note，回到列表
                    editingNoteId = null
                }
            }

            // Notes list
            currentDestination == AppDestinations.NOTES -> {
                NotesScreen(
                    notes = notes,
                    onOpenNote = { id -> editingNoteId = id },
                    modifier = Modifier.padding(innerPadding),
                    adText = adText,
                    adButtonText = adButtonText,
                    adUrl = adUrl,
                    adEnabled = adEnabled,
                    adOpenExternal = adOpenExternal,
                    adTextSize = adTextSize
                )
            }

            // Settings
            currentDestination == AppDestinations.SETTINGS -> {
                SettingsScreen(
                    adText = adText,
                    onAdTextChange = {
                        adText = it
                        saveSettingsToPrefs(adText, adUrl, adEnabled, adButtonText, adOpenExternal, adTextSize)
                    },
                    adUrl = adUrl,
                    onAdUrlChange = {
                        adUrl = it
                        saveSettingsToPrefs(adText, adUrl, adEnabled, adButtonText, adOpenExternal, adTextSize)
                    },
                    adEnabled = adEnabled,
                    onAdEnabledChange = {
                        adEnabled = it
                        saveSettingsToPrefs(adText, adUrl, adEnabled, adButtonText, adOpenExternal, adTextSize)
                    },
                    adButtonText = adButtonText,
                    onAdButtonTextChange = {
                        adButtonText = it
                        saveSettingsToPrefs(adText, adUrl, adEnabled, adButtonText, adOpenExternal, adTextSize)
                    },
                    adOpenExternal = adOpenExternal,
                    onAdOpenExternalChange = {
                        adOpenExternal = it
                        saveSettingsToPrefs(adText, adUrl, adEnabled, adButtonText, adOpenExternal, adTextSize)
                    },
                    adTextSize = adTextSize,
                    onAdTextSizeChange = {
                        adTextSize = it
                        saveSettingsToPrefs(adText, adUrl, adEnabled, adButtonText, adOpenExternal, adTextSize)
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
fun NotesScreen(
    notes: List<Note>,
    onOpenNote: (Long) -> Unit,
    modifier: Modifier = Modifier,
    // 新增广告相关参数
    adText: String,
    adButtonText: String,
    adUrl: String,
    adEnabled: Boolean,
    adOpenExternal: Boolean,
    adTextSize: Float
) {
    // 控制横幅广告显示（本地会话状态）
    var showAd by remember { mutableStateOf(true) }
    // 当广告被设置为禁用时自动隐藏；当启用时恢复显示（可按需调整）
    LaunchedEffect(adEnabled) {
        showAd = adEnabled
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 广告横幅（在列表顶部）
        if (adEnabled && showAd && adText.isNotBlank()) {
            val context = LocalContext.current
            Card(modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 使用可配置的字体大小
                    Text(
                        adText,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = adTextSize.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showAd = false }) {
                            Text("×")
                        }
                        Button(onClick = {
                            // 点击按钮，根据配置行为打开链接或仅关闭广告
                            if (adOpenExternal) {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(adUrl))
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    // 忽略异常（格式错误等）
                                }
                            } else {
                                showAd = false
                            }
                        }) {
                            Text(adButtonText.ifBlank { "Skip" })
                        }
                    }
                }
            }
        }

        // 原有的列表或空状态
        if (notes.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No notes yet. Tap + to create one.")
            }
            return
        }

        LazyColumn(modifier = Modifier.fillMaxSize(), content = {
            items(notes) { note ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                        .clickable { onOpenNote(note.id) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (note.title.isNotBlank()) note.title else "(No title)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = note.content.lines().firstOrNull() ?: "",
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        })
    }
}

@Composable
fun SettingsScreen(
    adText: String,
    onAdTextChange: (String) -> Unit,
    adUrl: String,
    onAdUrlChange: (String) -> Unit,
    adEnabled: Boolean,
    onAdEnabledChange: (Boolean) -> Unit,
    // 新增：按钮文本与是否打开外部链接的开关
    adButtonText: String,
    onAdButtonTextChange: (String) -> Unit,
    adOpenExternal: Boolean,
    onAdOpenExternalChange: (Boolean) -> Unit,
    // 新增：广告字体大小设置
    adTextSize: Float,
    onAdTextSizeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(16.dp)) {
        Text("Ad settings", style = MaterialTheme.typography.titleMedium)
        TextField(
            value = adText,
            onValueChange = onAdTextChange,
            label = { Text("Banner text") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        TextField(
            value = adUrl,
            onValueChange = onAdUrlChange,
            label = { Text("Ad target URL") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )

        // 新增：按钮文本设置
        TextField(
            value = adButtonText,
            onValueChange = onAdButtonTextChange,
            label = { Text("Button text") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )

        // 新增：广告字体大小滑块
        Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text("Banner font size: ${adTextSize.toInt()}sp")

            // Numeric input for font size (in addition to slider)
            // Local input string state so partial input doesn't immediately break parsing
            var sizeInput by remember { mutableStateOf(adTextSize.toInt().toString()) }

            // keep the text input synced if adTextSize changes externally (e.g. loaded from prefs)
            LaunchedEffect(adTextSize) {
                sizeInput = adTextSize.toInt().toString()
            }

            TextField(
                value = sizeInput,
                onValueChange = { str ->
                    // allow only digits and optional decimal point
                    sizeInput = str.filter { it.isDigit() || it == '.' }
                    val parsed = sizeInput.toFloatOrNull()
                    if (parsed != null) {
                        // clamp to allowed range and propagate
                        val clamped = parsed.coerceIn(12f, 28f)
                        onAdTextSizeChange(clamped)
                    }
                },
                label = { Text("Font size (sp)") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )

            Slider(
                value = adTextSize,
                onValueChange = {
                    onAdTextSizeChange(it)
                    // keep text input in sync when slider moves
                    sizeInput = it.toInt().toString()
                },
                valueRange = 6f..28f,
                steps = 16,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text("Enable ad")
            Switch(checked = adEnabled, onCheckedChange = onAdEnabledChange, modifier = Modifier.padding(start = 8.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text("Open ad link on click")
            Switch(checked = adOpenExternal, onCheckedChange = onAdOpenExternalChange, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
fun EditNoteScreen(
    note: Note,
    onSave: (Note) -> Unit,
    onClose: () -> Unit,
    adText: String,
    adUrl: String,
    adEnabled: Boolean,
    // 新增：支持按钮文本与打开行为
    adButtonText: String,
    adOpenExternal: Boolean,
    adTextSize: Float,
) {
    val context = LocalContext.current
    val currentNote = note

    // 使用 rememberSaveable 保持编辑框状态
    var title by rememberSaveable(currentNote.id) { mutableStateOf(currentNote.title) }
    var content by rememberSaveable(currentNote.id) { mutableStateOf(currentNote.content) }
    var showAd by remember { mutableStateOf(true) }

    // 增加 statusBarsPadding() 避免顶部按钮被状态栏/刘海遮挡
    Column(modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .padding(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                // discard changes
                onClose()
            }) {
                Text("Back")
            }
            Row {
                TextButton(onClick = {
                    // 通过回调把保存请求发回父组件，父组件负责替换列表并持久化
                    onSave(currentNote.copy(title = title, content = content))
                }) {
                    Text("Save")
                }
            }
        }

        TextField(value = title, onValueChange = { new -> title = new }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
        TextField(value = content, onValueChange = { new -> content = new }, label = { Text("Content") }, modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false))

        // banner ad area (保留原有功能，支持 adButtonText 与 adOpenExternal)
        if (adEnabled && showAd) {
            Card(modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)) {
                Row(modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        adText,
                        modifier = Modifier.weight(1f),
                        fontSize = adTextSize.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showAd = false }) { Text("×") }
                        Button(onClick = {
                            if (adOpenExternal) {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(adUrl))
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    // ignore - malformed url
                                }
                            } else {
                                showAd = false
                            }
                        }) { Text(adButtonText.ifBlank { "Skip" }) }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewINoteApp() {
    INoteTheme {
        INoteApp()
    }
}