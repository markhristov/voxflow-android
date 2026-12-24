package com.voxflow.android.data

import android.content.Context
import com.voxflow.android.domain.DictationRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class HistoryRepository(context: Context) {

    private val historyFile = File(context.filesDir, "dictation_history.json")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val _records = MutableStateFlow<List<DictationRecord>>(emptyList())
    val records: StateFlow<List<DictationRecord>> = _records.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        if (!historyFile.exists()) return@withContext
        runCatching {
            val text = historyFile.readText()
            _records.value = json.decodeFromString<List<DictationRecord>>(text)
        }
    }

    suspend fun addRecord(record: DictationRecord) = withContext(Dispatchers.IO) {
        val updated = (listOf(record) + _records.value).take(50)
        _records.value = updated
        persist(updated)
    }

    suspend fun deleteRecord(id: String) = withContext(Dispatchers.IO) {
        val updated = _records.value.filterNot { it.id == id }
        _records.value = updated
        persist(updated)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        _records.value = emptyList()
        if (historyFile.exists()) historyFile.delete()
    }

    private fun persist(list: List<DictationRecord>) {
        runCatching {
            historyFile.writeText(json.encodeToString(list))
        }
    }
}
