package com.ns.adhkari.data

import android.content.Context
import com.ns.adhkari.model.AdhkarCategory
import com.ns.adhkari.model.AdhkarDataset
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.DhikrItem
import com.squareup.moshi.Moshi

class AdhkarRepository(private val context: Context) {

    fun loadDataset(): AdhkarDataset {
        cachedDataset?.let { return it }
        return synchronized(cacheLock) {
            cachedDataset ?: run {
                val jsonText = context.applicationContext.assets.open("data/adhkar.json")
                    .bufferedReader()
                    .use { it.readText() }
                parseDataset(jsonText).also { cachedDataset = it }
            }
        }
    }

    fun getItemsForPeriod(period: AdhkarPeriod): List<DhikrItem> {
        val dataset = loadDataset()
        return dataset.items
            .filter { it.period == period.key || it.period == "both" }
            .sortedWith(compareBy<DhikrItem> { it.sortOrder }.thenBy { it.id })
    }

    fun getItemsForCategory(category: AdhkarCategory): List<DhikrItem> {
        val dataset = loadDataset()
        return dataset.items
            .filter { it.period == category.key }
            .sortedWith(compareBy<DhikrItem> { it.sortOrder }.thenBy { it.id })
    }

    fun getRecoveryItems(): List<DhikrItem> {
        val dataset = loadDataset()
        return dataset.items
            .filter { it.isRecoveryCore }
            .sortedBy { it.sortOrder }
            .take(3)
    }

    fun getMiniAdhkar(): List<String> = loadDataset().miniAdhkar

    companion object {
        private val cacheLock = Any()
        @Volatile
        private var cachedDataset: AdhkarDataset? = null
        private val moshi: Moshi = Moshi.Builder().build()
        private val adapter = moshi.adapter(AdhkarDataset::class.java)

        fun parseDataset(jsonText: String): AdhkarDataset {
            val raw = adapter.fromJson(jsonText) ?: return AdhkarDataset(emptyList(), emptyList())
            return raw.copy(items = raw.items.distinctBy { it.id })
        }
    }
}
