package dlxs.cloude.r50i.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class EqPreset(
    val name: String,
    val gains: List<Byte>,
    val isBuiltIn: Boolean = true
)

object EqPresetStore {
    private const val PREFS_NAME = "sc_r50i_eq"
    private const val KEY_CUSTOM_PRESETS = "custom_presets_json"

    val builtInPresets: List<EqPreset> = listOf(
        EqPreset("Soundcore Signature", listOf(0, 0, 0, 0, 0, 0, 0, 0)),
        EqPreset("BassUp", listOf(40, 30, 10, 0, 0, 0, 0, 0)),
        EqPreset("Podcast", listOf(-30, 20, 40, 40, 30, 20, 0, -20)),
        EqPreset("Flat", listOf(-20, -20, -10, 0, 0, 0, -20, -20)),
        EqPreset("Acoustic", listOf(40, 10, 20, 20, 40, 40, 40, 20)),
        EqPreset("Treble Booster", listOf(-20, -20, -20, -10, 10, 20, 20, 40)),
    )

    val bandLabels = listOf("100", "200", "400", "800", "1.6k", "3.2k", "6.4k", "12.8k")

    fun loadCustomPresets(context: Context): List<EqPreset> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_PRESETS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = obj.optString("name").trim()
                    val gainsArr = obj.optJSONArray("gains") ?: continue
                    if (name.isEmpty() || gainsArr.length() != 8) continue
                    val gains = (0 until 8).map { idx ->
                        gainsArr.getInt(idx).coerceIn(-60, 60).toByte()
                    }
                    add(EqPreset(name = name, gains = gains, isBuiltIn = false))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomPreset(context: Context, name: String, gains: List<Byte>): List<EqPreset> {
        val cleanName = name.trim().take(24)
        if (cleanName.isEmpty() || gains.size != 8) return loadCustomPresets(context)
        val existing = loadCustomPresets(context).filterNot { it.name.equals(cleanName, ignoreCase = true) }
        val updated = existing + EqPreset(name = cleanName, gains = gains.toList(), isBuiltIn = false)
        persist(context, updated)
        return updated
    }

    fun deleteCustomPreset(context: Context, name: String): List<EqPreset> {
        val updated = loadCustomPresets(context).filterNot { it.name.equals(name, ignoreCase = true) }
        persist(context, updated)
        return updated
    }

    private fun persist(context: Context, presets: List<EqPreset>) {
        val arr = JSONArray()
        for (preset in presets) {
            val gainsArr = JSONArray()
            preset.gains.forEach { gainsArr.put(it.toInt()) }
            arr.put(JSONObject().apply {
                put("name", preset.name)
                put("gains", gainsArr)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_PRESETS, arr.toString())
            .apply()
    }
}
