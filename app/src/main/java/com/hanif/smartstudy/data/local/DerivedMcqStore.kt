package com.hanif.smartstudy.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.hanif.smartstudy.data.remote.DerivedMcq
import com.hanif.smartstudy.util.dataStore
import kotlinx.coroutines.flow.first

/**
 * যাচাই-পাস করা Derived MCQ-র ক্যাশ (source Written প্রশ্নের id → DerivedMcq)।
 * একবার তৈরি হলে Model Test আর AI ডাকে না — ক্যাশ থেকেই প্রশ্ন আসে।
 */
class DerivedMcqStore(private val context: Context) {
    private val gson = Gson()

    companion object {
        private val KEY = stringPreferencesKey("derived_mcq_json")
        // v2: পুরনো ভুল skip গুলো বাতিল — নতুন নিয়মে আবার চেষ্টা হবে
        private val SKIP_KEY = stringPreferencesKey("derived_mcq_skipped_json_v2")
    }

    suspend fun getAll(): Map<String, DerivedMcq> {
        val json = context.dataStore.data.first()[KEY]
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, DerivedMcq>>() {}.type
            gson.fromJson<Map<String, DerivedMcq>>(json, type) ?: emptyMap()
        } catch (e: Exception) { emptyMap() }
    }

    /** যেসব প্রশ্ন MCQ করা যাবে না বলে চিহ্নিত — এদের জন্য আর AI ডাকা হয় না */
    suspend fun getSkipped(): Set<String> {
        val json = context.dataStore.data.first()[SKIP_KEY]
        if (json.isNullOrBlank()) return emptySet()
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            (gson.fromJson<List<String>>(json, type) ?: emptyList()).toSet()
        } catch (e: Exception) { emptySet() }
    }

    suspend fun putSkipped(ids: List<String>) {
        if (ids.isEmpty()) return
        val all = getSkipped() + ids
        context.dataStore.edit { it[SKIP_KEY] = gson.toJson(all.toList()) }
    }

    suspend fun putAll(items: List<DerivedMcq>) {
        if (items.isEmpty()) return
        val all = getAll().toMutableMap()
        items.forEach { all[it.sourceQuestionId] = it }
        context.dataStore.edit { it[KEY] = gson.toJson(all) }
    }
}
