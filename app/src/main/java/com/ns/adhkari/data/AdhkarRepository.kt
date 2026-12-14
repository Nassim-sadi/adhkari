package com.ns.adhkari.data

import android.content.Context
import com.ns.adhkari.model.AdhkarCategory
import com.ns.adhkari.model.AdhkarDataset
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.DhikrItem
import com.squareup.moshi.Moshi

class AdhkarRepository(private val context: Context) {

    @Volatile
    private var cachedDataset: AdhkarDataset? = null

    fun loadDataset(): AdhkarDataset {
        cachedDataset?.let { return it }
        val jsonText = context.assets.open("data/adhkar.json").bufferedReader().use { it.readText() }
        val parsed = parseDataset(jsonText)
        cachedDataset = parsed
        return parsed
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
        private val moshi: Moshi = Moshi.Builder().build()
        private val adapter = moshi.adapter(AdhkarDataset::class.java)

        fun parseDataset(jsonText: String): AdhkarDataset =
            adapter.fromJson(jsonText) ?: AdhkarDataset(emptyList(), emptyList())
    }
}
