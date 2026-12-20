package com.example.cozyfishing

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.roundToInt
import kotlin.random.Random

enum class GamePhase { IDLE, CASTING, WAITING, BITE, REELING, CAUGHT, ESCAPED }

enum class TimeOfDay(val label: String) {
    MORNING("Утро"), DAY("День"), EVENING("Вечер"), NIGHT("Ночь")
}

enum class Weather(val label: String) {
    CLEAR("Ясно"), RAIN("Дождь"), FOG("Туман")
}

data class FishSpecies(
    val id: String,
    val name: String,
    val minDepth: Int,
    val maxDepth: Int,
    val minWeight: Float,
    val maxWeight: Float,
    val strength: Float,
    val rarity: String,
    val basePrice: Int,
    val preferredTime: TimeOfDay? = null,
    val preferredWeather: Weather? = null,
    val description: String
)

data class RodUpgrade(val level: Int, val name: String, val maxDepth: Int, val price: Int)
data class LineUpgrade(val level: Int, val name: String, val durability: Float, val price: Int)
data class BaitUpgrade(val level: Int, val name: String, val rarityBonus: Float, val price: Int)

data class CaughtLog(val fishName: String, val weight: Float, val depth: Int, val coinsEarned: Int, val isRecord: Boolean)

data class GameState(
    val phase: GamePhase = GamePhase.IDLE,
    val coins: Int = 50,
    val depth: Int = 3,
    val rodLevel: Int = 0,
    val lineLevel: Int = 0,
    val baitLevel: Int = 0,
    val tension: Float = 0f,
    val fishDistance: Float = 0f,
    val maxDistance: Float = 5f,
    val activeFish: FishSpecies? = null,
    val lastLog: CaughtLog? = null,
    val statusText: String = "Нажмите на воду, чтобы забросить",
    val timeOfDay: TimeOfDay = TimeOfDay.MORNING,
    val weather: Weather = Weather.CLEAR,
    val records: Map<String, Float> = emptyMap(),
    val catchCounts: Map<String, Int> = emptyMap(),
    val recentLogs: List<CaughtLog> = emptyList(),
    val soundEnabled: Boolean = true
)

class FishingGameController(private val context: Context, private val scope: CoroutineScope) {

    private val prefs = context.getSharedPreferences("cozy_fishing_save", Context.MODE_PRIVATE)
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val toneGen = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 65) }.getOrNull()

    val rods = listOf(
        RodUpgrade(0, "Бамбуковая удочка", 10, 0),
        RodUpgrade(1, "Углепластиковый спиннинг", 22, 150),
        RodUpgrade(2, "Матчевое удилище Pro", 40, 450),
        RodUpgrade(3, "Глубоководный фидер", 65, 1100),
        RodUpgrade(4, "Морской трофейный бланк", 100, 2500)
    )

    val lines = listOf(
        LineUpgrade(0, "Монолеска 0.18 мм", 1.0f, 0),
        LineUpgrade(1, "Флюорокарбон 0.25 мм", 1.25f, 120),
        LineUpgrade(2, "Плетёный шнур 4X", 1.55f, 380),
        LineUpgrade(3, "Кевларовая нить 8X", 1.95f, 950),
        LineUpgrade(4, "Титановый поводок Ultra", 2.45f, 2200)
    )

    val baits = listOf(
        BaitUpgrade(0, "Хлебный мякиш", 1.0f, 0),
        BaitUpgrade(1, "Навозный червь", 1.2f, 100),
        BaitUpgrade(2, "Опарыш и мотыль", 1.45f, 300),
        BaitUpgrade(3, "Воблер-минноу", 1.75f, 800),
        BaitUpgrade(4, "Королевская блесна", 2.15f, 1800)
    )

    val catalog = listOf(
        FishSpecies("roach", "Плотва", 1, 8, 0.15f, 0.8f, 0.28f, "Обычная", 15, description = "Любит спокойную воду у берега."),
        FishSpecies("perch", "Окунь", 1, 12, 0.2f, 1.4f, 0.36f, "Обычная", 22, TimeOfDay.MORNING, description = "Полосатый хищник, активен на рассвете."),
        FishSpecies("crucian", "Карась", 2, 10, 0.3f, 2.1f, 0.34f, "Обычная", 28, preferredWeather = Weather.CLEAR, description = "Предпочитает тёплую ясную погоду."),
        FishSpecies("bream", "Лещ", 4, 18, 0.8f, 4.2f, 0.48f, "Необычная", 45, TimeOfDay.MORNING, description = "Держится стаями на средних бровках."),
        FishSpecies("tench", "Линь", 3, 15, 0.6f, 3.5f, 0.52f, "Необычная", 55, preferredWeather.FOG, description = "Осторожная рыба, выходит кормиться в туман."),
        FishSpecies("pike", "Щука", 4, 25, 1.5f, 9.5f, 0.72f, "Редкая", 85, preferredWeather.RAIN, description = "Засадный хищник, обожает пасмурную погоду."),
        FishSpecies("zander", "Судак", 8, 35, 1.2f, 7.8f, 0.68f, "Редкая", 95, TimeOfDay.EVENING, description = "Охотится на глубине в вечерних сумерках."),
        FishSpecies("carp", "Сазан", 6, 30, 2.5f, 16.0f, 0.85f, "Редкая", 120, description = "Мощный боец, делает резкие рывки ко дну."),
        FishSpecies("burbot", "Налим", 14, 48, 1.5f, 8.0f, 0.75f, "Трофей", 160, TimeOfDay.NIGHT, description = "Ночной обитатель холодных глубин."),
        FishSpecies("catfish", "Сом", 18, 65, 6.0f, 45.0f, 1.05f, "Трофей", 240, TimeOfDay.NIGHT, description = "Хозяин глубоких ям, выходит ночью."),
        FishSpecies("trout", "Форель", 12, 42, 1.0f, 5.5f, 0.82f, "Трофей", 210, preferredWeather.RAIN, description = "Стремительная рыба чистых прохладных вод."),
        FishSpecies("sterlet", "Стерлядь", 25, 70, 1.8f, 9.0f, 0.90f, "Легендарная", 320, description = "Ценная донная рыба из семейства осетровых."),
        FishSpecies("taimen", "Таймень", 35, 85, 8.0f, 38.0f, 1.22f, "Легендарная", 480, TimeOfDay.EVENING, description = "Речной тигр, требует самой прочной лески."),
        FishSpecies("beluga", "Белуга", 50, 100, 25.0f, 95.0f, 1.45f, "Мифическая", 850, description = "Гигант самых глубоких впадин водоёма.")
    )

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<GameState> = _state.asStateFlow()

    private var gameLoop: Job? = null
    private var isPulling = false
    private var cycleCounter = 0

    private fun loadInitialState(): GameState {
        val coins = prefs.getInt("coins", 50)
        val rod = prefs.getInt("rod", 0)
        val line = prefs.getInt("line", 0)
        val bait = prefs.getInt("bait", 0)
        val sound = prefs.getBoolean("sound", true)
        val records = mutableMapOf<String, Float>()
        val counts = mutableMapOf<String, Int>()
        catalog.forEach { fish ->
            val rec = prefs.getFloat("rec_${fish.id}", 0f)
            val cnt = prefs.getInt("cnt_${fish.id}", 0)
            if (rec > 0f) records[fish.id] = rec
            if (cnt > 0) counts[fish.id] = cnt
        }
        return GameState(
            coins = coins,
            rodLevel = rod,
            lineLevel = line,
            baitLevel = bait,
            records = records,
            catchCounts = counts,
            soundEnabled = sound
        )
    }

    private fun saveProgress(s: GameState) {
        prefs.edit().apply {
            putInt("coins", s.coins)
            putInt("rod", s.rodLevel)
            putInt("line", s.lineLevel)
            putInt("bait", s.baitLevel)
            putBoolean("sound", s.soundEnabled)
            s.records.forEach { (id, w) -> putFloat("rec_$id", w) }
            s.catchCounts.forEach { (id, c) -> putInt("cnt_$id", c) }
            apply()
        }
    }

    fun toggleSound() {
        _state.update {
            val next = it.copy(soundEnabled = !it.soundEnabled)
            saveProgress(next)
            next
        }
    }

    fun changeDepth(delta: Int) {
        val s = _state.value
        if (s.phase != GamePhase.IDLE && s.phase != GamePhase.CAUGHT && s.phase != GamePhase.ESCAPED) return
        val maxD = rods[s.rodLevel].maxDepth
        val nextDepth = (s.depth + delta).coerceIn(1, maxD)
        _state.update { it.copy(phase = GamePhase.IDLE, depth = nextDepth, statusText = "Глубина заброса: $nextDepth м") }
    }

    fun cycleWeather() {
        if (_state.value.phase != GamePhase.IDLE) return
        val all = Weather.entries
        _state.update { it.copy(weather = all[(it.weather.ordinal + 1) % all.size]) }
    }

    fun cycleTime() {
        if (_state.value.phase != GamePhase.IDLE) return
        val all = TimeOfDay.entries
        _state.update { it.copy(timeOfDay = all[(it.timeOfDay.ordinal + 1) % all.size]) }
    }

    fun buyRod() {
        val s = _state.value
        val next = rods.getOrNull(s.rodLevel + 1) ?: return
        if (s.coins < next.price) return
        playTone(ToneGenerator.TONE_PROP_ACK, 150)
        _state.update {
            val updated = it.copy(coins = it.coins - next.price, rodLevel = next.level)
            saveProgress(updated)
            updated
        }
    }

    fun buyLine() {
        val s = _state.value
        val next = lines.getOrNull(s.lineLevel + 1) ?: return
        if (s.coins < next.price) return
        playTone(ToneGenerator.TONE_PROP_ACK, 150)
        _state.update {
            val updated = it.copy(coins = it.coins - next.price, lineLevel = next.level)
            saveProgress(updated)
            updated
        }
    }

    fun buyBait() {
        val s = _state.value
        val next = baits.getOrNull(s.baitLevel + 1) ?: return
        if (s.coins < next.price) return
        playTone(ToneGenerator.TONE_PROP_ACK, 150)
        _state.update {
            val updated = it.copy(coins = it.coins - next.price, baitLevel = next.level)
            saveProgress(updated)
            updated
        }
    }

    fun onPointerDown() {
        isPulling = true
        when (_state.value.phase) {
            GamePhase.IDLE, GamePhase.CAUGHT, GamePhase.ESCAPED -> startCast()
            GamePhase.BITE -> hookFish()
            else -> Unit
        }
    }

    fun onPointerUp() {
        isPulling = false
    }

    private fun startCast() {
        gameLoop?.cancel()
        gameLoop = scope.launch {
            val d = _state.value.depth
            playTone(ToneGenerator.TONE_SUP_DIAL, 120)
            _state.update {
                it.copy(
                    phase = GamePhase.CASTING,
                    tension = 0f,
                    lastLog = null,
                    statusText = "Заброс на $d м...")
}
delay(850)
_state.update { it.copy(phase = GamePhase.WAITING, statusText = "Ждём поклёвку...") }
val waitMs = Random.nextLong(2200, 5800)
delay(waitMs)
val fish = pickFish(d, _state.value.timeOfDay, _state.value.weather, baits[_state.value.baitLevel].rarityBonus)
vibrate(220)
playTone(ToneGenerator.TONE_PROP_BEEP2, 200)
_state.update {
it.copy(
phase = GamePhase.BITE,
activeFish = fish,
statusText = "КЛЮЁТ! Жми подсечку!"
)
}
delay(1500)
if (_state.value.phase == GamePhase.BITE) {
_state.update {
it.copy(
phase = GamePhase.ESCAPED,
activeFish = null,
statusText = "Не успели подсечь — рыба ушла"
)
}
}
}
}
private fun hookFish() {
val fish = _state.value.activeFish ?: return
gameLoop?.cancel()
playTone(ToneGenerator.TONE_PROP_BEEP, 100)
gameLoop = scope.launch {
val startDist = (_state.value.depth * 0.8f).coerceAtLeast(4f)
var dist = startDist
var tension = 0.28f
val lineDurability = lines[_state.value.lineLevel].durability
_state.update {
it.copy(
phase = GamePhase.REELING,
fishDistance = dist,
maxDistance = startDist,
tension = tension,
statusText = "Тяни! Не перетяни леску"
)
}
while (isActive && _state.value.phase == GamePhase.REELING) {
delay(50)
val burst = if (Random.nextFloat() < 0.14f) fish.strength * 0.048f else fish.strength * 0.015f
val effectiveLoad = burst / lineDurability
if (isPulling) {
tension += (0.021f / lineDurability) + effectiveLoad
dist -= 0.17f + (_state.value.rodLevel * 0.02f)
} else {
tension -= 0.030f
dist += (fish.strength * 0.032f) / lineDurability
}
tension = tension.coerceIn(0f, 1.05f)
if (tension >= 1.0f) {
vibrate(350)
playTone(ToneGenerator.TONE_SUP_ERROR, 250)
_state.update {
it.copy(
phase = GamePhase.ESCAPED,
tension = 1f,
activeFish = null,
statusText = "Леска лопнула! Нужна леска прочнее"
)
}
break
}
if (dist <= 0f) {
val rawW = Random.nextFloat() * (fish.maxWeight - fish.minWeight) + fish.minWeight
val weight = (rawW * 100).roundToInt() / 100f
val mult = (weight / fish.minWeight).coerceIn(1f, 2.5f)
val earned = (fish.basePrice * mult).roundToInt()
val prevRec = _state.value.records[fish.id] ?: 0f
val isNewRecord = weight > prevRec
val newRecords = if (isNewRecord) _state.value.records + (fish.id to weight) else _state.value.records
val newCounts = _state.value.catchCounts + (fish.id to ((_state.value.catchCounts[fish.id] ?: 0) + 1))
val log = CaughtLog(fish.name, weight, _state.value.depth, earned, isNewRecord)
vibrate(180)
playTone(ToneGenerator.TONE_PROP_ACK, 260)
// Плавная автоматическая смена времени суток каждые 4 заброса
cycleCounter++
val nextTime = if (cycleCounter % 4 == 0) {
val all = TimeOfDay.entries
all[(_state.value.timeOfDay.ordinal + 1) % all.size]
} else _state.value.timeOfDay
_state.update {
val updated = it.copy(
phase = GamePhase.CAUGHT,
tension = 0f,
fishDistance = 0f,
coins = it.coins + earned,
lastLog = log,
records = newRecords,
catchCounts = newCounts,
recentLogs = (listOf(log) + it.recentLogs).take(30),
timeOfDay = nextTime,
statusText = "Поймано: ${fish.name} ($weight кг) +$earned монет!"
)
saveProgress(updated)
updated
}
break
}
if (tension > 0.82f && Random.nextFloat() < 0.25f) {
vibrate(35)
}
_state.update { it.copy(tension = tension, fishDistance = dist.coerceAtLeast(0f)) }
}
}
}
private fun pickFish(depth: Int, time: TimeOfDay, weather: Weather, rarityBonus: Float): FishSpecies {
val candidates = catalog.filter { depth in it.minDepth..it.maxDepth }.ifEmpty { catalog }
val weightedPool = mutableListOf<FishSpecies>()
for (fish in candidates) {
var weight = when (fish.rarity) {
"Обычная" -> 10
"Необычная" -> (6 * rarityBonus).roundToInt()
"Редкая" -> (4 * rarityBonus).roundToInt()
"Трофей" -> (2 * rarityBonus).roundToInt()
else -> (1 * rarityBonus).roundToInt()
}
if (fish.preferredTime == time) weight += 5
if (fish.preferredWeather == weather) weight += 5
repeat(weight.coerceAtLeast(1)) { weightedPool.add(fish) }
}
return weightedPool.random()
}
private fun vibrate(ms: Long) {
vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
}
private fun playTone(tone: Int, durationMs: Int) {
if (_state.value.soundEnabled) {
runCatching { toneGen?.startTone(tone, durationMs) }
}
}
}
