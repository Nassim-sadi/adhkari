package com.ns.adhkari.logic

import com.ns.adhkari.model.TasbihPreset
import com.ns.adhkari.model.TasbihState
import com.ns.adhkari.model.TasbihStep
import java.util.UUID

data class SequenceStageInfo(
    val stageIndex: Int,
    val totalStages: Int,
    val step: TasbihStep,
    val stepCount: Int,
    val stepTarget: Int,
    val isStepComplete: Boolean,
    val nextStep: TasbihStep?,
    val overallCount: Int,
    val overallTarget: Int
)

data class TasbihTapOutcome(
    val updatedState: TasbihState,
    val completedRoundNow: Boolean,
    val stageCompletedNow: Boolean = false
)

object TasbihEngine {

    fun normalizeForToday(state: TasbihState, todayLogicalDate: String): TasbihState {
        return if (state.todayLogicalDate == todayLogicalDate) {
            state
        } else {
            state.copy(
                currentCount = 0,
                completedRounds = 0,
                todayCount = 0,
                todayLogicalDate = todayLogicalDate
            )
        }
    }

    fun resolveSequenceStage(preset: TasbihPreset, currentCount: Int): SequenceStageInfo? {
        if (!preset.isSequence) return null
        val steps = preset.sequenceSteps
        val totalTarget = steps.sumOf { it.count }.coerceAtLeast(1)
        val clampedCount = currentCount.coerceIn(0, totalTarget)

        if (clampedCount == 0) {
            return SequenceStageInfo(
                stageIndex = 0,
                totalStages = steps.size,
                step = steps.first(),
                stepCount = 0,
                stepTarget = steps.first().count,
                isStepComplete = false,
                nextStep = steps.getOrNull(1),
                overallCount = 0,
                overallTarget = totalTarget
            )
        }

        var cumulative = 0
        for (i in steps.indices) {
            val step = steps[i]
            val prevCumulative = cumulative
            cumulative += step.count
            if (clampedCount <= cumulative || i == steps.lastIndex) {
                val stepCount = (clampedCount - prevCumulative).coerceIn(0, step.count)
                return SequenceStageInfo(
                    stageIndex = i,
                    totalStages = steps.size,
                    step = step,
                    stepCount = stepCount,
                    stepTarget = step.count,
                    isStepComplete = stepCount >= step.count,
                    nextStep = steps.getOrNull(i + 1),
                    overallCount = clampedCount,
                    overallTarget = totalTarget
                )
            }
        }
        return null
    }

    fun onTap(state: TasbihState, todayLogicalDate: String): TasbihTapOutcome {
        val normalized = normalizeForToday(state, todayLogicalDate)
        val preset = normalized.activePreset
        val target = if (preset.isSequence) preset.sequenceSteps.sumOf { it.count } else preset.targetCount
        val nextCount: Int
        val nextRounds: Int
        val completedRoundNow: Boolean

        if (target <= 0) {
            nextCount = normalized.currentCount + 1
            nextRounds = normalized.completedRounds
            completedRoundNow = false
        } else if (normalized.currentCount >= target) {
            // Start the next round smoothly after user saw the completed target count
            nextCount = 1
            nextRounds = normalized.completedRounds
            completedRoundNow = false
        } else {
            nextCount = normalized.currentCount + 1
            completedRoundNow = nextCount >= target
            nextRounds = if (completedRoundNow) {
                normalized.completedRounds + 1
            } else {
                normalized.completedRounds
            }
        }

        val stageAfter = resolveSequenceStage(preset, nextCount)
        val stageCompletedNow = stageAfter != null && stageAfter.isStepComplete && !completedRoundNow

        val updated = normalized.copy(
            currentCount = nextCount,
            completedRounds = nextRounds,
            todayCount = normalized.todayCount + 1,
            totalAllTimeCount = normalized.totalAllTimeCount + 1L,
            todayLogicalDate = todayLogicalDate
        )
        return TasbihTapOutcome(
            updatedState = updated,
            completedRoundNow = completedRoundNow,
            stageCompletedNow = stageCompletedNow
        )
    }

    fun onUndo(state: TasbihState, todayLogicalDate: String): TasbihState {
        val normalized = normalizeForToday(state, todayLogicalDate)
        if (normalized.currentCount <= 0) return normalized
        val target = normalized.activePreset.targetCount
        val wasAtMilestone = target > 0 && normalized.currentCount == target && normalized.completedRounds > 0
        return normalized.copy(
            currentCount = (normalized.currentCount - 1).coerceAtLeast(0),
            completedRounds = if (wasAtMilestone) (normalized.completedRounds - 1).coerceAtLeast(0) else normalized.completedRounds,
            todayCount = (normalized.todayCount - 1).coerceAtLeast(0),
            totalAllTimeCount = (normalized.totalAllTimeCount - 1L).coerceAtLeast(0L)
        )
    }

    fun onResetCurrent(state: TasbihState): TasbihState =
        state.copy(currentCount = 0)

    fun onResetRounds(state: TasbihState): TasbihState =
        state.copy(currentCount = 0, completedRounds = 0)

    fun onSelectPreset(state: TasbihState, presetId: String): TasbihState {
        if (state.presets.none { it.id == presetId } || state.selectedPresetId == presetId) return state
        return state.copy(selectedPresetId = presetId, currentCount = 0)
    }

    fun onSetTargetForActivePreset(state: TasbihState, targetCount: Int): TasbihState {
        val safeTarget = targetCount.coerceIn(0, 100_000)
        val updatedPresets = state.presets.map { preset ->
            if (preset.id == state.selectedPresetId) {
                preset.copy(targetCount = safeTarget)
            } else {
                preset
            }
        }
        val adjustedCount = if (safeTarget > 0 && state.currentCount > safeTarget) 0 else state.currentCount
        return state.copy(presets = updatedPresets, currentCount = adjustedCount)
    }

    fun onAddCustomPreset(
        state: TasbihState,
        phraseAr: String,
        subtitleAr: String,
        targetCount: Int
    ): TasbihState {
        val cleanPhrase = phraseAr.trim()
        if (cleanPhrase.isEmpty()) return state
        val safeTarget = targetCount.coerceIn(0, 100_000)
        val cleanSubtitle = subtitleAr.trim().ifEmpty {
            if (safeTarget > 0) "ذكر مخصص • $safeTarget مرة" else "ذكر مخصص • مفتوح"
        }
        val newPreset = TasbihPreset(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            phraseAr = cleanPhrase,
            subtitleAr = cleanSubtitle,
            targetCount = safeTarget,
            isCustom = true
        )
        return state.copy(
            presets = state.presets + newPreset,
            selectedPresetId = newPreset.id,
            currentCount = 0
        )
    }

    fun onUpdateCustomPreset(
        state: TasbihState,
        presetId: String,
        phraseAr: String,
        subtitleAr: String,
        targetCount: Int
    ): TasbihState {
        val cleanPhrase = phraseAr.trim()
        if (cleanPhrase.isEmpty()) return state
        val safeTarget = targetCount.coerceIn(0, 100_000)
        val cleanSubtitle = subtitleAr.trim().ifEmpty {
            if (safeTarget > 0) "ذكر مخصص • $safeTarget مرة" else "ذكر مخصص • مفتوح"
        }
        val updatedPresets = state.presets.map { preset ->
            if (preset.id == presetId) {
                preset.copy(
                    phraseAr = cleanPhrase,
                    subtitleAr = cleanSubtitle,
                    targetCount = safeTarget
                )
            } else {
                preset
            }
        }
        val resetCount = if (state.selectedPresetId == presetId && safeTarget > 0 && state.currentCount > safeTarget) {
            0
        } else {
            state.currentCount
        }
        return state.copy(presets = updatedPresets, currentCount = resetCount)
    }

    fun onDeleteCustomPreset(state: TasbihState, presetId: String): TasbihState {
        val targetPreset = state.presets.firstOrNull { it.id == presetId } ?: return state
        if (!targetPreset.isCustom) return state
        val remaining = state.presets.filterNot { it.id == presetId }
        if (remaining.isEmpty()) return state
        val nextSelected = if (state.selectedPresetId == presetId) remaining.first().id else state.selectedPresetId
        val nextCount = if (state.selectedPresetId == presetId) 0 else state.currentCount
        return state.copy(
            presets = remaining,
            selectedPresetId = nextSelected,
            currentCount = nextCount
        )
    }
}
