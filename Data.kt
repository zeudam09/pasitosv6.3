package com.pasitos.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Un dia de pasos. La fecha es ISO (yyyy-MM-dd) y la meta queda fija para ese dia. */
data class Day(
    val date: String,
    val steps: Int,
    val goal: Int,
    val rest: Boolean = false   // dia de descanso: protege la racha
)

/** Guarda todos los dias en el telefono (sin base de datos externa). */
class DayStore private constructor(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("pasitos_days", Context.MODE_PRIVATE)
    private val _days = MutableStateFlow(load())
    val days: StateFlow<List<Day>> = _days

    private fun load(): List<Day> {
        val raw = prefs.getString("days", null) ?: return emptyList()
        val arr = JSONArray(raw)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Day(o.getString("date"), o.getInt("steps"), o.getInt("goal"), o.optBoolean("rest", false))
        }.sortedByDescending { it.date }
    }

    /** Borra todos los dias guardados (boton "Borrar mis datos"). */
    @Synchronized
    fun clear() {
        prefs.edit().clear().apply()
        _days.value = emptyList()
    }

    fun get(date: String): Day? = _days.value.firstOrNull { it.date == date }

    @Synchronized
    fun upsert(day: Day) {
        val list = (_days.value.filter { it.date != day.date } + day).sortedByDescending { it.date }
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("date", it.date).put("steps", it.steps)
                    .put("goal", it.goal).put("rest", it.rest)
            )
        }
        prefs.edit().putString("days", arr.toString()).apply()
        _days.value = list
    }

    companion object {
        @Volatile private var inst: DayStore? = null
        fun get(c: Context): DayStore = inst ?: synchronized(this) {
            inst ?: DayStore(c.applicationContext).also { inst = it }
        }
    }
}
