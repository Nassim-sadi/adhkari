package com.ns.adhkari.data

import android.content.Context
import com.ns.adhkari.model.AdhkarCategory
import com.ns.adhkari.model.AdhkarDataset
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.model.SalatType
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

    fun getItemsForSalat(salat: SalatType): List<DhikrItem> =
        itemsForSalat(loadDataset(), salat)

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

        fun itemsForSalat(dataset: AdhkarDataset, salat: SalatType): List<DhikrItem> {
            val byId = dataset.items.associateBy { it.id }
            val isFajrOrMaghrib = salat == SalatType.FAJR || salat == SalatType.MAGHRIB
            val muawidhatCount = if (isFajrOrMaghrib) 3 else 1

            val ordered = mutableListOf<DhikrItem>()
            fun addById(id: String, transform: ((DhikrItem) -> DhikrItem)? = null) {
                val item = byId[id] ?: return
                ordered.add(if (transform != null) transform(item) else item)
            }

            addById("prayer_istighfar_3")
            addById("prayer_la_ilaha_la_mania")
            addById("prayer_aini_ala_dhikrika")

            if (isFajrOrMaghrib) {
                addById("prayer_tahlil_yuhyi_10")
            }

            addById("prayer_ayat_al_kursi")

            listOf("al_ikhlas", "al_falaq", "an_nas").forEach { surahId ->
                addById(surahId) { item ->
                    item.copy(
                        id = "prayer_${salat.key}_${item.id}",
                        period = "post_prayer",
                        targetCount = muawidhatCount,
                        virtue = if (isFajrOrMaghrib) {
                            "تُقرأ ثلاث مرات بعد صلاتي الفجر والمغرب، ومرة واحدة بعد بقية الصلوات المكتوبة."
                        } else {
                            "تُقرأ مرة واحدة بعد صلوات الظهر والعصر والعشاء، وثلاث مرات بعد الفجر والمغرب."
                        }
                    )
                }
            }

            addById("prayer_tasbih_33")
            addById("prayer_tahmid_33")
            addById("prayer_takbir_33")
            addById("prayer_tamam_100")

            if (salat == SalatType.FAJR) {
                addById("morning_ilman_nafian") { item ->
                    item.copy(
                        id = "prayer_fajr_ilman_nafian",
                        period = "post_prayer",
                        title = "سؤال العلم النافع (بعد صلاة الفجر)"
                    )
                }
            }

            return ordered.mapIndexed { idx, item -> item.copy(sortOrder = idx + 1) }
        }
    }
}
