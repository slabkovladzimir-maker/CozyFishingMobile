package com.example.cozyfishing

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

@Composable
fun MainAppScreen(controller: FishingGameController) {
    val state by controller.state.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0A1626)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Water, contentDescription = null) },
                    label = { Text("Рыбалка") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF64B5F6),
                        selectedTextColor = Color(0xFF64B5F6),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = Color(0xFF152942)
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) },
                    label = { Text("Снасти") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFFFFD54F),
                        selectedTextColor = Color(0xFFFFD54F),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = Color(0xFF152942)
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.MenuBook, contentDescription = null) },
                    label = { Text("Садок (${state.records.size}/${controller.catalog.size})") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF81C784),
                        selectedTextColor = Color(0xFF81C784),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = Color(0xFF152942)
                    )
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> FishingCanvasTab(controller, state)
                1 -> ShopTab(controller, state)
                2 -> JournalTab(controller, state)
            }
        }
    }
}

@Composable
fun FishingCanvasTab(controller: FishingGameController, state: GameState) {
    val infiniteTransition = rememberInfiniteTransition(label = "waves")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "wavePhase"
    )
    val bobberJitter by infiniteTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(180, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "jitter"
    )

    val maxDepth = controller.rods[state.rodLevel].maxDepth

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        controller.onPointerDown()
                        tryAwaitRelease()
                        controller.onPointerUp()
                    }
                )
            }
    ) {
        // Живой 2D-пейзаж (небо, погода, вода, удочка и поплавок)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val horizonY = h * 0.46f

            // 1. Градиент неба по времени суток
            val skyColors = when (state.timeOfDay) {
                TimeOfDay.MORNING -> listOf(Color(0xFF283E51), Color(0xFFF6A072))
                TimeOfDay.DAY -> listOf(Color(0xFF1E88E5), Color(0xFF90CAF9))
                TimeOfDay.EVENING -> listOf(Color(0xFF1F1C2C), Color(0xFFD66D75))
                TimeOfDay.NIGHT -> listOf(Color(0xFF060B14), Color(0xFF16243B))
            }
            drawRect(brush = Brush.verticalGradient(skyColors, 0f, horizonY))

            // 2. Солнце или Луна
            val celestialColor = if (state.timeOfDay == TimeOfDay.NIGHT) Color(0xFFE3F2FD) else Color(0xFFFFE082)
            drawCircle(
                color = celestialColor.copy(alpha = 0.85f),
                radius = 34.dp.toPx(),
                center = Offset(w * 0.78f, horizonY * 0.35f)
            )

            // 3. Дальний берег / силуэты холмов
            val hillPath = Path().apply {
                moveTo(0f, horizonY)
                quadraticBezierTo(w * 0.25f, horizonY - 45.dp.toPx(), w * 0.55f, horizonY - 12.dp.toPx())
                quadraticBezierTo(w * 0.82f, horizonY - 52.dp.toPx(), w, horizonY - 15.dp.toPx())
                lineTo(w, horizonY)
                close()
            }
            drawPath(hillPath, color = Color(0xFF0E1D2F).copy(alpha = 0.7f))

            // 4. Вода (глубинный градиент)
            val waterColors = when (state.timeOfDay) {
                TimeOfDay.NIGHT -> listOf(Color(0xFF0B1C2E), Color(0xFF040B14))
                else -> listOf(Color(0xFF1565C0), Color(0xFF082038))
            }
            drawRect(
                brush = Brush.verticalGradient(waterColors, horizonY, h),
                topLeft = Offset(0f, horizonY)
            )

            // 5. Анимированные волны на поверхности воды
            for (row in 0..4) {
                val yBase = horizonY + 14.dp.toPx() + row * 38.dp.toPx()
                val path = Path()
                path.moveTo(0f, yBase)
                var x = 0f
                while (x <= w) {
                    val y = yBase + sin(x * 0.02f + wavePhase + row) * 4.dp.toPx()
                    path.lineTo(x, y)
                    x += 16f
                }
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = 0.14f - row * 0.02f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // 6. Поплавок и леска (когда заброшено)
            if (state.phase != GamePhase.IDLE) {
                val progress = if (state.phase == GamePhase.REELING) {
                    (state.fishDistance / state.maxDistance).coerceIn(0.1f, 1f)
                } else 1f

                val bobberX = w * (0.35f + 0.32f * progress)
                val baseBobberY = horizonY + 35.dp.toPx() + (120.dp.toPx() * progress)
                val bobberY = when (state.phase) {
                    GamePhase.BITE -> baseBobberY + 12.dp.toPx() + bobberJitter
                    GamePhase.REELING -> baseBobberY + bobberJitter * 0.7f
                    else -> baseBobberY + sin(wavePhase) * 4.dp.toPx()
                }

                // Кончик удочки снизу слева
                val rodTipX = w * 0.24f
                val bend = state.tension * 55.dp.toPx()
                val rodTipY = h * 0.76f + bend

                // Леска от кончика удочки к поплавку
                drawLine(
                    color = Color.White.copy(alpha = 0.75f),
                    start = Offset(rodTipX, rodTipY),
                    end = Offset(bobberX, bobberY),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Удочка (гнущаяся дуга)
                val rodPath = Path().apply {
                    moveTo(w * 0.04f, h)
                    quadraticBezierTo(w * 0.14f, h * 0.84f, rodTipX, rodTipY)
                }
                drawPath(
                    path = rodPath,
                    color = Color(0xFF4E342E),
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                )

                // Круги на воде при поклёвке
                if (state.phase == GamePhase.BITE || state.phase == GamePhase.REELING) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.35f),
                        radius = 16.dp.toPx() + bobberJitter,
                        center = Offset(bobberX, bobberY),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
// Сам поплавок (красно-белый)
drawCircle(color = Color(0xFFFF5252), radius = 6.dp.toPx(), center = Offset(bobberX, bobberY - 3.dp.toPx()))
drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(bobberX, bobberY + 3.dp.toPx()))
}
// 7. Эффект дождя или тумана
if (state.weather == Weather.RAIN) {
for (i in 0..35) {
val rx = ((i * 97 + (wavePhase * 40).toInt()) % w.toInt()).toFloat()
val ry = ((i * 131 + (wavePhase * 180).toInt()) % h.toInt()).toFloat()
drawLine(
color = Color.White.copy(alpha = 0.25f),
start = Offset(rx, ry),
end = Offset(rx - 6f, ry + 18f),
strokeWidth = 1.5.dp.toPx()
)
}
} else if (state.weather == Weather.FOG) {
drawRect(color = Color.White.copy(alpha = 0.16f))
}
}
// Верхняя панель интерфейса (Монеты, Погода, Время суток, Звук)
Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Surface(color = Color(0xAA0A1626), shape = RoundedCornerShape(16.dp)) {
Row(
modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
verticalAlignment = Alignment.CenterVertically
) {
Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = Color(0xFFFFD54F))
Spacer(modifier = Modifier.width(6.dp))
Text("${state.coins}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
}
}
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
FilterChip(
selected = true,
onClick = { controller.cycleTime() },
label = { Text(state.timeOfDay.label, color = Color.White) },
colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xAA0A1626))
)
FilterChip(
selected = true,
onClick = { controller.cycleWeather() },
label = { Text(state.weather.label, color = Color.White) },
colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xAA0A1626))
)
IconButton(
onClick = { controller.toggleSound() },
modifier = Modifier.background(Color(0xAA0A1626), RoundedCornerShape(50))
) {
Icon(
imageVector = if (state.soundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
contentDescription = null,
tint = Color.White
)
}
}
}
Spacer(modifier = Modifier.height(12.dp))
// Выбор глубины заброса
Surface(
color = Color(0xAA0A1626),
shape = RoundedCornerShape(16.dp),
modifier = Modifier.align(Alignment.CenterHorizontally)
) {
Row(
modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
verticalAlignment = Alignment.CenterVertically
) {
IconButton(onClick = { controller.changeDepth(-1) }) {
Icon(Icons.Default.Remove, contentDescription = null, tint = Color.White)
}
Text(
text = "Глубина: ${state.depth} / $maxDepth м",
color = Color.White,
fontWeight = FontWeight.SemiBold,
fontSize = 15.sp
)
IconButton(onClick = { controller.changeDepth(1) }) {
Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
}
}
}
}
// Нижний блок статуса и шкалы натяжения лески
Column(
modifier = Modifier
.align(Alignment.BottomCenter)
.fillMaxWidth()
.padding(20.dp),
horizontalAlignment = Alignment.CenterHorizontally
) {
if (state.phase == GamePhase.REELING) {
Text(
text = "Дистанция: ${"%.1f".format(state.fishDistance)} м",
color = Color.White,
fontSize = 13.sp
)
Spacer(modifier = Modifier.height(6.dp))
LinearProgressIndicator(
progress = { state.tension.coerceIn(0f, 1f) },
modifier = Modifier.fillMaxWidth().height(14.dp),
color = when {
state.tension > 0.8f -> Color(0xFFFF5252)
state.tension > 0.5f -> Color(0xFFFFCA28)
else -> Color(0xFF66BB6A)
},
trackColor = Color.Black.copy(alpha = 0.45f)
)
Spacer(modifier = Modifier.height(12.dp))
}
Surface(
color = when (state.phase) {
GamePhase.BITE -> Color(0xFFE53935)
GamePhase.CAUGHT -> Color(0xFF2E7D32)
else -> Color(0xCC0A1626)
},
shape = RoundedCornerShape(18.dp),
modifier = Modifier.fillMaxWidth()
) {
Text(
text = state.statusText,
color = Color.White,
fontWeight = FontWeight.Bold,
fontSize = 16.sp,
textAlign = TextAlign.Center,
modifier = Modifier.padding(vertical = 16.dp, horizontal = 12.dp)
)
}
}
}
}
@Composable
fun ShopTab(controller: FishingGameController, state: GameState) {
val curRod = controller.rods[state.rodLevel]
val nextRod = controller.rods.getOrNull(state.rodLevel + 1)
val curLine = controller.lines[state.lineLevel]
val nextLine = controller.lines.getOrNull(state.lineLevel + 1)
val curBait = controller.baits[state.baitLevel]
val nextBait = controller.baits.getOrNull(state.baitLevel + 1)
Column(
modifier = Modifier
.fillMaxSize()
.background(Color(0xFF0E1D2F))
.padding(16.dp),
verticalArrangement = Arrangement.spacedBy(14.dp)
) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Text("Рыболовный магазин", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
Text("${state.coins} монет", color = Color(0xFFFFD54F), fontSize = 18.sp, fontWeight = FontWeight.Bold)
}
UpgradeCard(
title = "Удилище: ${curRod.name}",
subtitle = "Макс. глубина: ${curRod.maxDepth} м",
nextTitle = nextRod?.let { "${it.name} (до ${it.maxDepth} м)" },
price = nextRod?.price,
canAfford = nextRod != null && state.coins >= nextRod.price,
onBuy = { controller.buyRod() }
)
UpgradeCard(
title = "Леска: ${curLine.name}",
subtitle = "Запас прочности: x${curLine.durability}",
nextTitle = nextLine?.let { "${it.name} (x${it.durability})" },
price = nextLine?.price,
canAfford = nextLine != null && state.coins >= nextLine.price,
onBuy = { controller.buyLine() }
)
UpgradeCard(
title = "Наживка: ${curBait.name}",
subtitle = "Шанс редкой рыбы: x${curBait.rarityBonus}",
nextTitle = nextBait?.let { "${it.name} (x${it.rarityBonus})" },
price = nextBait?.price,
canAfford = nextBait != null && state.coins >= nextBait.price,
onBuy = { controller.buyBait() }
)
}
}
@Composable
fun UpgradeCard(
title: String,
subtitle: String,
nextTitle: String?,
price: Int?,
canAfford: Boolean,
onBuy: () -> Unit
) {
Card(
colors = CardDefaults.cardColors(containerColor = Color(0xFF162B45)),
shape = RoundedCornerShape(16.dp),
modifier = Modifier.fillMaxWidth()
) {
Column(modifier = Modifier.padding(16.dp)) {
Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
Text(subtitle, color = Color(0xFF90CAF9), fontSize = 13.sp)
Spacer(modifier = Modifier.height(10.dp))
if (nextTitle != null && price != null) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Text("Далее: $nextTitle", color = Color.LightGray, fontSize = 13.sp, modifier = Modifier.weight(1f))
Button(
onClick = onBuy,
enabled = canAfford,
colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
) {
Text("$price монет")
}
}
} else {
Text("Максимальный уровень!", color = Color(0xFF81C784), fontWeight = FontWeight.Bold, fontSize = 13.sp)
}
}
}
}
@Composable
fun JournalTab(controller: FishingGameController, state: GameState) {
Column(
modifier = Modifier
.fillMaxSize()
.background(Color(0xFF0E1D2F))
.padding(16.dp)
) {
Text(
text = "Садок и энциклопедия (${state.records.size} из ${controller.catalog.size})",
color = Color.White,
fontSize = 20.sp,
fontWeight = FontWeight.Bold
)
Spacer(modifier = Modifier.height(12.dp))
LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
items(controller.catalog) { fish ->
val caughtCount = state.catchCounts[fish.id] ?: 0
val recordWeight = state.records[fish.id] ?: 0f
val unlocked = caughtCount > 0
Card(
colors = CardDefaults.cardColors(
containerColor = if (unlocked) Color(0xFF162B45) else Color(0xFF0B1522)
),
shape = RoundedCornerShape(14.dp),
modifier = Modifier.fillMaxWidth()
) {
Column(modifier = Modifier.padding(14.dp)) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween
) {
Text(
text = if (unlocked) fish.name else "??? (${fish.rarity})",
color = if (unlocked) Color.White else Color.Gray,
fontWeight = FontWeight.Bold,
fontSize = 16.sp
)
Text(
text = "Глубина: ${fish.minDepth}–${fish.maxDepth} м",
color = Color(0xFF64B5F6),
fontSize = 13.sp
)
}
Spacer(modifier = Modifier.height(4.dp))
Text(
text = fish.description,
color = Color.LightGray,
fontSize = 13.sp
)
if (unlocked) {
Spacer(modifier = Modifier.height(6.dp))
Text(
text = "Поймано: $caughtCount шт. • Личный рекорд: $recordWeight кг",
color = Color(0xFF81C784),
fontSize = 13.sp,
fontWeight = FontWeight.SemiBold
)
}
}
}
}
}
}
}
