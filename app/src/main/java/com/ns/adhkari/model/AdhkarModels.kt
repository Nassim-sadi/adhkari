package com.ns.adhkari.model

import androidx.compose.runtime.Immutable
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class AdhkarPeriod(val key: String, val titleAr: String) {
    MORNING("morning", "أذكار الصباح"),
    EVENING("evening", "أذكار المساء");

    companion object {
        fun fromKey(key: String?): AdhkarPeriod =
            entries.firstOrNull { it.key == key } ?: MORNING
    }
}

enum class AdhkarCategory(val key: String, val titleAr: String, val subtitleAr: String) {
    SLEEP("sleep", "أذكار النوم", "حصن المسلم قبل المنام"),
    POST_PRAYER("post_prayer", "أذكار بعد الصلاة", "الأذكار المسنونة عقب السلام"),
    WAKING("waking", "أذكار الاستيقاظ", "الذكر عند الاستيقاظ من النوم"),
    DUAS("duas", "أدعية مختارة", "جوامع الدعاء من القرآن والسنة");

    companion object {
        fun fromKey(key: String?): AdhkarCategory? =
            entries.firstOrNull { it.key == key }
    }
}

enum class SalatType(
    val key: String,
    val titleAr: String,
    val subtitleAr: String,
    val hasExtraAdhkar: Boolean
) {
    FAJR(
        key = "fajr",
        titleAr = "صلاة الفجر",
        subtitleAr = "التهليل 10× • المعوذات 3× • دعاء العلم النافع",
        hasExtraAdhkar = true
    ),
    DHUHR(
        key = "dhuhr",
        titleAr = "صلاة الظهر",
        subtitleAr = "الأذكار المسنونة عقب السلام • المعوذات 1×",
        hasExtraAdhkar = false
    ),
    ASR(
        key = "asr",
        titleAr = "صلاة العصر",
        subtitleAr = "الأذكار المسنونة عقب السلام • المعوذات 1×",
        hasExtraAdhkar = false
    ),
    MAGHRIB(
        key = "maghrib",
        titleAr = "صلاة المغرب",
        subtitleAr = "التهليل 10× • المعوذات 3×",
        hasExtraAdhkar = true
    ),
    ISHA(
        key = "isha",
        titleAr = "صلاة العشاء",
        subtitleAr = "الأذكار المسنونة عقب السلام • المعوذات 1×",
        hasExtraAdhkar = false
    );

    companion object {
        fun fromKey(key: String?): SalatType? =
            entries.firstOrNull { it.key == key }
    }
}

enum class SessionStatus(val labelAr: String) {
    PENDING("لم تبدأ"),
    IN_PROGRESS("قيد القراءة"),
    DONE("مكتملة ✓")
}

enum class ArabicFontChoice(val id: String, val displayNameAr: String) {
    AMIRI("amiri", "أميري (Amiri)"),
    NOTO_NASKH("noto_naskh", "نسخ عربي (Noto Naskh)"),
    SCHEHERAZADE("scheherazade", "شهرزاد (Scheherazade)");

    companion object {
        fun fromId(id: String?): ArabicFontChoice =
            entries.firstOrNull { it.id == id } ?: AMIRI
    }
}

enum class ThemeChoice(val id: String, val displayNameAr: String) {
    SYSTEM("system", "حسب النظام"),
    LIGHT("light", "نهاري"),
    DARK("dark", "ليلي"),
    OLED_BLACK("oled_black", "أسود OLED");

    companion object {
        fun fromId(id: String?): ThemeChoice =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class StreakRule(val id: String, val displayNameAr: String, val descriptionAr: String) {
    ONE_DHIKR(
        id = "one_dhikr",
        displayNameAr = "ذِكر واحد يومياً (موصى به)",
        descriptionAr = "يكفي إتمام ذِكر واحد لحفظ السلسلة، وإتمام الصباح والمساء معاً يشعل الشعلة المضاعفة."
    ),
    ONE_SESSION(
        id = "one_session",
        displayNameAr = "جلسة واحدة يومياً",
        descriptionAr = "يكفي إتمام الصباح أو المساء للحفاظ على السلسلة، وإتمامهما معاً يشعل الشعلة المضاعفة."
    ),
    BOTH_SESSIONS(
        id = "both_sessions",
        displayNameAr = "الجلسَتان معاً يومياً",
        descriptionAr = "يتطلب إتمام أذكار الصباح والمساء معاً لاحتساب اليوم في السلسلة."
    );

    companion object {
        fun fromId(id: String?): StreakRule =
            entries.firstOrNull { it.id == id } ?: ONE_DHIKR
    }
}

enum class ReaderViewMode(val id: String, val labelAr: String) {
    VERTICAL_LIST("vertical", "قائمة عمودية"),
    SINGLE_CARD_SWIPE("swipe", "بطاقة واحدة");

    companion object {
        fun fromId(id: String?): ReaderViewMode =
            entries.firstOrNull { it.id == id } ?: VERTICAL_LIST
    }
}

private val VerseMarkerSpanRegex = Regex("""\uFD3F[^\uFD3E]*\uFD3E|سورة\s+[^:\n—]+:\s*[0-9\u0660-\u0669]+(?:\s*[-–]\s*[0-9\u0660-\u0669]+)?""")

enum class VerseNumberStyle(val id: String, val displayNameAr: String) {
    WESTERN("western", "أرقام غربية (123)"),
    ARABIC_INDIC("arabic_indic", "أرقام شرقية (١٢٣)");

    fun formatDigits(digits: String): String = when (this) {
        WESTERN -> buildString(digits.length) {
            digits.forEach { ch ->
                append(if (ch in '\u0660'..'\u0669') ('0' + (ch - '\u0660')) else ch)
            }
        }
        ARABIC_INDIC -> buildString(digits.length) {
            digits.forEach { ch ->
                append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch)
            }
        }
    }

    fun formatVerseMarkers(text: String): String {
        if (text.indexOf('\uFD3F') < 0 && !text.contains("سورة")) return text
        return VerseMarkerSpanRegex.replace(text) { match -> formatDigits(match.value) }
    }

    companion object {
        fun fromId(id: String?): VerseNumberStyle =
            entries.firstOrNull { it.id == id } ?: WESTERN
    }
}

enum class CompanionMood {
    SUPER_FLAME,
    HAPPY_FLAME,
    GRACE_EMBER,
    SAD_SMOKE,
    TEARY_ASH,
    CRYING_COLD
}

@Immutable
@JsonClass(generateAdapter = true)
data class DhikrItem(
    val id: String,
    val period: String,
    val title: String,
    val arabic: String,
    val arabicPlain: String = arabic,
    val reference: String = "",
    val source: String = "",
    val virtue: String = "",
    val targetCount: Int,
    val sortOrder: Int,
    val isRecoveryCore: Boolean = false
)

@Immutable
@JsonClass(generateAdapter = true)
data class AdhkarDataset(
    @Json(name = "adhkar") val items: List<DhikrItem>,
    val miniAdhkar: List<String> = emptyList()
)

@Immutable
data class ReminderSlot(
    val id: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true
)

@Immutable
data class QueuedOverlayPopup(
    val id: String,
    val text: String,
    val kind: String,
    val createdAtEpochMillis: Long
)

@Immutable
data class SnoozeEntry(
    val id: String,
    val period: AdhkarPeriod,
    val triggerAtEpochMillis: Long
)

@Immutable
data class ReminderConfig(
    val morningSlots: List<ReminderSlot> = defaultMorningSlots(),
    val eveningSlots: List<ReminderSlot> = defaultEveningSlots(),
    val smartSameDayAutoCancel: Boolean = true,
    val miniRemindersEnabled: Boolean = true,
    val miniReminderSlots: List<ReminderSlot> = defaultMiniSlots(),
    val hourlyRandomEnabled: Boolean = true,
    val hourlyIntervalMinutes: Int = 60,
    val hourlyStartHour: Int = 8,
    val hourlyEndHour: Int = 22,
    val overlayBubbleEnabled: Boolean = false,
    val activeSnoozes: List<SnoozeEntry> = emptyList()
) {
    companion object {
        fun defaultMorningSlots() = listOf(
            ReminderSlot(id = "m_1", hour = 6, minute = 15, enabled = true),
            ReminderSlot(id = "m_2", hour = 8, minute = 30, enabled = true)
        )

        fun defaultEveningSlots() = listOf(
            ReminderSlot(id = "e_1", hour = 17, minute = 30, enabled = true),
            ReminderSlot(id = "e_2", hour = 20, minute = 0, enabled = true)
        )

        fun defaultMiniSlots() = listOf(
            ReminderSlot(id = "d_1", hour = 10, minute = 30, enabled = true),
            ReminderSlot(id = "d_2", hour = 13, minute = 30, enabled = true),
            ReminderSlot(id = "d_3", hour = 16, minute = 30, enabled = true)
        )
    }
}

@Immutable
data class AppSettings(
    val fontChoice: ArabicFontChoice = ArabicFontChoice.AMIRI,
    val fontSizeSp: Float = 22f,
    val lineHeightMultiplier: Float = 1.75f,
    val showTashkeel: Boolean = true,
    val verseNumberStyle: VerseNumberStyle = VerseNumberStyle.WESTERN,
    val showReferences: Boolean = true,
    val tapAnywhereToCount: Boolean = true,
    val autoAdvanceOnComplete: Boolean = true,
    val hapticOnTap: Boolean = true,
    val completionChime: Boolean = true,
    val streakRule: StreakRule = StreakRule.ONE_DHIKR,
    val themeChoice: ThemeChoice = ThemeChoice.SYSTEM,
    val preferredViewMode: ReaderViewMode = ReaderViewMode.VERTICAL_LIST,
    val onboardingCompleted: Boolean = false
)

@Immutable
data class DailySessionProgress(
    val logicalDate: String,
    val morningRemaining: Map<String, Int> = emptyMap(),
    val eveningRemaining: Map<String, Int> = emptyMap(),
    val morningCompleted: Boolean = false,
    val eveningCompleted: Boolean = false,
    val morningCountedForStreak: Boolean = false,
    val eveningCountedForStreak: Boolean = false
)

@Immutable
data class StreakState(
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastActiveLogicalDate: String? = null,
    val lastDoubleLogicalDate: String? = null,
    val activeHistoryDates: Set<String> = emptySet(),
    val doubleHistoryDates: Set<String> = emptySet()
) {
    companion object {
        fun formatDaysAr(days: Int): String = when (days) {
            0 -> "0 يوم"
            1 -> "يوم واحد"
            2 -> "يومان"
            in 3..10 -> "$days أيام"
            else -> "$days يوماً"
        }
    }
}

enum class DayActivityLevel {
    NONE,
    ACTIVE,
    DOUBLE
}

@Immutable
data class DayActivity(
    val logicalDate: String,
    val labelAr: String,
    val level: DayActivityLevel,
    val isToday: Boolean
)

@Immutable
data class StreakRevertSnapshot(
    val todayLogicalDate: String,
    val sourceKey: String,
    val previousStreak: StreakState
)

@Immutable
data class CompanionStatus(
    val mood: CompanionMood,
    val daysMissed: Int,
    val isDoubleActiveToday: Boolean,
    val headlineAr: String,
    val subtitleAr: String,
    val canStartQuickRecovery: Boolean
)

@Immutable
data class TasbihStep(
    val phraseAr: String,
    val shortLabelAr: String,
    val count: Int
)

@Immutable
data class TasbihPreset(
    val id: String,
    val phraseAr: String,
    val subtitleAr: String = "",
    val targetCount: Int = 33,
    val isCustom: Boolean = false,
    val sequenceSteps: List<TasbihStep> = emptyList()
) {
    val isSequence: Boolean get() = sequenceSteps.isNotEmpty()
}

@Immutable
data class TasbihState(
    val presets: List<TasbihPreset> = defaultPresets(),
    val selectedPresetId: String = "tasbih_post_prayer_100",
    val currentCount: Int = 0,
    val completedRounds: Int = 0,
    val todayCount: Int = 0,
    val totalAllTimeCount: Long = 0L,
    val todayLogicalDate: String = "",
    val hapticEnabled: Boolean = true
) {
    val activePreset: TasbihPreset
        get() = presets.firstOrNull { it.id == selectedPresetId } ?: presets.firstOrNull() ?: defaultPresets().first()

    companion object {
        const val POST_PRAYER_SEQUENCE_ID = "tasbih_post_prayer_100"

        fun postPrayerPreset() = TasbihPreset(
            id = POST_PRAYER_SEQUENCE_ID,
            phraseAr = "تسبيح دُبُر الصلاة (33+33+33+1)",
            subtitleAr = "السُّنَّة بعد كل صلاة • 100 تسبيحة",
            targetCount = 100,
            isCustom = false,
            sequenceSteps = listOf(
                TasbihStep(
                    phraseAr = "سُبْحَانَ اللَّهِ",
                    shortLabelAr = "سبحان الله (33)",
                    count = 33
                ),
                TasbihStep(
                    phraseAr = "الْحَمْدُ لِلَّهِ",
                    shortLabelAr = "الحمد لله (33)",
                    count = 33
                ),
                TasbihStep(
                    phraseAr = "اللَّهُ أَكْبَرُ",
                    shortLabelAr = "الله أكبر (33)",
                    count = 33
                ),
                TasbihStep(
                    phraseAr = "لَا إِلَٰهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَىٰ كُلِّ شَيْءٍ قَدِيرٌ",
                    shortLabelAr = "تمام المائة (1)",
                    count = 1
                )
            )
        )

        fun defaultPresets(): List<TasbihPreset> = listOf(
            postPrayerPreset(),
            TasbihPreset(
                id = "tasbih_subhanallah",
                phraseAr = "سُبْحَانَ اللَّهِ",
                subtitleAr = "تسبيح • 33 مرة",
                targetCount = 33,
                isCustom = false
            ),
            TasbihPreset(
                id = "tasbih_alhamdulillah",
                phraseAr = "الْحَمْدُ لِلَّهِ",
                subtitleAr = "تحميد • 33 مرة",
                targetCount = 33,
                isCustom = false
            ),
            TasbihPreset(
                id = "tasbih_allahuakbar",
                phraseAr = "اللَّهُ أَكْبَرُ",
                subtitleAr = "تكبير • 33 مرة",
                targetCount = 33,
                isCustom = false
            ),
            TasbihPreset(
                id = "tasbih_istighfar",
                phraseAr = "أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ وَأَتُوبُ إِلَيْهِ",
                subtitleAr = "استغفار • 100 مرة",
                targetCount = 100,
                isCustom = false
            ),
            TasbihPreset(
                id = "tasbih_tahlil",
                phraseAr = "لَا إِلَٰهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَىٰ كُلِّ شَيْءٍ قَدِيرٌ",
                subtitleAr = "تهليل • 100 مرة",
                targetCount = 100,
                isCustom = false
            ),
            TasbihPreset(
                id = "tasbih_salawat",
                phraseAr = "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
                subtitleAr = "الصلاة على النبي ﷺ • 100 مرة",
                targetCount = 100,
                isCustom = false
            ),
            TasbihPreset(
                id = "tasbih_hawqala",
                phraseAr = "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
                subtitleAr = "كنز من كنوز الجنة • 33 مرة",
                targetCount = 33,
                isCustom = false
            )
        )
    }
}
