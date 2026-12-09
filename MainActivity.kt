package com.rhymeflow.app

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val Ink = Color(0xFF10131B)
private val Panel = Color(0xFF1A2030)
private val Accent = Color(0xFF9B8CFF)
private val Muted = Color(0xFF9AA4B8)
private val White = Color(0xFFF4F5FA)
private const val PREFS = "rhymeflow_local"
private const val NOTEBOOKS_KEY = "notebooks_json"
private const val ACTIVE_KEY = "active_notebook"

data class Notebook(val id: String, val title: String, val lyrics: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RhymeFlowApp(this) }
    }
}

@Composable
fun RhymeFlowApp(context: Context) {
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    fun loadNotebooks(): MutableList<Notebook> {
        val raw = prefs.getString(NOTEBOOKS_KEY, null)
        if (raw.isNullOrBlank()) return mutableListOf(Notebook("1", "My first song", ""))
        return runCatching {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                Notebook(obj.optString("id"), obj.optString("title"), obj.optString("lyrics"))
            }
        }.getOrElse { mutableListOf(Notebook("1", "My first song", "")) }
    }
    var notebooks by remember { mutableStateOf(loadNotebooks()) }
    var activeId by remember {
        mutableStateOf(prefs.getString(ACTIVE_KEY, notebooks.firstOrNull()?.id ?: "1") ?: "1")
    }
    var showNewDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var showNotebookMenu by remember { mutableStateOf(false) }
    val active = notebooks.firstOrNull { it.id == activeId } ?: notebooks.first()
    var lyrics by remember(activeId) { mutableStateOf(active.lyrics) }

    var activeWord by remember { mutableStateOf("") }
    var rhymes by remember { mutableStateOf<List<String>>(emptyList()) }
    var synonyms by remember { mutableStateOf<List<String>>(emptyList()) }
    var antonyms by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun persist(text: String = lyrics) {
        notebooks = notebooks.map {
            if (it.id == activeId) it.copy(lyrics = text) else it
        }.toMutableList()
        val arr = JSONArray()
        notebooks.forEach {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("lyrics", it.lyrics))
        }
        prefs.edit().putString(NOTEBOOKS_KEY, arr.toString()).putString(ACTIVE_KEY, activeId).apply()
    }

    LaunchedEffect(lyrics, activeId) {
        persist(lyrics)
        val token = lyrics.trimEnd().split(Regex("\\s+")).lastOrNull().orEmpty()
            .trim { !it.isLetterOrDigit() && it != '\'' }.lowercase()
        activeWord = token
        if (token.length < 2) {
            rhymes = emptyList(); synonyms = emptyList(); antonyms = emptyList()
            loading = false; error = ""
        } else {
            delay(300)
            loading = true
            error = ""
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Triple(lookup("rel_rhy", token), lookup("rel_syn", token), lookup("rel_ant", token))
                }
            }
            result.onSuccess {
                rhymes = it.first; synonyms = it.second; antonyms = it.third
            }.onFailure {
                error = "Couldn't load suggestions. Check your internet connection."
                rhymes = emptyList(); synonyms = emptyList(); antonyms = emptyList()
            }
            loading = false
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Panel, primary = Accent,
        onBackground = White, onSurface = White
    )) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Ink).padding(14.dp)) {
            val wide = maxWidth >= 700.dp
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("RhymeFlow", color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("Your live lyric-writing notebook", color = Muted, fontSize = 12.sp)
                    }
                    Text("AUTO-SAVED", color = Color(0xFF7FE0B0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        OutlinedButton(onClick = { showNotebookMenu = true }) {
                            Text(active.title, maxLines = 1)
                            Text("  ▾")
                        }
                        DropdownMenu(expanded = showNotebookMenu, onDismissRequest = { showNotebookMenu = false }) {
                            notebooks.forEach { note ->
                                DropdownMenuItem(
                                    text = { Text(note.title) },
                                    onClick = {
                                        persist(lyrics)
                                        activeId = note.id
                                        lyrics = note.lyrics
                                        showNotebookMenu = false
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { newTitle = ""; showNewDialog = true }) {
                        Text("+ New song")
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (wide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        EditorPanel(lyrics, { lyrics = it }, Modifier.weight(1.25f))
                        ToolboxPanel(activeWord, loading, rhymes, synonyms, antonyms, error,
                            Modifier.weight(1f)) { replacement ->
                            insertWord(replacement, lyrics) { lyrics = it }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        EditorPanel(lyrics, { lyrics = it }, Modifier.weight(1f))
                        Spacer(Modifier.height(10.dp))
                        ToolboxPanel(activeWord, loading, rhymes, synonyms, antonyms, error,
                            Modifier.weight(0.82f)) { replacement ->
                            insertWord(replacement, lyrics) { lyrics = it }
                        }
                    }
                }
            }
        }
        if (showNewDialog) {
            AlertDialog(
                onDismissRequest = { showNewDialog = false },
                title = { Text("Create a song notebook") },
                text = {
                    OutlinedTextField(value = newTitle, onValueChange = { newTitle = it },
                        label = { Text("Song title") }, singleLine = true)
                },
                confirmButton = {
                    TextButton(onClick = {
                        val title = newTitle.trim().ifBlank { "Untitled song" }
                        persist(lyrics)
                        val id = System.currentTimeMillis().toString()
                        notebooks = (notebooks + Notebook(id, title, "")).toMutableList()
                        activeId = id
                        lyrics = ""
                        showNewDialog = false
                        val arr = JSONArray()
                        notebooks.forEach {
                            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("lyrics", it.lyrics))
                        }
                        prefs.edit().putString(NOTEBOOKS_KEY, arr.toString()).putString(ACTIVE_KEY, id).apply()
                    }) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = { showNewDialog = false }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
private fun EditorPanel(text: String, onText: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Text("LYRICS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = text, onValueChange = onText, modifier = Modifier.fillMaxSize(),
                placeholder = { Text("Start writing your bars here…", color = Muted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = White, unfocusedTextColor = White,
                    focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF394258),
                    cursorColor = Accent, focusedContainerColor = Panel, unfocusedContainerColor = Panel
                ),
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
private fun ToolboxPanel(
    activeWord: String, loading: Boolean, rhymes: List<String>, synonyms: List<String>,
    antonyms: List<String>, error: String, modifier: Modifier = Modifier,
    onPick: (String) -> Unit
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("WORD TOOLBOX", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(if (activeWord.isBlank()) "Type to begin" else "Suggestions for “$activeWord”",
                    color = Muted, fontSize = 12.sp)
            }
            if (loading) CircularProgressIndicator(Modifier.size(17.dp), color = Accent, strokeWidth = 2.dp)
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SuggestionSection("RHYMES", "Similar sound", rhymes, onPick)
            SuggestionSection("SAME MEANING", "Synonyms", synonyms, onPick)
            SuggestionSection("OPPOSITES", "Antonyms", antonyms, onPick)
            if (error.isNotBlank()) Text(error, color = Color(0xFFFFA6A6), fontSize = 12.sp)
            if (activeWord.length < 2) Text("Type a word to see live suggestions.", color = Muted, fontSize = 12.sp)
            Text("Tap a word to replace the last word in your lyrics.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SuggestionSection(title: String, subtitle: String, words: List<String>, onPick: (String) -> Unit) {
    Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(7.dp))
                Text(subtitle, color = Muted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(7.dp))
            if (words.isEmpty()) Text("—", color = Muted, fontSize = 13.sp)
            else {
                words.chunked(3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 5.dp)) {
                        group.forEach { word ->
                            Surface(color = Color(0xFF2A3145), shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.clickable { onPick(word) }) {
                                Text(word, color = White, fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun insertWord(replacement: String, text: String, update: (String) -> Unit) {
    val trimmed = text.trimEnd()
    if (trimmed.isEmpty()) { update("$replacement "); return }
    val match = Regex("([A-Za-z']+)([^\\\\w]*)$").find(trimmed)
    val updated = if (match != null) {
        trimmed.removeRange(match.range.first, match.range.last + 1) + replacement + match.groupValues[2]
    } else "$trimmed $replacement"
    update(if (text.endsWith(" ")) "$updated " else updated)
}

private fun lookup(relation: String, word: String): List<String> {
    val encoded = URLEncoder.encode(word, "UTF-8")
    val url = URL("https://api.datamuse.com/words?$relation=$encoded&max=12")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"; connectTimeout = 5000; readTimeout = 5000
    }
    return try {
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val array = JSONArray(body)
        buildList {
            for (i in 0 until array.length()) {
                val resultWord = array.getJSONObject(i).optString("word")
                if (resultWord.isNotBlank()) add(resultWord)
            }
        }
    } finally { connection.disconnect() }
}
