package com.yaksh.thali.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.MealLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Health Connect (chunk 34), when switched on in You → Health Connect: every logged item goes out
 * as a nutrition record (energy, macros, fibre, cholesterol: the figures Health Connect has a field
 * for and we have a number for; free sugar isn't Health Connect's "sugar", so it stays out), and
 * weigh-ins from a scale or another app come in. The last [HealthPlan.DAYS] days are kept in step.
 */
class HealthSync(private val context: Context, private val log: MealLog) {

    private val lock = Mutex()
    private val _last = MutableStateFlow<Result?>(null)
    /** The last sync's outcome, for the settings page. */
    val last: StateFlow<Result?> = _last.asStateFlow()

    data class Result(val at: LocalDateTime, val written: Int, val removed: Int, val weights: Int, val error: String? = null)

    fun available(): Boolean = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun granted(): Boolean = available() && client.permissionController.getGrantedPermissions().containsAll(PERMISSIONS)

    /** Brings the window in step. Quietly does nothing without permission; never throws. */
    suspend fun sync(): Result? = lock.withLock {
        if (!granted()) return null
        val result = try {
            val now = LocalDateTime.now()
            val today = Days.logDay(now)
            val from = HealthPlan.windowStart(today)
            val zone = ZoneId.systemDefault()
            val range = TimeRangeFilter.between(from.atTime(Days.DAY_START_HOUR.toInt(), 0).atZone(zone).toInstant(), now.plusDays(1).atZone(zone).toInstant())

            val entries = log.range(from, today).first()
            // Only our own: an app may read what it wrote without read permission, and needs nothing more.
            val mine = setOf(DataOrigin(context.packageName))
            val ours = client.readRecords(ReadRecordsRequest(NutritionRecord::class, range, dataOriginFilter = mine, pageSize = 5000)).records
                .filter { HealthPlan.isOurs(it.metadata.clientRecordId) }
                .associate { it.metadata.clientRecordId!! to it.metadata.clientRecordVersion }
            val diff = HealthPlan.diff(entries, ours, now)
            if (diff.delete.isNotEmpty()) client.deleteRecords(NutritionRecord::class, emptyList(), diff.delete)
            if (diff.write.isNotEmpty()) client.insertRecords(diff.write.map { record(it, zone) })

            val readings = client.readRecords(ReadRecordsRequest(WeightRecord::class, range, pageSize = 1000)).records
                .filter { it.metadata.dataOrigin.packageName != context.packageName }
                .map { LocalDateTime.ofInstant(it.time, zone) to it.weight.inKilograms }
            val imports = HealthPlan.weightsToImport(readings, log.weights().first())
            imports.forEach { log.setWeight(it.day, (it.kg * 10).let(Math::round) / 10.0) }
            Log.d("Thali", "health connect: ${entries.size} entries, ${ours.size} ours there, wrote ${diff.write.size}, removed ${diff.delete.size}, weights ${imports.size}")
            Result(now, diff.write.size, diff.removed, imports.size)
        } catch (e: Exception) {
            Log.w("Thali", "health connect: $e")
            val why = if (e is SecurityException || e.cause is SecurityException) "Health Connect didn't allow it. Check Scoopful's permissions there."
            else "Health Connect didn't answer. It tries again after your next change."
            Result(LocalDateTime.now(), 0, 0, 0, why)
        }
        _last.value = result
        result
    }

    private fun record(e: LogEntry, zone: ZoneId): NutritionRecord {
        val start = e.loggedAt.atZone(zone)
        val n = e.nutrients
        return NutritionRecord(
            startTime = start.toInstant(), startZoneOffset = start.offset,
            endTime = start.plusMinutes(1).toInstant(), endZoneOffset = start.offset,
            metadata = Metadata.manualEntry(HealthPlan.clientId(e), HealthPlan.version(e)),
            energy = Energy.kilocalories(n.kcal),
            protein = Mass.grams(n.proteinG),
            totalCarbohydrate = Mass.grams(n.carbG),
            totalFat = Mass.grams(n.fatG),
            dietaryFiber = n.fibreG?.let(Mass::grams),
            cholesterol = n.cholesterolMg?.let(Mass::milligrams),
            name = e.foodName,
            mealType = when (e.meal) {
                Meal.MORNING -> MealType.MEAL_TYPE_BREAKFAST
                Meal.AFTERNOON -> MealType.MEAL_TYPE_LUNCH
                Meal.EVENING -> MealType.MEAL_TYPE_DINNER
            },
        )
    }

    companion object {
        val PERMISSIONS = setOf(
            HealthPermission.getWritePermission(NutritionRecord::class),
            HealthPermission.getReadPermission(WeightRecord::class),
        )
    }
}
