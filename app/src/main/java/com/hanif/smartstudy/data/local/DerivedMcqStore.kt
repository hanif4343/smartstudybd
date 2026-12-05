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
    }

    suspend fun getAll(): Map<String, DerivedMcq> {
        val json = context.dataStore.data.first()[KEY]
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, DerivedMcq>>() {}.type
            gson.fromJson<Map<String, DerivedMcq>>(json, type) ?: emptyMap()
        } catch (e: Exception) { emptyMap() }
    }

    suspend fun putAll(items: List<DerivedMcq>) {
        if (items.isEmpty()) return
        val all = getAll().toMutableMap()
        items.forEach { all[it.sourceQuestionId] = it }
        context.dataStore.edit { it[KEY] = gson.toJson(all) }
    }
}
