package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kingzcheung.xime.settings.LegacySuppression
import com.kingzcheung.xime.rime.RimeEngine
import com.kingzcheung.xime.settings.WordLookup
import com.kingzcheung.xime.ui.i18n.Text
import com.kingzcheung.xime.ui.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 已删除的候选，可按文字搜索，支持恢复全局和按九键编码删除的记录。
 */
private data class DeletedCandidate(val word: String, val t9Only: Boolean, val code: String? = null)

@Composable
internal fun T9SuppressionPanel() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf<List<DeletedCandidate>>(emptyList()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    // 旧版九键长按删掉、升级后放回的词数（LegacySuppression）。
    var released by remember { mutableStateOf(0) }
    LaunchedEffect(context) {
        try {
            words = withContext(Dispatchers.IO) {
                val entries = WordLookup.deletedEntries(context).map { (text, t9Only) -> DeletedCandidate(text, t9Only) }
                entries + RimeEngine.getInstance().hiddenT9Candidates().map { DeletedCandidate(it.text, true, it.code) }
            }
            released = withContext(Dispatchers.IO) {
                LegacySuppression.releasedCount(File(context.filesDir, "rime"))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "暂时读不到，请稍后再试"
        } finally { busy = false }
    }
    val needle = searchQuery.trim()
    val filtered = remember(words, needle) {
        if (needle.isEmpty()) words else words.filter { (word, _) -> word.contains(needle, ignoreCase = true) }
    }
    val listState = rememberLazyListState()
    LazyColumn(state = listState, modifier = Modifier.settingsGutterScroll(listState).fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        if (words.isNotEmpty()) {
            item {
                DictionarySearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "搜索已删除的字词",
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    shape = RoundedCornerShape(28.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (searchQuery.isEmpty()) null else {
                        { IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, contentDescription = tr("清空")) } }
                    },
                )
            }
        }
        if (released > 0) item {
            SettingsNote("旧版本九键长按删掉的 $released 个词，升级后已经放回，能正常打出。不想要的，在「查词」里再删掉")
        }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 16.dp)) } }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp)) }
        if (!busy && words.isEmpty() && error == null) item { DictionaryEmptyLine("没有删掉的候选") }
        else if (!busy && filtered.isEmpty() && error == null) item { DictionaryEmptyLine("没有找到") }
        itemsIndexed(filtered, key = { _, entry -> "${entry.t9Only}:${entry.code.orEmpty()}:${entry.word}" }) { row, entry ->
            val label = entry.code?.let { "中文九键 · $it" } ?: if (entry.t9Only) "九键" else "全部键盘"
            SettingsGroupRow(row, filtered.size) { SettingsListRow(entry.word, label) {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val restored = withContext(Dispatchers.IO) {
                                val code = entry.code
                                if (code == null) WordLookup.restore(context, entry.word)
                                else RimeEngine.getInstance().restoreT9Candidate(RimeEngine.HiddenT9Candidate(code, entry.word))
                            }
                            if (restored) {
                                words = if (entry.code == null) words.filterNot { it.code == null && it.word == entry.word }
                                    else words - entry
                                error = null
                            } else error = "恢复失败，请重试"
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            error = "恢复失败，请重试"
                        } finally { busy = false }
                    }
                }) { Text("放回") }
            } }
        }
    }
}
