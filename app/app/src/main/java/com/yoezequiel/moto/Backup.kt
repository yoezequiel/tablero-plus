package com.yoezequiel.moto

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Copia de todos los datos de la app en un archivo JSON, para cambiar de teléfono. */
object Backup {
    private const val APP = "tablero-plus"
    private const val FORMAT = 1

    fun encode(values: Map<String, Any?>): String {
        val data = JSONObject()
        values.forEach { (key, value) ->
            val (type, v) = when (value) {
                is String -> "s" to value
                is Int -> "i" to value
                is Long -> "l" to value
                is Float -> "f" to value.toDouble()
                is Boolean -> "b" to value
                is Set<*> -> "set" to JSONArray(value.toList())
                else -> return@forEach
            }
            data.put(key, JSONObject().put("t", type).put("v", v))
        }
        return JSONObject().put("app", APP).put("format", FORMAT).put("data", data).toString(2)
    }

    /** Falla si el archivo no es una copia válida: así no se borra nada por error. */
    fun decode(json: String): Map<String, Any> {
        val root = JSONObject(json)
        require(root.optString("app") == APP) { "No es una copia de Tablero+" }
        require(root.getInt("format") <= FORMAT) { "La copia es de una versión más nueva" }
        val data = root.getJSONObject("data")
        return data.keys().asSequence().associateWith { key ->
            val item = data.getJSONObject(key)
            when (val type = item.getString("t")) {
                "s" -> item.getString("v")
                "i" -> item.getInt("v")
                "l" -> item.getLong("v")
                "f" -> item.getDouble("v").toFloat()
                "b" -> item.getBoolean("v")
                "set" -> item.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                else -> throw IllegalArgumentException("Tipo desconocido: $type")
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun restore(prefs: SharedPreferences, values: Map<String, Any>) {
        val e = prefs.edit().clear()
        values.forEach { (key, v) ->
            when (v) {
                is String -> e.putString(key, v)
                is Int -> e.putInt(key, v)
                is Long -> e.putLong(key, v)
                is Float -> e.putFloat(key, v)
                is Boolean -> e.putBoolean(key, v)
                is Set<*> -> e.putStringSet(key, v as Set<String>)
            }
        }
        e.commit()
    }
}
