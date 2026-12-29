package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

class NutritionAndHeatmapTest {
    private val date = LocalDate.parse("2026-12-29")
    private val utc = ZoneId.of("UTC")
    private val captured = date.atTime(12, 34).atZone(utc).toInstant().toEpochMilli()
    @Test fun explicitTimeKeepsCaptureTimeSeparate() {
        val entry = ActivityRules.atChosenTime(LogKind.WAKE, date, 7, 15, captured, utc)
        assertEquals(date.atTime(7, 15).atZone(utc).toInstant().toEpochMilli(), entry.occurredAt)
        assertEquals(captured, entry.capturedAt)
        assertTrue(runCatching { ActivityRules.atChosenTime(LogKind.WAKE, date, 13, 0, captured, utc) }.isFailure)
    }
    @Test fun selectedFridayPrayerMapsToJummah() {
        val friday = LocalDate.parse("2026-12-25")
        assertEquals("JUMMAH", ActivityRules.atChosenTime(LogKind.DHUHR, friday, 13, 15, captured, utc).kind)
    }
    @Test fun macroEditsPreserveValuesAndClearForNonMeal() {
        val base = ActivityRules.makeEntry(LogKind.BREAKFAST, captured, utc)
        val meal = ActivityRules.edit(base, LogKind.BREAKFAST, date, 12, 34, "420", "Eggs and toast", "20", "40", "12", "GEMINI_ESTIMATE", "Approximate portion")
        assertEquals(20, meal.proteinG)
        assertEquals("GEMINI_ESTIMATE", meal.nutritionSource)
        val brush = ActivityRules.edit(meal, LogKind.BRUSH, date, 12, 34, "420", "")
        assertNull(brush.proteinG); assertNull(brush.caloriesKcal); assertNull(brush.nutritionSource)
        assertFalse(ActivityRules.validMacro("-1")); assertTrue(ActivityRules.validMacro(""))
    }
    @Test fun nutritionTotalsDistinguishMissingFromZero() {
        val meal = ActivityRules.makeEntry(LogKind.BREAKFAST, captured, utc)
        val totals = NutritionRules.totals(listOf(meal.copy(caloriesKcal = 0, proteinG = 12), meal.copy(kind = "LUNCH")))
        assertEquals(2, totals.meals); assertEquals(1, totals.withCalories); assertEquals(0L, totals.calories)
        assertEquals(1, totals.withProtein); assertEquals(12L, totals.protein); assertEquals(0, totals.withCarbs)
    }
    private fun response(body: String, finish: String = "STOP") = JSONObject().put("candidates", org.json.JSONArray().put(
        JSONObject().put("finishReason", finish).put("content", JSONObject().put("parts",
            org.json.JSONArray().put(JSONObject().put("text", body)))))).toString()
    @Test fun validatesStructuredEstimateAndRefusesPartialResponse() {
        val body = """{"calories":450,"protein":20,"carbs":50,"fat":15,"assumptions":"Assumed one serving."}"""
        assertEquals(NutritionEstimate(450,20,50,15,"Assumed one serving."), NutritionRules.parseResponse(response(body)))
        assertTrue(runCatching { NutritionRules.parseResponse(response(body, "MAX_TOKENS")) }.isFailure)
        assertTrue(runCatching { NutritionRules.parseResponse(response(body.replace("450","-1"))) }.isFailure)
        assertTrue(runCatching { NutritionRules.parseResponse(response(body.replace("20","\"20\""))) }.isFailure)
        assertTrue(runCatching { NutritionRules.parseResponse(response("{}")) }.isFailure)
    }
    @Test fun requestContainsOnlyFoodTextAndNoCredential() {
        val request = NutritionRules.request("rice and chicken")
        assertEquals("rice and chicken", request.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertFalse(request.has("apiKey"))
        assertTrue(NutritionRules.validModel(NutritionRules.DEFAULT_MODEL))
        assertFalse(NutritionRules.validModel("../../other"))
    }
    @Test fun mealBackupRoundTripAndLegacyUpgrade() {
        val meal = ActivityRules.makeEntry(LogKind.BREAKFAST, captured, utc).copy(id = 1, caloriesKcal = 420, proteinG = 20, carbsG = 50, fatG = 13, nutritionSource = "GEMINI_ESTIMATE", estimateNote = "Approximate serving")
        val backup = RoutineBackup(emptyList(), emptyList(), listOf(meal), emptyList(), emptyList(), emptyList(), null)
        assertEquals(backup, BackupCodec.decode(BackupCodec.encode(backup)))
        val v2 = JSONObject(BackupCodec.encode(backup)).apply { put("version", 2) }
        val row = v2.getJSONArray("activities").getJSONObject(0)
        listOf("proteinG","carbsG","fatG","nutritionSource","estimateNote").forEach { row.remove(it) }
        assertNull(BackupCodec.decode(v2.toString()).activities.single().proteinG)
        val csv = AnalyticsRules.taskCsv(emptyList(), listOf(meal), utc)
        assertTrue(csv.contains("\"protein_g\""))
        assertTrue(csv.contains("\"GEMINI_ESTIMATE\""))
    }
    @Test fun calendarDaysAndLevelsArePrecomputedCorrectly() {
        val days = mapOf(date to DayProgress(date, 5, 5, 5, 0, 0, 0))
        val w = HeatmapModels.routines(date, 13, days, emptySet())
        assertEquals(13, w.size)
        assertEquals(7, w.last().cells.size)
        assertEquals(4, w.last().cells.find { it.date == date }!!.level)
        assertFalse(w.last().cells.last().available)
        val s = StudySession("x", "Math", captured-5400000, captured, 5400000, "MANUAL", date.toString(), "UTC")
        assertEquals(4, HeatmapModels.growth(date, 13, true, GrowthBackup(sessions = listOf(s))).last().cells.find { it.date == date }!!.level)
    }
    @Test fun habitHeatmapUsesHistoricalTargetAndLog() {
        val h = Habit(1,"Read",date.minusDays(1).toString())
        val data = GrowthBackup(habits = listOf(h), versions = listOf(HabitVersion(1,h.createdDate,1,"page"),HabitVersion(1,date.toString(),3,"pages")),
            habitLogs = listOf(HabitLog(1,h.createdDate,1,1),HabitLog(1,date.toString(),1,2)))
        val cells = HeatmapModels.growth(date,13,false,data).flatMap { it.cells }
        assertEquals(4,cells.first { it.date == date.minusDays(1) }.level)
        // The heatmap counts completed habits, not fractional target progress.
        val today = cells.first { it.date == date }
        assertEquals(1,today.level)
        assertTrue(today.description.contains("0 of 1 habits completed"))
    }
}
