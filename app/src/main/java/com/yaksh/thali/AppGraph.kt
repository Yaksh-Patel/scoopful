package com.yaksh.thali

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import com.yaksh.thali.food.FoodDatabase
import com.yaksh.thali.food.PrefsChoiceMemory
import com.yaksh.thali.health.HealthSync
import com.yaksh.thali.label.LabelReader
import com.yaksh.thali.label.MlKitLabelReader
import com.yaksh.thali.log.MealLog
import com.yaksh.thali.online.OnlineFoods
import com.yaksh.thali.online.OnlineSources
import com.yaksh.thali.online.OpenFoodFacts
import com.yaksh.thali.online.UsdaFoods
import com.yaksh.thali.parse.FallbackMealParser
import com.yaksh.thali.parse.ClaudeMealParser
import com.yaksh.thali.parse.CloudParser
import com.yaksh.thali.parse.CloudModel
import com.yaksh.thali.parse.CloudProvider
import com.yaksh.thali.parse.GroqMealParser
import com.yaksh.thali.parse.CloudRotation
import com.yaksh.thali.parse.GeminiCloudMealParser
import com.yaksh.thali.parse.OpenAiMealParser
import com.yaksh.thali.parse.GeminiNanoMealParser
import com.yaksh.thali.parse.GeminiPhotoMealParser
import com.yaksh.thali.parse.PhotoMealParser
import com.yaksh.thali.parse.MealParser
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.remind.ReminderReceiver
import com.yaksh.thali.widget.DayRollover
import com.yaksh.thali.widget.DayWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One of each for the whole app. Today, a past day and the calendar share them, so an edit on one
 * screen shows on the others: [MealLog] re-queries its flows on its own writes only.
 */
@OptIn(FlowPreview::class)
class AppGraph private constructor(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = context.applicationContext
    /** When this graph (so, near enough, the process) started: see [refreshWidget]. */
    private val startedAt = SystemClock.elapsedRealtime()
    private val nano = GeminiNanoMealParser()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    /** The user's API keys (Settings → Models), one per provider, encrypted. */
    val cloudKeys: Map<CloudProvider, CloudKey> =
        CloudProvider.entries.associateWith { p -> CloudKey(context, p.prefKey).also { k -> scope.launch { k.load() } } }
    /** One parser per seat in the rotation; the Gemini ones share a key. */
    val clouds: Map<CloudModel, CloudParser> = CloudModel.entries.associateWith { m ->
        val key = { cloudKeys.getValue(m.provider).get() }
        when (m.provider) {
            CloudProvider.GEMINI -> GeminiCloudMealParser(key = key, model = m.id, slot = m)
            CloudProvider.GROQ -> GroqMealParser(key = key, model = m.id)
            CloudProvider.CLAUDE -> ClaudeMealParser(key = key, model = m.id)
            CloudProvider.OPENAI -> OpenAiMealParser(key = key, model = m.id)
        }
    }

    /** Meals shared out between every provider with a key; see [CloudRotation]. */
    val settings = Settings(context).also { s -> scope.launch { s.load() } }

    val rotation = CloudRotation(
        parsers = clouds.values.toList(),
        hasKey = { cloudKeys.getValue(it).get() != null },
        enabled = { it in settings.modelsOn.value },
        onAnswered = settings::countUse,
        online = ::online,
        report = { Log.d("Thali", "cloud: $it") },
    )

    /** Whether any provider has a key saved. */
    val anyCloudKey: StateFlow<Boolean> = combine(cloudKeys.values.map { it.saved }) { saved -> saved.any { it } }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** Cloud when a key is saved and online, Nano otherwise; see [FallbackMealParser]. */
    val parser = FallbackMealParser(
        cloud = rotation,
        cloudReady = rotation::ready,
        online = ::online,
        nano = nano,
        nanoReady = { nanoAvailability.value == ParserAvailability.Ready },
        report = { Log.d("Thali", "parser: $it") },
        cloudName = { rotation.lastUsed.value?.label },
    )
    val log = MealLog(context)
    /** The user's own foods live in the log DB; the food database merges them in. */
    val foods = FoodDatabase(context, mine = log)
    val memory = PrefsChoiceMemory(context)
    val health = HealthSync(context, log)
    /** Meal photos (chunk 30): Gemini names the dishes, on the user's Gemini key and its models that are on. */
    val photoParser: PhotoMealParser = GeminiPhotoMealParser(
        key = { cloudKeys.getValue(CloudProvider.GEMINI).get() },
        models = { CloudModel.entries.filter { it.provider == CloudProvider.GEMINI && it in settings.modelsOn.value }.map { it.id } },
    )
    /** Nutrition labels from photos (chunk 29): on-device text recognition, nothing sent anywhere. */
    val labelReader: LabelReader = MlKitLabelReader(context)

    /** The user's own USDA FoodData Central key (You → Food data), optional: without one, the shared DEMO_KEY. */
    val usdaKey = CloudKey(context, "usda_key").also { k -> scope.launch { k.load() } }

    /**
     * Foods by name or barcode from the web: Open Food Facts (packets, no key) and USDA FoodData Central
     * (general foods and dishes, 2026-10-28). Picks are saved to My foods, never logged from here.
     */
    val onlineFoods: OnlineFoods = OnlineSources(
        off = OpenFoodFacts(
            userAgent = "Scoopful/${context.packageManager.getPackageInfo(context.packageName, 0).versionName} (personal)",
            online = ::online,
        ),
        usda = UsdaFoods(key = { usdaKey.get() }, online = ::online),
    )
    /**
     * Download / wait / warm up once per process. Null until first checked. A status check that
     * throws (AICore missing or broken) must not take the app down: the log still works, and the
     * input bar says why parsing can't.
     */
    val nanoAvailability: StateFlow<ParserAvailability?> = nano.prepare()
        .catch { e -> emit(ParserAvailability.Unavailable("On-device model unavailable: ${e.message}")) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Whether typing should try to parse at all: a saved key counts as ready, since the cloud
     * may answer. If neither can when it comes to it, the Today screen searches instead.
     */
    val parserAvailability: StateFlow<ParserAvailability?> = combine(nanoAvailability, anyCloudKey) { n, key ->
        if (key) ParserAvailability.Ready else n
    }.stateIn(scope, SharingStarted.Eagerly, null)

    init {
        // The home-screen widget redraws after every save, target change and look change, and once when
        // the process starts (the combined flows' first values). The 04:00 roll-over is [DayRollover]'s
        // alarm, armed here; a return to the app is [refreshWidget]. Debounced: a meal saves several rows
        // at once. Not until the app has started: a widget update is a WorkManager job, and one landing
        // in a slow cold start went unanswered and showed an ANR (chunk 32, debug build on the AVD).
        val app = appContext
        scope.launch(Dispatchers.Default) {
            delay(WIDGET_START_DELAY_MS)
            runCatching { DayRollover.arm(app) }.onFailure { Log.w("Thali", "widget rollover: $it") }
            // The look too (chunk 39): the widget wears the palette.
            combine(log.entryWrites, log.waterChanges, settings.targetHistory, settings.appearance) { w, d, t, a -> listOf(w, d, t, a) }
                .debounce(WIDGET_DEBOUNCE_MS)
                .collect { runCatching { DayWidget.refresh(app) }.onFailure { Log.w("Thali", "widget: $it") } }
        }
        // Health Connect (chunk 34): kept in step after every change to the log, and on each launch.
        scope.launch(Dispatchers.Default) {
            settings.awaitLoaded()
            combine(log.entryWrites, settings.healthConnect) { w, on -> w to on }
                .debounce(HEALTH_DEBOUNCE_MS)
                .collect { (_, on) -> if (on) health.sync() }
        }
        // Meal reminders follow their switches; armed again on every launch (alarms don't survive a force-stop).
        scope.launch(Dispatchers.IO) {
            settings.awaitLoaded()
            settings.reminders.collect { ReminderReceiver.schedule(app, it) }
        }
    }

    /**
     * The app came to the front (MainActivity.onResume): the widget may be showing yesterday, or missed
     * a change. Skipped in the first [WIDGET_START_DELAY_MS] of the process: the collector in init
     * refreshes once that's over, and a widget job in a cold start is the ANR above.
     */
    fun refreshWidget() {
        if (SystemClock.elapsedRealtime() - startedAt < WIDGET_START_DELAY_MS) return
        scope.launch(Dispatchers.Default) {
            runCatching { DayWidget.refresh(appContext) }.onFailure { Log.w("Thali", "widget: $it") }
        }
    }

    private fun online(): Boolean = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    companion object {
        private const val WIDGET_DEBOUNCE_MS = 400L
        private const val WIDGET_START_DELAY_MS = 10_000L
        private const val HEALTH_DEBOUNCE_MS = 2_000L

        @Volatile private var instance: AppGraph? = null

        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) { instance ?: AppGraph(context.applicationContext).also { instance = it } }
    }
}
