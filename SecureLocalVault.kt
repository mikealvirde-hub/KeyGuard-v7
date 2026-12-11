package com.mike.keyguard

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

data class ClipEntry(val text: String, val pinned: Boolean, val timestamp: Long)

class SecureLocalVault(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("keyguard_vault_v73", Context.MODE_PRIVATE)

    var themeId: String
        get() = prefs.getString("theme_id", "gboard") ?: "gboard"
        set(value) = prefs.edit().putString("theme_id", value).apply()

    var keyHeightDp: Int
        get() = prefs.getInt("key_height_dp", 48)
        set(value) = prefs.edit().putInt("key_height_dp", value.coerceIn(42, 64)).apply()

    var rowGapDp: Int
        get() = prefs.getInt("row_gap_dp", 12)
        set(value) = prefs.edit().putInt("row_gap_dp", value.coerceIn(8, 18)).apply()

    var autoCorrect: Boolean
        get() = prefs.getBoolean("auto_correct", true)
        set(value) = prefs.edit().putBoolean("auto_correct", value).apply()

    var autoCaps: Boolean
        get() = prefs.getBoolean("auto_caps", true)
        set(value) = prefs.edit().putBoolean("auto_caps", value).apply()

    var doubleSpacePeriod: Boolean
        get() = prefs.getBoolean("double_space_period", true)
        set(value) = prefs.edit().putBoolean("double_space_period", value).apply()

    var autoOpenPunctuation: Boolean
        get() = prefs.getBoolean("auto_open_punct", true)
        set(value) = prefs.edit().putBoolean("auto_open_punct", value).apply()

    var hapticMs: Int
        get() = prefs.getInt("haptic_ms", 20)
        set(value) = prefs.edit().putInt("haptic_ms", value.coerceIn(0, 35)).apply()

    private fun encode(raw: String): String =
        Base64.getEncoder().encodeToString(raw.toByteArray(Charsets.UTF_8))

    private fun decode(b64: String): String =
        try {
            String(Base64.getDecoder().decode(b64), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }

    fun getClipboard(): MutableList<ClipEntry> {
        val raw = decode(prefs.getString("clip_data", "") ?: "")
        val list = mutableListOf<ClipEntry>()
        if (raw.isBlank()) return list
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    ClipEntry(
                        text = obj.getString("t"),
                        pinned = obj.optBoolean("p", false),
                        timestamp = obj.optLong("ts", 0L)
                    )
                )
            }
        } catch (_: Exception) {}
        return list.sortedWith(compareByDescending<ClipEntry> { it.pinned }.thenByDescending { it.timestamp }).toMutableList()
    }

    fun addClip(text: String, pinned: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val current = getClipboard()
        val existingPin = current.firstOrNull { it.text == clean }?.pinned ?: false
        current.removeAll { it.text == clean }
        current.add(0, ClipEntry(clean, pinned || existingPin, System.currentTimeMillis()))
        saveClipboard(current.take(25))
    }

    fun toggleClipPin(index: Int) {
        val list = getClipboard()
        if (index in list.indices) {
            val item = list[index]
            list[index] = item.copy(pinned = !item.pinned)
            saveClipboard(list)
        }
    }

    fun removeClip(index: Int) {
        val list = getClipboard()
        if (index in list.indices) {
            list.removeAt(index)
            saveClipboard(list)
        }
    }

    private fun saveClipboard(list: List<ClipEntry>) {
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject()
            obj.put("t", item.text)
            obj.put("p", item.pinned)
            obj.put("ts", item.timestamp)
            arr.put(obj)
        }
        prefs.edit().putString("clip_data", encode(arr.toString())).apply()
    }

    fun getShortcuts(): MutableMap<String, String> {
        val raw = decode(prefs.getString("shortcuts_data", "") ?: "")
        val map = linkedMapOf<String, String>()
        if (raw.isBlank()) return map
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.getString(k)
            }
        } catch (_: Exception) {}
        return map
    }

    fun addShortcut(shortcut: String, expansion: String) {
        val k = shortcut.trim().lowercase()
        val v = expansion.trim()
        if (k.isEmpty() || v.isEmpty()) return
        val map = getShortcuts()
        map[k] = v
        val obj = JSONObject()
        map.forEach { (key, value) -> obj.put(key, value) }
        prefs.edit().putString("shortcuts_data", encode(obj.toString())).apply()
    }

    fun removeShortcut(shortcut: String) {
        val map = getShortcuts()
        map.remove(shortcut.trim().lowercase())
        val obj = JSONObject()
        map.forEach { (key, value) -> obj.put(key, value) }
        prefs.edit().putString("shortcuts_data", encode(obj.toString())).apply()
    }

    fun recordTypedSequence(prevWord: String?, word: String) {
        val w = word.trim()
        if (w.length < 2 || w.any { it.isDigit() }) return
        val lower = w.lowercase()
        val freqObj = loadJson("word_freq")
        freqObj.put(lower, freqObj.optInt(lower, 0) + 1)
        saveJson("word_freq", freqObj)

        if (!prevWord.isNullOrBlank() && prevWord.length >= 2) {
            val bigramKey = "${prevWord.lowercase()}->$lower"
            val biObj = loadJson("bigram_freq")
            biObj.put(bigramKey, biObj.optInt(bigramKey, 0) + 1)
            saveJson("bigram_freq", biObj)
        }
    }

    fun getLearnedCompletions(prefix: String): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val p = prefix.lowercase()
        val freqObj = loadJson("word_freq")
        val matches = mutableListOf<Pair<String, Int>>()
        val keys = freqObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.startsWith(p) && k != p) {
                matches.add(k to freqObj.optInt(k, 1))
            }
        }
        return matches.sortedByDescending { it.second }.take(3).map { it.first }
    }

    fun getLearnedNextWords(prevWord: String): List<String> {
        if (prevWord.isBlank()) return emptyList()
        val prefix = "${prevWord.lowercase()}->"
        val biObj = loadJson("bigram_freq")
        val matches = mutableListOf<Pair<String, Int>>()
        val keys = biObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.startsWith(prefix)) {
                matches.add(k.removePrefix(prefix) to biObj.optInt(k, 1))
            }
        }
        return matches.sortedByDescending { it.second }.take(3).map { it.first }
    }

    private fun loadJson(key: String): JSONObject {
        val raw = decode(prefs.getString(key, "") ?: "")
        return if (raw.isBlank()) JSONObject() else try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
    }

    private fun saveJson(key: String, obj: JSONObject) {
        prefs.edit().putString(key, encode(obj.toString())).apply()
    }
}
