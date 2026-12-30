package com.ns.adhkari

import com.ns.adhkari.logic.DailyResetCalculator
import com.ns.adhkari.logic.SessionTracker
import com.ns.adhkari.logic.StreakEngine
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.CompanionMood
import com.ns.adhkari.model.DailySessionProgress
import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.model.StreakRule
import com.ns.adhkari.model.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ExampleUnitTest {

    @Test
    fun `daily reset uses 0300 AM cutoff`() {
        val tz = TimeZone.getTimeZone("UTC")
        val beforeCutoff = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 14, 2, 59, 0)
        }.timeInMillis
        val afterCutoff = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 14, 3, 1, 0)
        }.timeInMillis

        assertEquals("2026-12-13", DailyResetCalculator.logicalDateFor(beforeCutoff, tz))
        assertEquals("2026-12-14", DailyResetCalculator.logicalDateFor(afterCutoff, tz))
    }

    @Test
    fun `streak avoids double counting on reset and recompletion`() {
        val today = "2026-12-14"
        val initialStreak = StreakState(
            currentStreak = 4,
            bestStreak = 4,
            lastActiveLogicalDate = "2026-12-13"
        )
        val firstOutcome = StreakEngine.onSessionCompleted(
            streakState = initialStreak,
            progress = DailySessionProgress(logicalDate = today),
            period = AdhkarPeriod.MORNING,
            rule = StreakRule.ONE_SESSION,
            todayLogicalDate = today
        )
        assertTrue(firstOutcome.streakIncremented)
        assertEquals(5, firstOutcome.updatedStreak.currentStreak)

        // Reset Morning and complete again on same logical day -> must stay 5
        val resetProgress = firstOutcome.updatedProgress.copy(morningCompleted = false)
        val secondOutcome = StreakEngine.onSessionCompleted(
            streakState = firstOutcome.updatedStreak,
            progress = resetProgress,
            period = AdhkarPeriod.MORNING,
            rule = StreakRule.ONE_SESSION,
            todayLogicalDate = today
        )
        assertFalse(secondOutcome.streakIncremented)
        assertEquals(5, secondOutcome.updatedStreak.currentStreak)
    }

    @Test
    fun `seven day progressive companion mood transitions accurately`() {
        val today = "2026-12-14"
        val emptyProgress = DailySessionProgress(logicalDate = today)

        val oneDayMissed = StreakEngine.evaluateCompanion(
            StreakState(currentStreak = 3, bestStreak = 5, lastActiveLogicalDate = "2026-12-12"),
            emptyProgress,
            StreakRule.ONE_SESSION,
            today
        )
        assertEquals(CompanionMood.GRACE_EMBER, oneDayMissed.mood)

        val twoDaysMissed = StreakEngine.evaluateCompanion(
            StreakState(currentStreak = 3, bestStreak = 5, lastActiveLogicalDate = "2026-12-11"),
            emptyProgress,
            StreakRule.ONE_SESSION,
            today
        )
        assertEquals(CompanionMood.SAD_SMOKE, twoDaysMissed.mood)

        val fourDaysMissed = StreakEngine.evaluateCompanion(
            StreakState(currentStreak = 3, bestStreak = 5, lastActiveLogicalDate = "2026-12-09"),
            emptyProgress,
            StreakRule.ONE_SESSION,
            today
        )
        assertEquals(CompanionMood.TEARY_ASH, fourDaysMissed.mood)

        val sixDaysMissed = StreakEngine.evaluateCompanion(
            StreakState(currentStreak = 3, bestStreak = 5, lastActiveLogicalDate = "2026-12-07"),
            emptyProgress,
            StreakRule.ONE_SESSION,
            today
        )
        assertEquals(CompanionMood.CRYING_COLD, sixDaysMissed.mood)
        assertTrue(sixDaysMissed.canStartQuickRecovery)
    }

    @Test
    fun `session tracker decrements and completes remaining`() {
        val items = listOf(
            DhikrItem("a", "both", "أ", "أ", "أ", "", "", "", targetCount = 3, sortOrder = 1),
            DhikrItem("b", "both", "ب", "ب", "ب", "", "", "", targetCount = 1, sortOrder = 2)
        )
        val map1 = SessionTracker.decrementItem(items[0], emptyMap())
        assertEquals(2, SessionTracker.remainingFor(items[0], map1))
        val mapDone = SessionTracker.markAllRemainingDone(items, map1)
        assertTrue(SessionTracker.isSessionComplete(items, mapDone, alreadyMarkedComplete = false))
    }

    @Test
    fun `bundled adhkar json parses cleanly with morning evening and recovery items`() {
        val candidates = listOf(
            java.io.File("src/main/assets/data/adhkar.json"),
            java.io.File("app/src/main/assets/data/adhkar.json")
        )
        val jsonFile = candidates.first { it.exists() }
        val dataset = com.ns.adhkari.data.AdhkarRepository.parseDataset(jsonFile.readText())
        val morning = dataset.items.filter { it.period == "morning" || it.period == "both" }
        val evening = dataset.items.filter { it.period == "evening" || it.period == "both" }
        val recovery = dataset.items.filter { it.isRecoveryCore }

        assertTrue(morning.size >= 18)
        assertTrue(evening.size >= 18)
        assertEquals(3, recovery.size)
        assertTrue(dataset.miniAdhkar.isNotEmpty())
        assertTrue(morning.any { it.id == "morning_asbahna" })
        assertTrue(evening.any { it.id == "evening_amsayna" })
        assertTrue(dataset.items.any { it.period == "sleep" })
        assertTrue(dataset.items.any { it.period == "post_prayer" })
        assertTrue(dataset.items.any { it.period == "waking" })
        assertTrue(dataset.items.any { it.period == "duas" })
        assertTrue(dataset.items.all { it.arabic.isNotBlank() && it.arabicPlain.isNotBlank() && it.targetCount >= 1 })
    }

    @Test
    fun `quranic adhkar include numbered verse markers and clear separation`() {
        val candidates = listOf(
            java.io.File("src/main/assets/data/adhkar.json"),
            java.io.File("app/src/main/assets/data/adhkar.json")
        )
        val jsonFile = candidates.first { it.exists() }
        val dataset = com.ns.adhkari.data.AdhkarRepository.parseDataset(jsonFile.readText())

        assertTrue(dataset.items.none { it.arabic.contains('\u06DD') || it.arabicPlain.contains('\u06DD') })
        assertTrue(dataset.miniAdhkar.none { it.contains('\u06DD') })

        val byId = dataset.items.associateBy { it.id }
        val expectedMarkers = mapOf(
            "ayat_al_kursi" to listOf("﴿255﴾"),
            "sleep_ayat_al_kursi" to listOf("﴿255﴾"),
            "prayer_ayat_al_kursi" to listOf("﴿255﴾"),
            "duas_rabbana_atina" to listOf("﴿201﴾"),
            "al_ikhlas" to listOf("﴿1﴾", "﴿2﴾", "﴿3﴾", "﴿4﴾"),
            "al_falaq" to listOf("﴿1﴾", "﴿2﴾", "﴿3﴾", "﴿4﴾", "﴿5﴾"),
            "an_nas" to listOf("﴿1﴾", "﴿2﴾", "﴿3﴾", "﴿4﴾", "﴿5﴾", "﴿6﴾"),
            "sleep_amana_rasul" to listOf("﴿285﴾", "﴿286﴾")
        )
        expectedMarkers.forEach { (id, markers) ->
            val item = byId.getValue(id)
            markers.forEach { marker ->
                assertTrue("$id arabic missing $marker", item.arabic.contains(marker))
                assertTrue("$id arabicPlain missing $marker", item.arabicPlain.contains(marker))
            }
        }
        val amana = byId.getValue("sleep_amana_rasul")
        assertTrue(amana.arabic.contains("﴿285﴾\n"))
        assertTrue(amana.arabicPlain.contains("﴿285﴾\n"))
        listOf("ayat_al_kursi", "sleep_ayat_al_kursi", "prayer_ayat_al_kursi").forEach { id ->
            val kurs = byId.getValue(id)
            val expectedLines = if (id == "ayat_al_kursi") 2 else 1
            assertEquals("$id arabic should flow naturally", expectedLines, kurs.arabic.split('\n').size)
            assertEquals("$id arabicPlain should flow naturally", expectedLines, kurs.arabicPlain.split('\n').size)
            assertTrue("$id arabic should keep waqf marks", kurs.arabic.contains('\u06DA'))
            assertTrue("$id arabicPlain should include bullet separators", kurs.arabicPlain.contains("•"))
        }
        val postPrayer = dataset.items.filter { it.period == com.ns.adhkari.model.AdhkarCategory.POST_PRAYER.key }
        assertEquals(8, postPrayer.size)
        assertTrue(postPrayer.any { it.id == "prayer_ayat_al_kursi" })
        assertTrue(dataset.miniAdhkar.any { it.contains("(5)") && it.contains("(6)") })
        assertTrue(dataset.miniAdhkar.any { it.contains("(2)") && it.contains("(3)") })
        val arabicIndicDigits = Regex("[\\u0660-\\u0669]")
        assertTrue(dataset.items.none { arabicIndicDigits.containsMatchIn(it.arabic) || arabicIndicDigits.containsMatchIn(it.arabicPlain) })
        assertTrue(dataset.miniAdhkar.none { arabicIndicDigits.containsMatchIn(it) })
    }

    @Test
    fun `verse number style toggles between western and arabic indic markers without touching hadith numbers`() {
        val sample = "وَهُوَ الْعَلِيُّ الْعَظِيمُ ﴿255﴾ — سورة البقرة: 255 — رواه البخاري (2311)"
        val arabicIndic = com.ns.adhkari.model.VerseNumberStyle.ARABIC_INDIC.formatVerseMarkers(sample)
        assertEquals("وَهُوَ الْعَلِيُّ الْعَظِيمُ ﴿٢٥٥﴾ — سورة البقرة: ٢٥٥ — رواه البخاري (2311)", arabicIndic)
        assertEquals(sample, com.ns.adhkari.model.VerseNumberStyle.WESTERN.formatVerseMarkers(arabicIndic))

        val rangeRef = "سورة البقرة: 285-286 — رواه البخاري (5009) ومسلم (808)"
        assertEquals(
            "سورة البقرة: ٢٨٥-٢٨٦ — رواه البخاري (5009) ومسلم (808)",
            com.ns.adhkari.model.VerseNumberStyle.ARABIC_INDIC.formatVerseMarkers(rangeRef)
        )

        val mini = "﴿فَإِنَّ مَعَ الْعُسْرِ يُسْرًا (5) إِنَّ مَعَ الْعُسْرِ يُسْرًا (6)﴾ — سورة الشرح: 5-6"
        val miniIndic = com.ns.adhkari.model.VerseNumberStyle.ARABIC_INDIC.formatVerseMarkers(mini)
        assertTrue(miniIndic.contains("(٥)") && miniIndic.contains("(٦)"))
        assertTrue(miniIndic.endsWith("٥-٦"))
        assertEquals(mini, com.ns.adhkari.model.VerseNumberStyle.WESTERN.formatVerseMarkers(miniIndic))
        assertEquals(com.ns.adhkari.model.VerseNumberStyle.WESTERN, com.ns.adhkari.model.VerseNumberStyle.fromId(null))
        assertEquals(com.ns.adhkari.model.VerseNumberStyle.ARABIC_INDIC, com.ns.adhkari.model.VerseNumberStyle.fromId("arabic_indic"))

        assertEquals("0 يوم", com.ns.adhkari.model.StreakState.formatDaysAr(0))
        assertEquals("يوم واحد", com.ns.adhkari.model.StreakState.formatDaysAr(1))
        assertEquals("يومان", com.ns.adhkari.model.StreakState.formatDaysAr(2))
        assertEquals("5 أيام", com.ns.adhkari.model.StreakState.formatDaysAr(5))
        assertEquals("14 يوماً", com.ns.adhkari.model.StreakState.formatDaysAr(14))
        assertTrue(com.ns.adhkari.model.SalatType.MAGHRIB.subtitleAr.contains("3×"))
    }

    @Test
    fun `post prayer salat selector builds accurate sunnah adhkar per prayer`() {
        val candidates = listOf(
            java.io.File("src/main/assets/data/adhkar.json"),
            java.io.File("app/src/main/assets/data/adhkar.json")
        )
        val dataset = com.ns.adhkari.data.AdhkarRepository.parseDataset(candidates.first { it.exists() }.readText())

        val fajr = com.ns.adhkari.data.AdhkarRepository.itemsForSalat(dataset, com.ns.adhkari.model.SalatType.FAJR)
        val dhuhr = com.ns.adhkari.data.AdhkarRepository.itemsForSalat(dataset, com.ns.adhkari.model.SalatType.DHUHR)
        val asr = com.ns.adhkari.data.AdhkarRepository.itemsForSalat(dataset, com.ns.adhkari.model.SalatType.ASR)
        val maghrib = com.ns.adhkari.data.AdhkarRepository.itemsForSalat(dataset, com.ns.adhkari.model.SalatType.MAGHRIB)
        val isha = com.ns.adhkari.data.AdhkarRepository.itemsForSalat(dataset, com.ns.adhkari.model.SalatType.ISHA)

        assertEquals(13, fajr.size)
        assertEquals(12, maghrib.size)
        assertEquals(11, dhuhr.size)
        assertEquals(11, asr.size)
        assertEquals(11, isha.size)

        // Unique IDs in every list
        listOf(fajr, dhuhr, asr, maghrib, isha).forEach { list ->
            assertEquals(list.size, list.map { it.id }.distinct().size)
        }

        // Fajr & Maghrib include 10x Tahlil with yuhyi wa yumit and 3x Mu'awwidhat
        assertTrue(fajr.any { it.id == "prayer_tahlil_yuhyi_10" && it.targetCount == 10 })
        assertTrue(maghrib.any { it.id == "prayer_tahlil_yuhyi_10" && it.targetCount == 10 })
        assertEquals(3, fajr.first { it.id.endsWith("al_ikhlas") }.targetCount)
        assertEquals(3, maghrib.first { it.id.endsWith("al_falaq") }.targetCount)
        assertTrue(fajr.any { it.id == "prayer_fajr_ilman_nafian" })
        assertFalse(maghrib.any { it.id == "prayer_fajr_ilman_nafian" })

        // Dhuhr, Asr, Isha exclude 10x yuhyi/yumit and Fajr dua, and use 1x Mu'awwidhat
        listOf(dhuhr, asr, isha).forEach { list ->
            assertFalse(list.any { it.id == "prayer_tahlil_yuhyi_10" })
            assertFalse(list.any { it.id == "prayer_fajr_ilman_nafian" })
            assertEquals(1, list.first { it.id.endsWith("al_ikhlas") }.targetCount)
            assertEquals(1, list.first { it.id.endsWith("al_falaq") }.targetCount)
            assertEquals(1, list.first { it.id.endsWith("an_nas") }.targetCount)
        }
    }

    @Test
    fun `hourly random trigger respects active window and 24h mode`() {
        val insideWindow = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 14, 10, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextInside = com.ns.adhkari.notifications.NotificationScheduler.nextHourlyTriggerMillis(
            intervalMinutes = 60,
            startHour = 8,
            endHour = 22,
            nowMillis = insideWindow
        )
        val insideResult = Calendar.getInstance().apply { timeInMillis = nextInside }
        assertEquals(11, insideResult.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, insideResult.get(Calendar.MINUTE))

        val beforeWindow = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 14, 5, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextMorning = com.ns.adhkari.notifications.NotificationScheduler.nextHourlyTriggerMillis(
            intervalMinutes = 60,
            startHour = 8,
            endHour = 22,
            nowMillis = beforeWindow
        )
        val morningResult = Calendar.getInstance().apply { timeInMillis = nextMorning }
        assertEquals(14, morningResult.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, morningResult.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, morningResult.get(Calendar.MINUTE))

        val lateNight = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 14, 21, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextDayMorning = com.ns.adhkari.notifications.NotificationScheduler.nextHourlyTriggerMillis(
            intervalMinutes = 60,
            startHour = 8,
            endHour = 22,
            nowMillis = lateNight
        )
        val nextDayResult = Calendar.getInstance().apply { timeInMillis = nextDayMorning }
        assertEquals(15, nextDayResult.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, nextDayResult.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, nextDayResult.get(Calendar.MINUTE))

        val mode24h = com.ns.adhkari.notifications.NotificationScheduler.nextHourlyTriggerMillis(
            intervalMinutes = 60,
            startHour = 0,
            endHour = 24,
            nowMillis = lateNight
        )
        val mode24hResult = Calendar.getInstance().apply { timeInMillis = mode24h }
        assertEquals(22, mode24hResult.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, mode24hResult.get(Calendar.MINUTE))
    }

    @Test
    fun `tasbih engine completes round at target wraps smoothly and supports custom presets`() {
        val today = "2026-12-14"
        var state = com.ns.adhkari.logic.TasbihEngine.onSelectPreset(
            com.ns.adhkari.model.TasbihState(todayLogicalDate = today),
            "tasbih_subhanallah"
        )

        // Tap 32 times -> not completed yet
        repeat(32) {
            val outcome = com.ns.adhkari.logic.TasbihEngine.onTap(state, today)
            assertFalse(outcome.completedRoundNow)
            state = outcome.updatedState
        }
        assertEquals(32, state.currentCount)
        assertEquals(0, state.completedRounds)

        // Tap 33rd -> hits 33/33 milestone
        val milestone = com.ns.adhkari.logic.TasbihEngine.onTap(state, today)
        assertTrue(milestone.completedRoundNow)
        state = milestone.updatedState
        assertEquals(33, state.currentCount)
        assertEquals(1, state.completedRounds)
        assertEquals(33, state.todayCount)

        // Tap 34th -> starts next round at 1
        val nextRound = com.ns.adhkari.logic.TasbihEngine.onTap(state, today)
        assertFalse(nextRound.completedRoundNow)
        state = nextRound.updatedState
        assertEquals(1, state.currentCount)
        assertEquals(1, state.completedRounds)
        assertEquals(34, state.todayCount)

        // Undo brings currentCount back to 0 and decrements todayCount
        state = com.ns.adhkari.logic.TasbihEngine.onUndo(state, today)
        assertEquals(0, state.currentCount)
        assertEquals(33, state.todayCount)

        // Add, update, and delete custom preset
        state = com.ns.adhkari.logic.TasbihEngine.onAddCustomPreset(
            state = state,
            phraseAr = "سبحان الله وبحمده",
            subtitleAr = "مائة مرة",
            targetCount = 100
        )
        val added = state.activePreset
        assertTrue(added.isCustom)
        assertEquals(100, added.targetCount)

        state = com.ns.adhkari.logic.TasbihEngine.onUpdateCustomPreset(
            state = state,
            presetId = added.id,
            phraseAr = "سبحان الله وبحمده سبحان الله العظيم",
            subtitleAr = "مفتوح",
            targetCount = 0
        )
        assertEquals(0, state.activePreset.targetCount)

        state = com.ns.adhkari.logic.TasbihEngine.onDeleteCustomPreset(state, added.id)
        assertFalse(state.presets.any { it.id == added.id })
    }

    @Test
    fun `post prayer 33 plus 33 plus 33 plus 1 sequence advances through all 4 stages to 100`() {
        val today = "2026-12-14"
        var state = com.ns.adhkari.model.TasbihState(todayLogicalDate = today)
        assertEquals(com.ns.adhkari.model.TasbihState.POST_PRAYER_SEQUENCE_ID, state.activePreset.id)

        // Stage 1: 33x SubhanAllah
        repeat(32) {
            val o = com.ns.adhkari.logic.TasbihEngine.onTap(state, today)
            assertFalse(o.stageCompletedNow)
            assertFalse(o.completedRoundNow)
            state = o.updatedState
        }
        val endStage1 = com.ns.adhkari.logic.TasbihEngine.onTap(state, today)
        assertTrue(endStage1.stageCompletedNow)
        assertFalse(endStage1.completedRoundNow)
        state = endStage1.updatedState
        val stage1Info = com.ns.adhkari.logic.TasbihEngine.resolveSequenceStage(state.activePreset, state.currentCount)!!
        assertEquals(0, stage1Info.stageIndex)
        assertEquals(33, stage1Info.stepCount)
        assertTrue(stage1Info.isStepComplete)

        // Tap 34 transitions into Stage 2: Alhamdulillah (1/33)
        val startStage2 = com.ns.adhkari.logic.TasbihEngine.onTap(state, today)
        assertFalse(startStage2.stageCompletedNow)
        state = startStage2.updatedState
        val stage2Info = com.ns.adhkari.logic.TasbihEngine.resolveSequenceStage(state.activePreset, state.currentCount)!!
        assertEquals(1, stage2Info.stageIndex)
        assertEquals(1, stage2Info.stepCount)

        // Finish Stage 2 (remaining 32) + Stage 3 (33) -> total 99
        repeat(32 + 33) {
            state = com.ns.adhkari.logic.TasbihEngine.onTap(state, today).updatedState
        }
        assertEquals(99, state.currentCount)
        val stage3Info = com.ns.adhkari.logic.TasbihEngine.resolveSequenceStage(state.activePreset, state.currentCount)!!
        assertEquals(2, stage3Info.stageIndex)
        assertEquals(33, stage3Info.stepCount)
        assertTrue(stage3Info.isStepComplete)

        // Tap 100 completes Stage 4 (1/1 La ilaha illAllah) and full round!
        val completion = com.ns.adhkari.logic.TasbihEngine.onTap(state, today)
        assertTrue(completion.completedRoundNow)
        assertFalse(completion.stageCompletedNow)
        state = completion.updatedState
        assertEquals(100, state.currentCount)
        assertEquals(1, state.completedRounds)
        val stage4Info = com.ns.adhkari.logic.TasbihEngine.resolveSequenceStage(state.activePreset, state.currentCount)!!
        assertEquals(3, stage4Info.stageIndex)
        assertEquals(1, stage4Info.stepCount)
        assertEquals(1, stage4Info.stepTarget)
    }

    @Test
    fun `session tracker estimates remaining reading minutes accurately`() {
        val thirtyWords = (1..30).joinToString(" ") { "سبحان" }
        val items = listOf(
            DhikrItem("w1", "morning", "1", thirtyWords, thirtyWords, "", "", "", targetCount = 3, sortOrder = 1),
            DhikrItem("w2", "morning", "2", thirtyWords, thirtyWords, "", "", "", targetCount = 3, sortOrder = 2)
        )
        // 180 words / 2.6 wps = 69.2s -> ceil(69.2 / 60) = 2 minutes
        assertEquals(2, SessionTracker.estimatedMinutesRemaining(items, emptyMap(), alreadyMarkedComplete = false))
        assertEquals(1, SessionTracker.estimatedMinutesRemaining(items, mapOf("w1" to 0), alreadyMarkedComplete = false))
        assertEquals(0, SessionTracker.estimatedMinutesRemaining(items, emptyMap(), alreadyMarkedComplete = true))
    }

    @Test
    fun `tasbih resets current count rounds and today count on new logical day while keeping all time total and presets`() {
        val day1 = "2026-12-14"
        val day2 = "2026-12-15"
        var state = com.ns.adhkari.logic.TasbihEngine.onAddCustomPreset(
            state = com.ns.adhkari.model.TasbihState(todayLogicalDate = day1, hapticEnabled = false),
            phraseAr = "أستغفر الله",
            subtitleAr = "مخصص",
            targetCount = 33
        )
        val customId = state.selectedPresetId
        // Complete 1 full round (33) plus 5 into the next round -> 38 total
        repeat(38) {
            state = com.ns.adhkari.logic.TasbihEngine.onTap(state, day1).updatedState
        }
        assertEquals(5, state.currentCount)
        assertEquals(1, state.completedRounds)
        assertEquals(38, state.todayCount)
        assertEquals(38L, state.totalAllTimeCount)

        // Same logical day preserves counts
        val sameDay = com.ns.adhkari.logic.TasbihEngine.normalizeForToday(state, day1)
        assertEquals(state, sameDay)

        // Next logical day resets daily counter, rounds, and todayCount while keeping total & settings
        val reset = com.ns.adhkari.logic.TasbihEngine.normalizeForToday(state, day2)
        assertEquals(0, reset.currentCount)
        assertEquals(0, reset.completedRounds)
        assertEquals(0, reset.todayCount)
        assertEquals(38L, reset.totalAllTimeCount)
        assertEquals(customId, reset.selectedPresetId)
        assertTrue(reset.presets.any { it.id == customId })
        assertFalse(reset.hapticEnabled)
        assertEquals(day2, reset.todayLogicalDate)

        // Undo on a new day cannot subtract from yesterday's all-time total
        val afterUndo = com.ns.adhkari.logic.TasbihEngine.onUndo(state, day2)
        assertEquals(0, afterUndo.currentCount)
        assertEquals(0, afterUndo.completedRounds)
        assertEquals(38L, afterUndo.totalAllTimeCount)

        // First tap on a new day starts fresh at 1/0/1 and increments all-time total
        val firstTap = com.ns.adhkari.logic.TasbihEngine.onTap(state, day2).updatedState
        assertEquals(1, firstTap.currentCount)
        assertEquals(0, firstTap.completedRounds)
        assertEquals(1, firstTap.todayCount)
        assertEquals(39L, firstTap.totalAllTimeCount)
    }

    @Test
    fun `overlay locked retry backoff grows and caps at 30 minutes`() {
        assertEquals(5L * 60_000L, com.ns.adhkari.notifications.OverlayPopupQueueManager.computeLockedRetryDelayMs(0))
        assertEquals(10L * 60_000L, com.ns.adhkari.notifications.OverlayPopupQueueManager.computeLockedRetryDelayMs(1))
        assertEquals(20L * 60_000L, com.ns.adhkari.notifications.OverlayPopupQueueManager.computeLockedRetryDelayMs(2))
        assertEquals(30L * 60_000L, com.ns.adhkari.notifications.OverlayPopupQueueManager.computeLockedRetryDelayMs(3))
        assertEquals(30L * 60_000L, com.ns.adhkari.notifications.OverlayPopupQueueManager.computeLockedRetryDelayMs(99))
    }

    @Test
    fun `streak preserves count across one day grace period and resets after two missed days`() {
        val today = "2026-12-14"
        val emptyProgress = DailySessionProgress(logicalDate = today)

        // 1 missed day (gapDays == 2): still within grace window -> count stays visible and increments on completion
        val graceState = StreakState(currentStreak = 4, bestStreak = 6, lastActiveLogicalDate = "2026-12-12")
        assertEquals(4, StreakEngine.effectiveStreakCount(graceState, today))
        val graceOutcome = StreakEngine.onSessionCompleted(
            streakState = graceState,
            progress = emptyProgress,
            period = AdhkarPeriod.MORNING,
            rule = StreakRule.ONE_SESSION,
            todayLogicalDate = today
        )
        assertTrue(graceOutcome.streakIncremented)
        assertEquals(5, graceOutcome.updatedStreak.currentStreak)
        assertEquals(6, graceOutcome.updatedStreak.bestStreak)

        // 2 missed days (gapDays == 3): grace expired -> effective count drops to 0 and restarts at 1
        val expiredState = StreakState(currentStreak = 4, bestStreak = 6, lastActiveLogicalDate = "2026-12-11")
        assertEquals(0, StreakEngine.effectiveStreakCount(expiredState, today))
        val expiredOutcome = StreakEngine.onSessionCompleted(
            streakState = expiredState,
            progress = emptyProgress,
            period = AdhkarPeriod.MORNING,
            rule = StreakRule.ONE_SESSION,
            todayLogicalDate = today
        )
        assertTrue(expiredOutcome.streakIncremented)
        assertEquals(1, expiredOutcome.updatedStreak.currentStreak)
        assertEquals(6, expiredOutcome.updatedStreak.bestStreak)

        // Backward clock jump (today earlier than lastActive): streak is preserved without resetting or incrementing
        val futureState = StreakState(currentStreak = 4, bestStreak = 6, lastActiveLogicalDate = "2026-12-16")
        assertEquals(4, StreakEngine.effectiveStreakCount(futureState, today))
        val backwardOutcome = StreakEngine.onSessionCompleted(
            streakState = futureState,
            progress = emptyProgress,
            period = AdhkarPeriod.MORNING,
            rule = StreakRule.ONE_SESSION,
            todayLogicalDate = today
        )
        assertFalse(backwardOutcome.streakIncremented)
        assertEquals(futureState, backwardOutcome.updatedStreak)
        assertEquals(futureState, StreakEngine.onQuickRecoveryCompleted(futureState, today))
    }

    @Test
    fun `hourly random trigger normalizes invalid inverted active window`() {
        val earlyMorning = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 14, 5, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val normalizedInverted = com.ns.adhkari.notifications.NotificationScheduler.nextHourlyTriggerMillis(
            intervalMinutes = 60,
            startHour = 22,
            endHour = 8,
            nowMillis = earlyMorning
        )
        val invertedResult = Calendar.getInstance().apply { timeInMillis = normalizedInverted }
        assertEquals(14, invertedResult.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, invertedResult.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, invertedResult.get(Calendar.MINUTE))

        val normalizedEqual = com.ns.adhkari.notifications.NotificationScheduler.nextHourlyTriggerMillis(
            intervalMinutes = 60,
            startHour = 12,
            endHour = 12,
            nowMillis = earlyMorning
        )
        val equalResult = Calendar.getInstance().apply { timeInMillis = normalizedEqual }
        assertEquals(8, equalResult.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, equalResult.get(Calendar.MINUTE))

        // Clamped out-of-range bounds (-5..30 -> 0..24) behave as 24h mode
        val clamped24h = com.ns.adhkari.notifications.NotificationScheduler.nextHourlyTriggerMillis(
            intervalMinutes = 60,
            startHour = -5,
            endHour = 30,
            nowMillis = earlyMorning
        )
        val clampedResult = Calendar.getInstance().apply { timeInMillis = clamped24h }
        assertEquals(6, clampedResult.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, clampedResult.get(Calendar.MINUTE))
    }

    @Test
    fun `session tracker incrementItem undoes taps and clamps at targetCount`() {
        val multiItem = DhikrItem(
            id = "test_multi",
            period = "morning",
            title = "اختبار",
            arabic = "سبحان الله",
            targetCount = 3,
            sortOrder = 1
        )
        val singleItem = multiItem.copy(id = "test_single", targetCount = 1)

        // Fresh untouched items stay at targetCount
        val initial = SessionTracker.buildInitialRemainingMap(listOf(multiItem, singleItem))
        assertEquals(initial, SessionTracker.incrementItem(multiItem, initial))
        assertEquals(initial, SessionTracker.incrementItem(singleItem, initial))

        // Un-complete a 1x dhikr
        val singleDone = SessionTracker.markItemDone(singleItem, initial)
        assertEquals(0, SessionTracker.remainingFor(singleItem, singleDone))
        val singleUndone = SessionTracker.incrementItem(singleItem, singleDone)
        assertEquals(1, SessionTracker.remainingFor(singleItem, singleUndone))

        // Step back multi-rep dhikr one tap at a time up to targetCount
        val afterTwo = SessionTracker.decrementItem(multiItem, SessionTracker.decrementItem(multiItem, initial))
        assertEquals(1, SessionTracker.remainingFor(multiItem, afterTwo))
        val afterUndo1 = SessionTracker.incrementItem(multiItem, afterTwo)
        assertEquals(2, SessionTracker.remainingFor(multiItem, afterUndo1))
        val afterUndo2 = SessionTracker.incrementItem(multiItem, afterUndo1)
        assertEquals(3, SessionTracker.remainingFor(multiItem, afterUndo2))
        assertEquals(afterUndo2, SessionTracker.incrementItem(multiItem, afterUndo2))
    }

    @Test
    fun `overlay fullscreen retry delays increase and stay bounded`() {
        val d0 = com.ns.adhkari.notifications.OverlayPopupQueueManager.computeFullscreenRetryDelayMs(0)
        val d1 = com.ns.adhkari.notifications.OverlayPopupQueueManager.computeFullscreenRetryDelayMs(1)
        val d2 = com.ns.adhkari.notifications.OverlayPopupQueueManager.computeFullscreenRetryDelayMs(2)
        val d3 = com.ns.adhkari.notifications.OverlayPopupQueueManager.computeFullscreenRetryDelayMs(3)
        val d99 = com.ns.adhkari.notifications.OverlayPopupQueueManager.computeFullscreenRetryDelayMs(99)

        assertEquals(2L * 60 * 1000, d0)
        assertEquals(5L * 60 * 1000, d1)
        assertEquals(10L * 60 * 1000, d2)
        assertEquals(15L * 60 * 1000, d3)
        assertEquals(d3, d99)
        assertEquals(d0, com.ns.adhkari.notifications.OverlayPopupQueueManager.computeFullscreenRetryDelayMs(-1))
    }

    @Test
    fun `miniAdhkar pool is expanded and unique`() {
        val candidates = listOf(
            java.io.File("src/main/assets/data/adhkar.json"),
            java.io.File("app/src/main/assets/data/adhkar.json")
        )
        val dataset = com.ns.adhkari.data.AdhkarRepository.parseDataset(candidates.first { it.exists() }.readText())
        assertTrue(dataset.miniAdhkar.size >= 60)
        assertEquals(dataset.miniAdhkar.size, dataset.miniAdhkar.toSet().size)
        assertTrue(dataset.miniAdhkar.all { it.isNotBlank() })
    }

    @Test
    fun `nextMiniDeckStep visits every index once per cycle without boundary repeat`() {
        val rng = kotlin.random.Random(42)
        val size = 10
        var deck = emptyList<Int>()
        var lastIndex: Int? = null
        val seenCycle1 = mutableListOf<Int>()

        repeat(size) {
            val step = com.ns.adhkari.data.LocalStorageService.nextMiniDeckStep(
                listSize = size,
                currentDeck = deck,
                lastIndex = lastIndex,
                random = rng
            )
            seenCycle1.add(step.chosen)
            deck = step.remainingDeck
            lastIndex = step.chosen
        }
        assertEquals(size, seenCycle1.toSet().size)
        assertTrue(deck.isEmpty())

        // Verify next cycle never starts with the previous cycle's last item
        val firstOfCycle2 = com.ns.adhkari.data.LocalStorageService.nextMiniDeckStep(
            listSize = size,
            currentDeck = deck,
            lastIndex = lastIndex,
            random = rng
        )
        assertTrue(firstOfCycle2.chosen != lastIndex)
        assertEquals(size - 1, firstOfCycle2.remainingDeck.size)

        // Handles invalid/out-of-range deck cleanly after dataset resize
        val resized = com.ns.adhkari.data.LocalStorageService.nextMiniDeckStep(
            listSize = 5,
            currentDeck = listOf(99, 100),
            lastIndex = 2,
            random = rng
        )
        assertTrue(resized.chosen in 0 until 5)
        assertTrue(resized.chosen != 2)
    }

    @Test
    fun `one dhikr streak rule lights flame once and upgrades to double flame on both sessions`() {
        val yesterday = "2026-12-14"
        val today = "2026-12-15"
        val initial = StreakState(currentStreak = 3, bestStreak = 5, lastActiveLogicalDate = yesterday)

        // Ignored under stricter rules
        assertEquals(null, StreakEngine.onAnyDhikrCompleted(initial, StreakRule.ONE_SESSION, today))
        assertEquals(null, StreakEngine.onAnyDhikrCompleted(initial, StreakRule.BOTH_SESSIONS, today))

        // Lights flame on first completed dhikr
        val lit = StreakEngine.onAnyDhikrCompleted(initial, StreakRule.ONE_DHIKR, today)
        assertEquals(4, lit?.currentStreak)
        assertEquals(today, lit?.lastActiveLogicalDate)

        // Calling again on the same day does not double-increment
        assertEquals(null, StreakEngine.onAnyDhikrCompleted(lit!!, StreakRule.ONE_DHIKR, today))

        // Backward clock jump is safely ignored
        val future = StreakState(currentStreak = 4, bestStreak = 5, lastActiveLogicalDate = "2026-12-20")
        assertEquals(null, StreakEngine.onAnyDhikrCompleted(future, StreakRule.ONE_DHIKR, today))

        // Finishing Morning session keeps streak at 4 and shows HAPPY_FLAME
        val morningOutcome = StreakEngine.onSessionCompleted(
            streakState = lit,
            progress = DailySessionProgress(logicalDate = today),
            period = AdhkarPeriod.MORNING,
            rule = StreakRule.ONE_DHIKR,
            todayLogicalDate = today
        )
        assertFalse(morningOutcome.streakIncremented)
        assertEquals(4, morningOutcome.updatedStreak.currentStreak)
        val afterMorning = StreakEngine.evaluateCompanion(
            morningOutcome.updatedStreak,
            morningOutcome.updatedProgress,
            StreakRule.ONE_DHIKR,
            today
        )
        assertEquals(CompanionMood.HAPPY_FLAME, afterMorning.mood)
        assertFalse(afterMorning.isDoubleActiveToday)

        // Finishing Evening session ignites Double Flame (SUPER_FLAME) without double-counting streak
        val eveningOutcome = StreakEngine.onSessionCompleted(
            streakState = morningOutcome.updatedStreak,
            progress = morningOutcome.updatedProgress,
            period = AdhkarPeriod.EVENING,
            rule = StreakRule.ONE_DHIKR,
            todayLogicalDate = today
        )
        assertFalse(eveningOutcome.streakIncremented)
        assertEquals(4, eveningOutcome.updatedStreak.currentStreak)
        val afterBoth = StreakEngine.evaluateCompanion(
            eveningOutcome.updatedStreak,
            eveningOutcome.updatedProgress,
            StreakRule.ONE_DHIKR,
            today
        )
        assertEquals(CompanionMood.SUPER_FLAME, afterBoth.mood)
        assertTrue(afterBoth.isDoubleActiveToday)

        // Verify StreakRule parsing and default
        assertEquals(StreakRule.ONE_DHIKR, StreakRule.fromId("one_dhikr"))
        assertEquals(StreakRule.ONE_SESSION, StreakRule.fromId("one_session"))
        assertEquals(StreakRule.BOTH_SESSIONS, StreakRule.fromId("both_sessions"))
        assertEquals(StreakRule.ONE_DHIKR, StreakRule.fromId(null))
        assertEquals(StreakRule.ONE_DHIKR, StreakRule.fromId("unknown"))
    }

    @Test
    fun `streak seven day history supports active double and empty history backfill`() {
        val today = "2026-12-15"
        val streakWithHistory = StreakState(
            currentStreak = 4,
            bestStreak = 12,
            lastActiveLogicalDate = today,
            lastDoubleLogicalDate = "2026-12-14",
            activeHistoryDates = setOf("2026-12-12", "2026-12-13", "2026-12-14", today),
            doubleHistoryDates = setOf("2026-12-14")
        )
        val days = StreakEngine.lastSevenDays(
            streakState = streakWithHistory,
            todayProgress = DailySessionProgress(logicalDate = today, morningCompleted = true, eveningCompleted = true),
            todayLogicalDate = today
        )
        assertEquals(7, days.size)
        assertEquals("2026-12-09", days.first().logicalDate)
        assertEquals(today, days.last().logicalDate)
        assertTrue(days.last().isToday)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.NONE, days[0].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.NONE, days[2].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.ACTIVE, days[3].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.ACTIVE, days[4].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.DOUBLE, days[5].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.DOUBLE, days[6].level)

        // Backfill from lastActiveLogicalDate + currentStreak when activeHistoryDates is empty
        val legacyStreak = StreakState(
            currentStreak = 3,
            bestStreak = 3,
            lastActiveLogicalDate = "2026-12-14"
        )
        val legacyDays = StreakEngine.lastSevenDays(
            streakState = legacyStreak,
            todayProgress = DailySessionProgress(logicalDate = today),
            todayLogicalDate = today
        )
        assertEquals(7, legacyDays.size)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.NONE, legacyDays[2].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.ACTIVE, legacyDays[3].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.ACTIVE, legacyDays[4].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.ACTIVE, legacyDays[5].level)
        assertEquals(com.ns.adhkari.model.DayActivityLevel.NONE, legacyDays[6].level)
    }

    @Test
    fun `streak milestones compute earned and next targets accurately`() {
        assertEquals(emptyList<Int>(), StreakEngine.earnedMilestones(0))
        assertEquals(listOf(7), StreakEngine.earnedMilestones(7))
        assertEquals(listOf(7, 30), StreakEngine.earnedMilestones(45))
        assertEquals(listOf(7, 30, 100), StreakEngine.earnedMilestones(120))

        assertEquals(7, StreakEngine.nextMilestone(0))
        assertEquals(30, StreakEngine.nextMilestone(7))
        assertEquals(100, StreakEngine.nextMilestone(30))
        assertEquals(null, StreakEngine.nextMilestone(100))
    }

    @Test
    fun `single dhikr undo revert only fires when exact first item is undone alone`() {
        val today = "2026-12-15"
        val prev = StreakState(currentStreak = 3, bestStreak = 5, lastActiveLogicalDate = "2026-12-14")
        val snap = com.ns.adhkari.model.StreakRevertSnapshot(
            todayLogicalDate = today,
            sourceKey = "morning:ayat_al_kursi",
            previousStreak = prev
        )
        val emptyProgress = DailySessionProgress(logicalDate = today)

        assertTrue(StreakEngine.canRevertSingleDhikr(snap, "morning:ayat_al_kursi", today, emptyProgress, anyOtherItemDone = false))
        assertFalse(StreakEngine.canRevertSingleDhikr(null, "morning:ayat_al_kursi", today, emptyProgress, anyOtherItemDone = false))
        assertFalse(StreakEngine.canRevertSingleDhikr(snap, "morning:other", today, emptyProgress, anyOtherItemDone = false))
        assertFalse(StreakEngine.canRevertSingleDhikr(snap, "morning:ayat_al_kursi", "2026-12-16", emptyProgress, anyOtherItemDone = false))
        assertFalse(StreakEngine.canRevertSingleDhikr(snap, "morning:ayat_al_kursi", today, emptyProgress, anyOtherItemDone = true))
        assertFalse(
            StreakEngine.canRevertSingleDhikr(
                snap,
                "morning:ayat_al_kursi",
                today,
                DailySessionProgress(logicalDate = today, morningCompleted = true),
                anyOtherItemDone = false
            )
        )
    }

    @Test
    fun `secondary categories are expanded without duplicates or invalid characters`() {
        val candidates = listOf(
            java.io.File("src/main/assets/data/adhkar.json"),
            java.io.File("app/src/main/assets/data/adhkar.json")
        )
        val dataset = com.ns.adhkari.data.AdhkarRepository.parseDataset(candidates.first { it.exists() }.readText())
        val waking = dataset.items.filter { it.period == "waking" }
        val sleep = dataset.items.filter { it.period == "sleep" }
        val duas = dataset.items.filter { it.period == "duas" }

        assertTrue("Expected >= 7 waking items, got ${waking.size}", waking.size >= 7)
        assertTrue("Expected >= 12 sleep items, got ${sleep.size}", sleep.size >= 12)
        assertTrue("Expected >= 14 duas items, got ${duas.size}", duas.size >= 14)

        val allIds = dataset.items.map { it.id }
        assertEquals(allIds.size, allIds.toSet().size)

        val tashkeelRegex = Regex("[\\u064B-\\u065F\\u0670]")
        val arabicIndicDigits = Regex("[\\u0660-\\u0669]")
        (waking + sleep + duas).forEach { item ->
            assertFalse("${item.id} arabicPlain contains tashkeel", tashkeelRegex.containsMatchIn(item.arabicPlain))
            assertFalse("${item.id} contains Arabic-Indic digit", arabicIndicDigits.containsMatchIn(item.arabic) || arabicIndicDigits.containsMatchIn(item.arabicPlain))
            assertFalse("${item.id} contains bare end-of-ayah mark", item.arabic.contains('\u06DD') || item.arabicPlain.contains('\u06DD'))
        }
    }

    @Test
    fun `session tracker finds first and next incomplete item accurately`() {
        val items = listOf(
            DhikrItem("i0", "morning", "0", "أ", "أ", "", "", "", targetCount = 1, sortOrder = 0),
            DhikrItem("i1", "morning", "1", "ب", "ب", "", "", "", targetCount = 3, sortOrder = 1),
            DhikrItem("i2", "morning", "2", "ت", "ت", "", "", "", targetCount = 1, sortOrder = 2),
            DhikrItem("i3", "morning", "3", "ث", "ث", "", "", "", targetCount = 1, sortOrder = 3)
        )

        // Empty list and already complete return null
        assertEquals(null, SessionTracker.firstIncompleteIndex(emptyList(), emptyMap()))
        assertEquals(null, SessionTracker.firstIncompleteIndex(items, emptyMap(), alreadyMarkedComplete = true))

        // Fresh session starts at index 0
        assertEquals(0, SessionTracker.firstIncompleteIndex(items, emptyMap()))

        // Partially completed skips done items and finds partial/undone item
        val partial = mapOf("i0" to 0, "i1" to 2, "i2" to 0)
        assertEquals(1, SessionTracker.firstIncompleteIndex(items, partial))

        // All done returns null
        val allDone = SessionTracker.markAllRemainingDone(items, emptyMap())
        assertEquals(null, SessionTracker.firstIncompleteIndex(items, allDone))
        assertEquals(null, SessionTracker.nextIncompleteIndex(items, allDone, afterIndex = 0))

        // nextIncompleteIndex skips already-done i2 and jumps straight to i3
        assertEquals(3, SessionTracker.nextIncompleteIndex(items, partial, afterIndex = 1))

        // nextIncompleteIndex wraps around to earlier incomplete item when none remain after
        assertEquals(1, SessionTracker.nextIncompleteIndex(items, partial, afterIndex = 3))
    }
}
