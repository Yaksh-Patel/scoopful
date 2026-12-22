package com.yaksh.thali.ui.today

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yaksh.thali.AppGraph
import com.yaksh.thali.goal.Goal
import com.yaksh.thali.Settings
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.Condition
import com.yaksh.thali.food.FoodDatabase
import com.yaksh.thali.food.FoodMatcher
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MatchResult
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.OwnNames
import com.yaksh.thali.food.Portions
import com.yaksh.thali.food.Via
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.Draft
import com.yaksh.thali.log.DraftItem
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.MealCopy
import com.yaksh.thali.log.RecentFood
import com.yaksh.thali.log.Recents
import com.yaksh.thali.log.Repeats
import com.yaksh.thali.log.Suggestion
import com.yaksh.thali.log.Suggestions
import com.yaksh.thali.food.Nutrients
import kotlinx.coroutines.flow.flowOf
import com.yaksh.thali.online.BarcodeLookup
import com.yaksh.thali.online.OnlineSearch
import com.yaksh.thali.parse.CloudProvider
import com.yaksh.thali.parse.MealParser
import com.yaksh.thali.parse.ParseException
import com.yaksh.thali.parse.ParsedItem
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.parse.TextRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.WeekFields
import java.util.Locale
import com.yaksh.thali.photo.MealPhoto
import android.net.Uri
import java.io.File

data class TodayUi(
    /** The day on screen: today, or one swiped or picked to. */
    val day: LocalDate = Days.logDay(LocalDateTime.now()),
    /** The log day now; rolls over at 04:00 ([TodayViewModel.onResume]). */
    val today: LocalDate = Days.logDay(LocalDateTime.now()),
    val parsing: Boolean = false,
    /** Who read the latest sentence ("Claude", "Gemini Nano, on this phone"); null before any. */
    val readBy: String? = null,
    /** Null until first checked. */
    val parser: ParserAvailability? = null,
    val draft: Draft = Draft(),
    /** A parse problem or a "nothing to log" note, shown above the input bar. */
    val message: String? = null,
    /** With [message]: what "Search the food list" looks for, when the sentence read as nothing. */
    val searchFor: String? = null,
    val targetKcal: Int = Settings.DEFAULT_TARGET_KCAL,
    /** The user's katori/bowl/glass/cup, ml. */
    val sizes: Map<String, Double> = Portions.HOUSEHOLD_ML,
    val sheet: Sheet? = null,
    /** One-tap chips: the user's usual foods for the meal it is now ([Recents.usuals]). */
    val usuals: List<RecentFood> = emptyList(),
    /** "Same as yesterday's lunch", when there's one to offer ([Repeats.mealCopy]). */
    val mealCopy: MealCopy? = null,
    /** The week strip: [day]'s week, and which of its days have anything logged. */
    val week: List<LocalDate> = emptyList(),
    val loggedInWeek: Set<LocalDate> = emptySet(),
    /** "Say it" from the add hub: the input bar starts listening, then calls [TodayViewModel.listenStarted]. */
    val listen: Boolean = false,
    /** "Type" from the home-screen widget: the input bar takes focus, keyboard up, then calls [TodayViewModel.typeStarted]. */
    val type: Boolean = false,
    /** The next-meal card (chunk 37); null when switched off, on a past day's screen, or with nothing to suggest yet. */
    val next: NextMealUi? = null,
) {
    val isToday get() = day == today
}

/**
 * The next-meal card: [meal] on [day], its [picks] ([Suggestions.next]). [chosen]: the user picked the meal on the card
 * rather than the one that's next. [canLog]: the meal is today and has started, so "Ate this" makes sense.
 */
data class NextMealUi(
    val day: LocalDate,
    val meal: Meal,
    val chosen: Boolean,
    val picks: List<Suggestion>,
    val floorHit: Boolean,
    val canLog: Boolean,
    /** For "last had N days ago". */
    val now: LocalDateTime,
)

/** The item sheet (UI-PLAN screen 4), open on a chip or on a saved entry. Edits apply live. */
sealed interface Sheet {
    val searching: Boolean

    data class OfDraft(val key: Long, override val searching: Boolean) : Sheet

    /** [item] is null while the entry's food loads, and stays null if the food left the database. */
    data class OfEntry(val entry: LogEntry, val item: DraftItem?, override val searching: Boolean) : Sheet

    /**
     * Search the food list to add an item. [recent] is null while the user's usual foods load;
     * [query] is what was typed or said when the parser couldn't read it. [scan]: opened from the
     * add hub's Scan, so the barcode scanner starts at once.
     */
    data class Add(val recent: List<RecentFood>? = null, val query: String = "", val scan: Boolean = false) : Sheet {
        override val searching get() = true
    }
}

sealed interface TodayEvent {
    data class Saved(val ids: List<Long>) : TodayEvent
    data class Deleted(val entry: LogEntry) : TodayEvent
    /** A suggestion hidden for good: the snackbar offers Undo. */
    data class HiddenMeal(val key: String, val label: String) : TodayEvent
}

/**
 * One day's log, editable: type or say a meal → parse ([MealParser]) → match ([FoodDatabase]) →
 * confirmation chips ([Draft]) → save ([com.yaksh.thali.log.MealLog]). The model only ever produces
 * [ParsedItem]s; numbers come from the food database via [DraftItem.estimate].
 *
 * No [pastDay]: the Today tab, on today. Otherwise a past day opened from the calendar ([open]).
 * Either swipes to other days ([swipeTo]); things logged on a past day land on that day. Today
 * rolls over at 04:00, and a screen on today moves with it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(app: Application, pastDay: LocalDate? = null) : AndroidViewModel(app) {

    private val graph = AppGraph.get(app)
    private val parser: MealParser = graph.parser
    private val foods = graph.foods
    private val log = graph.log
    private val memory = graph.memory
    private val settings = graph.settings

    private val _ui = MutableStateFlow(pastDay?.let { TodayUi(day = it) } ?: TodayUi())
    val ui: StateFlow<TodayUi> = _ui.asStateFlow()

    /** What's typed in the input bar. Its own flow, not in [TodayUi]: a keystroke redraws the bar, not the day pages. */
    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()

    private val day = MutableStateFlow(_ui.value.day)
    private val today = MutableStateFlow(_ui.value.today)
    private val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek

    /** The meal it is now, for the chips: read on every resume, so morning's chai gives way to lunch. */
    private val mealNow = MutableStateFlow(Days.meal(LocalDateTime.now().toLocalTime()))

    /** A meal picked on the suggestion card; null = whichever is next. Cleared when the meal of the day moves on. */
    private val mealChoice = MutableStateFlow<Meal?>(null)

    /** Any day's log, for the page swiped onto; [day]'s for the one on screen. */
    fun entriesOn(d: LocalDate): Flow<List<LogEntry>> = log.day(d)

    /** Health conditions ticked in About you (chunk 45): nothing ticked, no marks. */
    val conditions: StateFlow<Set<Condition>> = settings.conditions

    /** The tags ("salty", "fried") of each food logged on [d], by code, for the marks. Food lookups are main-safe. */
    fun tagsOn(d: LocalDate): Flow<Map<String, Set<String>>> = log.day(d).map { es ->
        es.map { it.foodCode }.distinct().associateWith { foods.food(it)?.tags.orEmpty() }
    }

    /** The target [d] had (Settings.targetHistory), so a past page shows its own. */
    fun targetOn(d: LocalDate): Flow<Int> = settings.targetHistory.map { it.on(d) }

    /** The protein goal [d] had; 0 = none. */
    /** The goals [d] had ([Goal]; 0 = none), so a past page shows its own. */
    fun goalsOn(d: LocalDate): Flow<Map<Goal, Int>> = settings.goals.map { m -> m.mapValues { it.value.on(d) } }

    /** The user's own foods, newest first: the add hub lists them. */
    val myFoods: StateFlow<List<MyFood>> = log.myFoodList().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _events = Channel<TodayEvent>(Channel.BUFFERED)
    val events: Flow<TodayEvent> = _events.receiveAsFlow()

    private var nextKey = 0L

    /** Entry edits are written in tap order: a later write must never land before an earlier one. */
    private val writes = Mutex()

    init {
        viewModelScope.launch { graph.parserAvailability.collect { a -> _ui.update { it.copy(parser = a) } } }
        // A past day shows the target it had, not today's (Settings.targetHistory).
        viewModelScope.launch {
            combine(day, settings.targetHistory) { d, h -> h.on(d) }.collect { t -> _ui.update { it.copy(targetKcal = t) } }
        }
        viewModelScope.launch {
            settings.sizes.collect { sizes -> _ui.update { it.copy(sizes = sizes, draft = it.draft.withSizes(sizes)) } }
        }
        // Usual foods over the last month, this meal's first. Recomputed on every log write.
        viewModelScope.launch {
            combine(today, mealNow) { t, m -> t to m }.flatMapLatest { (t, m) ->
                log.range(t.minusDays(Recents.WINDOW_DAYS - 1), t).map { es -> Recents.usuals(es, m) }
            }.mapLatest { us -> us.filter { foods.food(it.code) != null } }
                .collect { u -> _ui.update { it.copy(usuals = u) } }
        }
        viewModelScope.launch {
            combine(day, mealNow) { d, _ -> d }.flatMapLatest { d ->
                combine(log.day(d.minusDays(1)), log.day(d)) { prev, cur -> Repeats.mealCopy(d, LocalDateTime.now(), prev, cur) }
            }.collect { c -> _ui.update { it.copy(mealCopy = c) } }
        }
        // The next-meal card, on the Today tab only. Recomputed on every log write, resume and setting change.
        if (pastDay == null) viewModelScope.launch {
            combine(today, mealNow, mealChoice, settings.suggestionsOn, settings.goals) { t, _, c, on, goals ->
                SuggestInputs(t, c, on, goals[Goal.PROTEIN]?.on(t) ?: 0)
            }.flatMapLatest { i ->
                if (!i.on) flowOf(null)
                else combine(
                    log.range(i.today.minusDays(Suggestions.WINDOW.toDays()), i.today),
                    settings.hiddenMeals, settings.skippedMeals, myFoods,
                ) { es, hidden, skipped, mine -> Quad(es, hidden.keys, skipped, mine) }
                    .mapLatest { (es, hidden, skipped, mine) -> nextMeal(i, es, hidden, skipped, mine) }
            }.collect { n -> _ui.update { it.copy(next = n) } }
        }
        viewModelScope.launch {
            day.flatMapLatest { d ->
                val start = d.minusDays(((d.dayOfWeek.value - firstDayOfWeek.value + 7) % 7).toLong())
                val week = (0L..6L).map(start::plusDays)
                log.range(week.first(), week.last()).map { es -> week to es.map { it.day }.toSet() }
            }.collect { (w, logged) -> _ui.update { it.copy(week = w, loggedInWeek = logged) } }
        }
    }

    /**
     * Called on every resume: the log day rolls over at 04:00 while the app sits in the background.
     * A screen on today moves to the new today; one on another day stays there.
     */
    fun onResume() {
        val meal = Days.meal(LocalDateTime.now().toLocalTime())
        if (meal != mealNow.value) mealChoice.value = null
        mealNow.value = meal
        val now = Days.logDay(LocalDateTime.now())
        if (now == today.value) return
        val follow = day.value == today.value
        today.value = now
        if (follow) day.value = now
        _ui.update { it.copy(today = now, day = day.value) }
    }

    /**
     * Another day, swiped or tapped to on the week strip. Unsaved chips stay on the strip and save
     * to the day on screen; a saved entry's sheet belonged to the last day, so it closes.
     */
    fun swipeTo(d: LocalDate) {
        val to = minOf(d, today.value)
        if (to == day.value) return
        day.value = to
        _ui.update {
            it.copy(day = to, message = null, mealCopy = null, sheet = it.sheet.takeUnless { s -> s is Sheet.OfEntry })
        }
    }

    /** Back to today: the Today tab tapped again. */
    fun showToday() {
        onResume()
        swipeTo(today.value)
    }

    /** A past day from the calendar. Opening a different day drops unsaved chips meant for the last one. */
    fun open(d: LocalDate) {
        if (d == day.value) return
        swipeTo(d)
        _input.value = ""
        _ui.update { it.copy(draft = Draft(), sheet = null) }
    }

    fun onInput(text: String) {
        _input.value = text
        // Typing clears a message; with none showing, [ui] is left alone so a keystroke emits nothing there.
        if (_ui.value.message != null || _ui.value.searchFor != null) _ui.update { it.copy(message = null, searchFor = null) }
    }

    fun dismissMessage() = _ui.update { it.copy(message = null, searchFor = null) }

    /** The message's "Search the food list": the sentence becomes a search, as when there's no model. */
    fun searchInstead() {
        val q = _ui.value.searchFor ?: return
        _ui.update { it.copy(message = null, searchFor = null) }
        openAdd(query = q)
    }

    fun submit() {
        val state = _ui.value
        val text = _input.value.trim()
        if (text.isEmpty() || state.parsing) return
        // No model (unsupported phone, or still downloading): the sentence becomes a search instead
        // of an error, so logging always works.
        if (state.parser != null && state.parser != ParserAvailability.Ready) {
            _input.value = ""
            _ui.update { it.copy(message = null) }
            openAdd(query = TextRules.searchQuery(text))
            return
        }
        _ui.update { it.copy(parsing = true, message = null, searchFor = null) }
        viewModelScope.launch {
            try {
                val items = parser.parse(text).getOrThrow()
                if (items.isEmpty()) {
                    // A model can misjudge a real meal (protein powder read as a supplement, 2026-10-28): never a dead end.
                    _ui.update { it.copy(message = "That didn't read as food eaten, so nothing was added.", searchFor = TextRules.searchQuery(text)) }
                } else {
                    // The user's own food named in full ("ghar ki dal") beats what the model shortened it to ("dal").
                    val own = OwnNames.claim(text, items.map { it.name }, log.myFoods())
                    val drafted = items.mapIndexed { i, it -> own[i]?.let { f -> ownItem(it, f) } ?: draftItem(it) }
                    // New items join any still-unsaved ones: "oh, and a chai" adds to the strip. The
                    // field is cleared only if it still holds what was sent, not something typed since.
                    _input.update { if (it.trim() == text) "" else it }
                    _ui.update {
                        it.copy(
                            draft = it.draft.append(drafted, text),
                            readBy = graph.parser.answeredBy,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ParseException.Unavailable) {
                // Neither the cloud (offline, or it failed) nor Nano could read it: search, as
                // when there's no model at all. No error to show; the sentence isn't lost.
                _input.update { if (it.trim() == text) "" else it }
                openAdd(query = TextRules.searchQuery(text))
            } catch (e: Exception) {
                // The text stays in the field, so trying again is one tap; searching the food list is the other way on.
                // Not for an over-long sentence: that needs splitting, not searching.
                _ui.update { it.copy(message = describe(e), searchFor = TextRules.searchQuery(text).takeIf { e !is ParseException.TooLong }) }
            } finally {
                _ui.update { it.copy(parsing = false) }
            }
        }
    }

    fun showMessage(text: String) = _ui.update { it.copy(message = text) }

    /**
     * A meal photo (chunk 30): shrunk here, named by Gemini, then the same chips as typing, every one
     * highlighted (a photo's amounts are a guess). [temp]: the camera's file, deleted once read.
     */
    fun onPhoto(uri: Uri, temp: File? = null) {
        if (_ui.value.parsing) return
        if (graph.cloudKeys.getValue(CloudProvider.GEMINI).get() == null) {
            temp?.delete()
            _ui.update { it.copy(message = "Photos need a Gemini key: You → Models. The key is free from Google AI Studio.") }
            return
        }
        _ui.update { it.copy(parsing = true, message = null) }
        viewModelScope.launch {
            try {
                val jpeg = MealPhoto.prepare(getApplication(), uri)
                val items = graph.photoParser.parse(jpeg).getOrThrow()
                if (items.isEmpty()) {
                    _ui.update { it.copy(message = "No food found in that photo. Try closer, from above, in good light.") }
                } else {
                    val drafted = items.map { draftItem(it) }
                    _ui.update { it.copy(draft = it.draft.append(drafted, DraftItem.PHOTO_INPUT), readBy = "Gemini, from the photo") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ParseException.Offline) {
                _ui.update { it.copy(message = "Photos need a connection. Type or say it instead.") }
            } catch (e: ParseException.BadKey) {
                _ui.update { it.copy(message = "Gemini didn't accept the key. Check it in You → Models.") }
            } catch (e: ParseException.QuotaExhausted) {
                _ui.update { it.copy(message = "Gemini's free limit is used up for today. Type or say it instead.") }
            } catch (e: Exception) {
                _ui.update { it.copy(message = "Couldn't read that photo. Try again, or type it.") }
            } finally {
                temp?.delete()
                _ui.update { it.copy(parsing = false) }
            }
        }
    }

    private suspend fun draftItem(item: ParsedItem): DraftItem {
        val match = foods.match(item.name, memory)
        val code = when (match) {
            is MatchResult.Matched -> match.food.code
            is MatchResult.Ambiguous -> match.candidates.first().code
            MatchResult.NotFound -> null
        }
        return DraftItem(key = nextKey++, parsed = item, match = match, food = code?.let { foods.food(it) }, sizes = _ui.value.sizes)
    }

    private suspend fun ownItem(item: ParsedItem, food: MyFood): DraftItem {
        val f = foods.food(food.code) ?: return draftItem(item)
        return DraftItem(
            key = nextKey++, parsed = item, match = MatchResult.Matched(Candidate(food.code, food.name), Via.EXACT),
            food = f, sizes = _ui.value.sizes,
        )
    }

    fun pick(key: Long, candidate: Candidate) {
        viewModelScope.launch {
            val food = foods.food(candidate.code) ?: return@launch
            _ui.update { it.copy(draft = it.draft.update(key) { d -> d.pick(food) }) }
        }
    }

    fun setAmount(key: Long, quantity: Double, unit: String) =
        _ui.update { it.copy(draft = it.draft.update(key) { d -> d.amount(quantity, unit) }) }

    fun remove(key: Long) = _ui.update {
        val draft = it.draft.remove(key)
        it.copy(draft = draft, sheet = it.sheet.takeUnless { s -> s is Sheet.OfDraft && draft.items.none { d -> d.key == s.key } })
    }

    fun discard() = _ui.update { it.copy(draft = Draft(), sheet = it.sheet.takeUnless { s -> s is Sheet.OfDraft }) }

    // ---- Item sheet ----

    fun openDraft(key: Long, search: Boolean = false) = _ui.update { it.copy(sheet = Sheet.OfDraft(key, search)) }

    fun openEntry(entry: LogEntry) {
        _ui.update { it.copy(sheet = Sheet.OfEntry(entry, null, searching = false)) }
        viewModelScope.launch {
            val food = foods.food(entry.foodCode)
            val item = DraftItem.fromEntry(entry, food, _ui.value.sizes)
            updateSheet<Sheet.OfEntry>(entry.id) { it.copy(item = item, searching = food == null) }
        }
    }

    fun closeSheet() = _ui.update { it.copy(sheet = null) }

    /** "Say it" in the add hub: Today's input bar listens, as if its mic were tapped. */
    fun requestListen() = _ui.update { it.copy(listen = true) }
    fun listenStarted() = _ui.update { it.copy(listen = false) }
    fun requestType() = _ui.update { it.copy(type = true) }

    /** Ml of water drunk on [d]. */
    fun waterOn(d: LocalDate): Flow<Double> = log.water(d)

    /** One of the user's glasses (Settings → Your portions) more, or less, on [d]. */
    fun glass(d: LocalDate, up: Boolean) {
        val ml = _ui.value.sizes.getValue("glass")
        viewModelScope.launch { log.addWater(d, if (up) ml else -ml) }
    }
    fun typeStarted() = _ui.update { it.copy(type = false) }

    // ---- Adding from the food list (works without the parser) ----

    fun openAdd(query: String = "", scan: Boolean = false) {
        _ui.update { it.copy(sheet = Sheet.Add(query = query, scan = scan)) }
        viewModelScope.launch {
            val t = Days.logDay(LocalDateTime.now())
            val entries = log.range(t.minusDays(Recents.WINDOW_DAYS - 1), t).first()
            // Foods that have since left the database can't be added again.
            val recent = Recents.rank(entries).filter { foods.food(it.code) != null }.take(Recents.LIMIT)
            _ui.update { s -> (s.sheet as? Sheet.Add)?.let { s.copy(sheet = it.copy(recent = recent)) } ?: s }
        }
    }

    /** A usual food, in its usual amount: straight onto the strip (from the add sheet or a chip on Today). */
    fun addRecent(r: RecentFood) {
        viewModelScope.launch {
            val food = foods.food(r.code) ?: return@launch
            val item = DraftItem.fromList(nextKey++, food, _ui.value.sizes, r)
            _ui.update { it.copy(draft = it.draft.add(item), sheet = null, readBy = it.readBy.takeUnless { _ -> it.draft.isEmpty }) }
        }
    }

    /** "Same as yesterday's lunch": the meal's items onto the strip, in the same amounts, to check and save. */
    fun copyMeal() {
        copyEntries(_ui.value.mealCopy?.entries ?: return)
    }

    private data class SuggestInputs(val today: LocalDate, val choice: Meal?, val on: Boolean, val proteinGoal: Int)
    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private suspend fun nextMeal(
        i: SuggestInputs, entries: List<LogEntry>, hidden: Set<String>, skipped: Set<String>, mine: List<MyFood>,
    ): NextMealUi? {
        val now = LocalDateTime.now()
        val (day, next) = Suggestions.nextMeal(now, entries.filter { it.day == i.today })
        val meal = i.choice ?: next
        // Plates count as their parts; the food list knows them (main-safe).
        val parts = entries.map { it.foodCode }.filter { it.startsWith("CMP:") }.distinct()
            .associateWith { c -> foods.food(c)?.parts?.map { it.food.code }.orEmpty() }
        val recipes = mine.filter { it.recipe != null }.map { it.code }.toSet()
        val proteinLeft = i.proteinGoal - Days.total(entries.filter { it.day == i.today }).proteinG
        val fit: ((Nutrients) -> Double)? = if (i.proteinGoal > 0 && proteinLeft > 0) ({ n -> minOf(n.proteinG, proteinLeft) }) else null
        val skipPrefix = Settings.skipKey(day, meal, "")
        val s = withContext(Dispatchers.Default) {
            Suggestions.next(entries, now, meal, { parts[it].orEmpty() }, recipes, fit) { k -> k in hidden || skipPrefix + k in skipped }
        }
        if (s.picks.isEmpty()) return null
        return NextMealUi(day, meal, chosen = i.choice != null, picks = s.picks, floorHit = s.floorHit,
            canLog = day == i.today && meal <= Days.meal(now.toLocalTime()), now = now)
    }

    /** The suggestion card's meal switch. Picking the meal that's next anyway clears the choice. */
    fun chooseMeal(meal: Meal) {
        val next = _ui.value.next
        mealChoice.value = meal.takeUnless { next != null && !next.chosen && it == next.meal }
    }

    /** "Ate this": the meal onto the strip as it was last time, to check and save; an earlier meal saves into its own slot. */
    fun ateSuggestion(s: Suggestion) {
        val n = _ui.value.next ?: return
        copyEntries(s.entries, meal = n.meal.takeIf { it != Days.meal(LocalDateTime.now().toLocalTime()) })
    }

    /** "Not today": gone from this meal's card until tomorrow. */
    fun skipSuggestion(s: Suggestion) {
        val n = _ui.value.next ?: return
        viewModelScope.launch { settings.skipMeal(n.day, n.meal, s.key) }
    }

    /** "Don't suggest": hidden for good (You → Meal suggestions brings it back), with Undo on the snackbar. */
    fun hideSuggestion(s: Suggestion, label: String) {
        viewModelScope.launch {
            settings.setMealHidden(s.key, label, true)
            _events.send(TodayEvent.HiddenMeal(s.key, label))
        }
    }

    fun unhideSuggestion(key: String) {
        viewModelScope.launch { settings.setMealHidden(key, "", false) }
    }

    /** A meal from any day (the add hub's "Pick a day…", then the meal's copy button) onto the strip. [meal]: save into it. */
    fun copyEntries(entries: List<LogEntry>, meal: Meal? = null) {
        if (entries.isEmpty()) return
        viewModelScope.launch {
            val sizes = _ui.value.sizes
            val items = entries.mapNotNull { e -> foods.food(e.foodCode)?.let { DraftItem.copied(nextKey++, e, it, sizes) } }
            val gone = entries.size - items.size
            _ui.update {
                it.copy(
                    draft = it.draft.add(*items.toTypedArray()).let { d -> if (meal != null && it.draft.isEmpty) d.copy(meal = meal) else d },
                    readBy = it.readBy.takeUnless { _ -> it.draft.isEmpty },
                    message = if (gone > 0) "$gone ${if (gone == 1) "food has" else "foods have"} left the food list, so ${if (gone == 1) "it wasn't" else "they weren't"} copied." else null,
                )
            }
        }
    }

    /** A searched food: onto the strip with the item sheet open on it, to set the amount. */
    fun addFood(candidate: Candidate) {
        val last = (_ui.value.sheet as? Sheet.Add)?.recent?.firstOrNull { it.code == candidate.code }
        viewModelScope.launch {
            val food = foods.food(candidate.code) ?: return@launch
            val item = DraftItem.fromList(nextKey++, food, _ui.value.sizes, last)
            _ui.update { it.copy(draft = it.draft.add(item), sheet = Sheet.OfDraft(item.key, searching = false)) }
        }
    }

    /**
     * "Not in the list? Add it": saves the user's own food, then [use]s it like a searched one
     * ([addFood] from the add sheet, [sheetPick] from a chip's search).
     */
    fun createFood(form: LabelForm, use: (Candidate) -> Unit) {
        val food = form.toMyFood() ?: return
        viewModelScope.launch {
            runCatching { log.saveMyFood(food) }
                .onSuccess { id -> use(Candidate(food.copy(id = id).code, food.name)) }
                .onFailure { e -> _ui.update { it.copy(message = "Couldn't save the food${why(e)}. Try again.") } }
        }
    }

    fun setSearching(on: Boolean) = _ui.update {
        it.copy(
            sheet = when (val s = it.sheet) {
                is Sheet.OfDraft -> s.copy(searching = on)
                is Sheet.OfEntry -> s.copy(searching = on)
                is Sheet.Add, null -> s
            },
        )
    }

    suspend fun search(query: String): List<Candidate> = foods.search(query)

    suspend fun searchOnline(query: String): OnlineSearch = graph.onlineFoods.search(query)

    /** A packet scanned before is already one of the user's foods: no network, straight onto the strip. */
    suspend fun lookupBarcode(code: String): BarcodeLookup {
        val mine = log.myFoods().firstOrNull { MyFood.barcodeOf(it.source) == MyFood.normalBarcode(code) }
        return mine?.let { BarcodeLookup.Mine(Candidate(it.code, it.name)) } ?: graph.onlineFoods.product(code)
    }

    fun sheetStep(up: Boolean) = editSheet { it.step(up) }

    fun sheetUnit(unit: String) = editSheet { it.switchUnit(unit) }

    /** "Not this dish?" → a food from search. Keeps the amount; a unit the new food can't do asks again. */
    fun sheetPick(candidate: Candidate) {
        val sheet = _ui.value.sheet ?: return
        viewModelScope.launch {
            val food = foods.food(candidate.code) ?: return@launch
            if (_ui.value.sheet != sheet) return@launch
            editSheet { it.pick(food) }
            setSearching(false)
            // A saved entry corrected by hand teaches memory now; a chip teaches it when saved.
            if (sheet is Sheet.OfEntry) {
                withContext(Dispatchers.IO) { memory.remember(FoodMatcher.memoryKey(sheet.entry.said), food.code) }
            }
        }
    }

    fun sheetMeal(meal: Meal) {
        val s = _ui.value.sheet as? Sheet.OfEntry ?: return
        persist(s.entry.copy(loggedAt = Days.timeIn(s.entry.day, meal)))
    }

    fun sheetDelete() {
        when (val s = _ui.value.sheet) {
            is Sheet.OfDraft -> remove(s.key)
            is Sheet.OfEntry -> {
                closeSheet()
                delete(s.entry)
            }
            is Sheet.Add -> closeSheet()
            null -> Unit
        }
    }

    /** A saved entry, deleted (the sheet's Delete, or a row swiped left). Undo is [restore]. */
    fun delete(entry: LogEntry) {
        viewModelScope.launch {
            writes.withLock { log.delete(listOf(entry.id)) }
            _events.send(TodayEvent.Deleted(entry))
        }
    }

    /** Undo for a delete. The entry comes back with a new id; nothing else refers to ids. */
    fun restore(entry: LogEntry) {
        viewModelScope.launch { writes.withLock { log.add(listOf(entry.copy(id = 0))) } }
    }

    fun setSize(unit: String, ml: Double) {
        val sizes = _ui.value.sizes + (unit to ml)
        _ui.update { it.copy(sizes = sizes, draft = it.draft.withSizes(sizes)) }
        // The open entry is recomputed too: the user is looking at it. Other saved entries keep
        // their snapshot.
        editSheet { it.copy(sizes = sizes) }
        viewModelScope.launch { settings.setSize(unit, ml) }
    }

    private fun editSheet(change: (DraftItem) -> DraftItem) {
        when (val s = _ui.value.sheet) {
            is Sheet.OfDraft -> _ui.update { it.copy(draft = it.draft.update(s.key, change)) }
            is Sheet.OfEntry -> {
                val item = change(s.item ?: return)
                _ui.update { it.copy(sheet = s.copy(item = item)) }
                // Written only once it resolves: a new food whose unit is unknown waits for one.
                if (item.estimate != null) persist(item.applyTo(s.entry))
            }
            is Sheet.Add, null -> Unit
        }
    }

    private fun persist(entry: LogEntry) {
        updateSheet<Sheet.OfEntry>(entry.id) { it.copy(entry = entry) }
        viewModelScope.launch { writes.withLock { log.update(entry) } }
    }

    private inline fun <reified S : Sheet> updateSheet(entryId: Long, change: (S) -> Sheet) = _ui.update {
        val s = it.sheet
        if (s is S && (s !is Sheet.OfEntry || s.entry.id == entryId)) it.copy(sheet = change(s)) else it
    }

    fun save() {
        val draft = _ui.value.draft
        if (!draft.canSave) return
        // Cleared first so a second tap can't save the same items twice; restored if the write fails.
        _ui.update { it.copy(draft = Draft(), sheet = it.sheet.takeUnless { s -> s is Sheet.OfDraft }) }
        viewModelScope.launch {
            val now = LocalDateTime.now()
            // On today: whatever today is now, even if 04:00 passed with the app open. Otherwise the day on screen.
            val target = if (day.value == today.value) Days.logDay(now) else day.value
            // A suggestion taken for an earlier meal today saves into that meal; anything else, as now.
            val at = draft.meal?.takeIf { target == Days.logDay(now) && it != Days.meal(now.toLocalTime()) }
                ?.let { Days.timeIn(target, it) } ?: Days.loggedAt(target, now)
            runCatching { log.add(draft.items.map { it.toEntry(at, draft.inputFor(it)) }) }
                .onSuccess { ids ->
                    withContext(Dispatchers.IO) {
                        draft.items.filter { it.teachesMemory }
                            .forEach { memory.remember(FoodMatcher.memoryKey(it.parsed.name), it.food!!.code) }
                    }
                    onResume() // a save just after 04:00 lands on the new day; show it there
                    mealChoice.value = null // the card moves on to what's next
                    _events.send(TodayEvent.Saved(ids))
                }
                .onFailure { e ->
                    _ui.update { it.copy(draft = draft, message = "Couldn't save${why(e)}. Your items are still here: try again.") }
                }
        }
    }

    fun undo(ids: List<Long>) {
        viewModelScope.launch { writes.withLock { log.delete(ids) } }
    }

    fun setTarget(kcal: Int) {
        val t = kcal.coerceIn(Settings.TARGET_RANGE)
        _ui.update { it.copy(targetKcal = t) }
        viewModelScope.launch { settings.setTargetKcal(t) }
    }

    private fun describe(e: Throwable): String = when (e) {
        is ParseException.Busy -> "The on-device model is busy. Try again in a few seconds."
        is ParseException.QuotaExhausted -> "The on-device model has hit its limit for now. Try again later."
        is ParseException.NotInForeground -> "Keep Scoopful open while it reads your meal."
        is ParseException.Unavailable -> "Gemini Nano isn't available on this phone right now."
        is ParseException.TooLong -> "That's longer than a meal (${e.length} characters). Try it in parts."
        is ParseException.TimedOut, is ParseException.BadOutput -> "Couldn't read that. Try again, or say it differently."
        else -> "Couldn't read that${why(e)}. Try again, or say it differently."
    }

    /** An error's own words in brackets, " (disk full)", or nothing when it has none: never "null". */
    private fun why(e: Throwable): String = e.message?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
}
