package com.shanqiu.ui.game

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.consumeAllChanges
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private enum class Level(val index: Int, val targetSeconds: Int) {
    One(index = 1, targetSeconds = 30),
    Two(index = 2, targetSeconds = 30),
}

private data class Obstacle(
    val id: Long,
    var x: Float,
    var y: Float,
    val r: Float,
    val vy: Float,
    val vx: Float,
)

private data class Particle(
    val id: Long,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float, // 0..1
    val color: Color,
    val r: Float
)

private data class Star(
    var x: Float, // 0..1
    var y: Float, // 0..1
    val r: Float,
    val a: Float,
    val speed: Float
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("shanqiu", Context.MODE_PRIVATE) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var bestScore by remember { mutableStateOf(prefs.getInt("best_score", 0)) }

    var running by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf(false) }

    var level by remember { mutableStateOf(Level.One) }
    var transitioning by remember { mutableStateOf(false) }
    var pendingAdvance by remember { mutableStateOf(false) }

    // total score = total seconds survived across levels (for best score)
    var score by remember { mutableStateOf(0) }
    var totalElapsedMs by remember { mutableStateOf(0L) }
    var levelElapsedMs by remember { mutableStateOf(0L) }
    var lastSpawnMs by remember { mutableStateOf(0L) }

    var bgPhase by remember { mutableStateOf(0f) }

    var arenaSize by remember { mutableStateOf(IntSize(1, 1)) }
    var playerX by remember { mutableStateOf(0.5f) } // 0..1

    val obstacles = remember { mutableStateListOf<Obstacle>() }
    val particles = remember { mutableStateListOf<Particle>() }
    val playerTrail = remember { ArrayDeque<Offset>(64) }
    val stars = remember {
        MutableList(90) {
            Star(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                r = Random.nextFloat().coerceIn(0.8f, 2.1f),
                a = Random.nextFloat().coerceIn(0.05f, 0.18f),
                speed = Random.nextFloat().coerceIn(10f, 46f)
            )
        }
    }

    fun saveBestIfNeeded() {
        if (score > bestScore) {
            bestScore = score
            prefs.edit().putInt("best_score", bestScore).apply()
        }
    }

    fun resetAll() {
        running = true
        paused = false
        gameOver = false
        won = false

        level = Level.One
        transitioning = false
        pendingAdvance = false

        score = 0
        totalElapsedMs = 0L
        levelElapsedMs = 0L
        lastSpawnMs = 0L
        bgPhase = 0f

        obstacles.clear()
        particles.clear()
        playerTrail.clear()
        playerX = 0.5f
    }

    fun resetLevelOnly(newLevel: Level) {
        level = newLevel
        levelElapsedMs = 0L
        lastSpawnMs = 0L
        obstacles.clear()
        particles.clear()
        playerTrail.clear()
        playerX = 0.5f
    }

    fun endGame(isWin: Boolean) {
        running = false
        paused = false
        gameOver = true
        won = isWin
        saveBestIfNeeded()
    }

    fun spawnBurst(at: Offset, intensity: Int, baseColor: Color) {
        val n = intensity.coerceIn(10, 90)
        repeat(n) {
            val ang = Random.nextFloat() * (Math.PI.toFloat() * 2f)
            val sp = Random.nextFloat().coerceIn(120f, 560f)
            val vx = kotlin.math.cos(ang) * sp
            val vy = kotlin.math.sin(ang) * sp
            val r = Random.nextFloat().coerceIn(1.6f, 3.8f)
            val color = baseColor.copy(alpha = Random.nextFloat().coerceIn(0.35f, 0.9f))
            particles.add(
                Particle(
                    id = System.nanoTime(),
                    x = at.x,
                    y = at.y,
                    vx = vx,
                    vy = vy,
                    life = 1f,
                    color = color,
                    r = r
                )
            )
        }
    }

    // Handle level transition outside the frame loop
    LaunchedEffect(pendingAdvance) {
        if (!pendingAdvance) return@LaunchedEffect
        pendingAdvance = false
        transitioning = true
        paused = true
        obstacles.clear()
        // keep particles for a moment
        delay(800)
        particles.clear()
        resetLevelOnly(Level.Two)
        transitioning = false
        paused = false
    }

    LaunchedEffect(running, paused, arenaSize, level) {
        if (!running || paused) return@LaunchedEffect
        var lastNanos = 0L

        while (running && !paused) {
            withFrameNanos { now ->
                if (lastNanos == 0L) {
                    lastNanos = now
                    return@withFrameNanos
                }

                val dtMs = ((now - lastNanos) / 1_000_000L).coerceIn(1L, 20L)
                lastNanos = now
                val dt = dtMs / 1000f

                val width = arenaSize.width.toFloat().coerceAtLeast(1f)
                val height = arenaSize.height.toFloat().coerceAtLeast(1f)
                val minDim = width.coerceAtMost(height)

                bgPhase = (bgPhase + dt * (if (level == Level.Two) 1.35f else 0.85f)) % 10_000f

                totalElapsedMs += dtMs
                levelElapsedMs += dtMs
                score = (totalElapsedMs / 1000L).toInt()
                val levelSeconds = (levelElapsedMs / 1000L).toInt()

                // Win condition per level
                if (levelSeconds >= level.targetSeconds) {
                    if (level == Level.One) {
                        val p = Offset(playerX.coerceIn(0f, 1f) * width, height * 0.86f)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        spawnBurst(p, intensity = 24, baseColor = Color(0xFF64FFDA))
                        pendingAdvance = true
                    } else {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        endGame(true)
                    }
                    return@withFrameNanos
                }

                // Difficulty curve
                val spawnInterval = when (level) {
                    Level.One -> (620L - levelSeconds * 8L).coerceIn(220L, 620L)
                    Level.Two -> (180L - levelSeconds * 2L).coerceIn(70L, 180L)
                }

                val spawnsPerTick = when (level) {
                    Level.One -> 1
                    Level.Two -> if (levelSeconds >= 8) 2 else 1
                }

                if (levelElapsedMs - lastSpawnMs >= spawnInterval) {
                    lastSpawnMs = levelElapsedMs
                    repeat(spawnsPerTick) { idx ->
                        val baseR = (minDim * 0.028f).coerceIn(10f, 22f)
                        val r = when (level) {
                            Level.One -> baseR * Random.nextFloat().coerceIn(0.85f, 1.25f)
                            Level.Two -> baseR * Random.nextFloat().coerceIn(0.62f, 1.05f)
                        }
                        val x = Random.nextFloat().coerceIn(0.06f, 0.94f) * width
                        val vyBase = when (level) {
                            Level.One -> 320f + levelSeconds * 10f
                            Level.Two -> 980f + levelSeconds * 36f
                        }
                        val vy = vyBase * Random.nextFloat().coerceIn(0.85f, 1.25f)
                        val vx = when (level) {
                            Level.One -> Random.nextFloat().coerceIn(-60f, 60f)
                            Level.Two -> Random.nextFloat().coerceIn(-300f, 300f)
                        }

                        obstacles.add(
                            Obstacle(
                                id = now + idx,
                                x = x,
                                y = -r - 8f,
                                r = r,
                                vy = vy,
                                vx = vx
                            )
                        )
                    }
                }

                // Player
                val playerR = (minDim * 0.035f).coerceIn(14f, 28f)
                val playerPos = Offset(playerX.coerceIn(0f, 1f) * width, height * 0.86f)

                playerTrail.addFirst(playerPos)
                while (playerTrail.size > 22) playerTrail.removeLast()

                // Obstacles update + collision
                val it = obstacles.iterator()
                while (it.hasNext()) {
                    val o = it.next()
                    o.y += o.vy * dt
                    o.x += o.vx * dt

                    if (o.x < o.r) o.x = o.r
                    if (o.x > width - o.r) o.x = width - o.r

                    if (o.y - o.r > height + 60f) {
                        it.remove()
                        continue
                    }

                    val d = hypot((o.x - playerPos.x).toDouble(), (o.y - playerPos.y).toDouble()).toFloat()
                    if (d < o.r + playerR) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        spawnBurst(Offset(o.x, o.y), intensity = if (level == Level.Two) 76 else 52, baseColor = Color(0xFFFF5252))
                        endGame(false)
                        return@withFrameNanos
                    }
                }

                // Stars drift
                val starSpeed = if (level == Level.Two) 2.2f else 1.0f
                for (s in stars) {
                    s.y += (s.speed * starSpeed) * dt / height
                    if (s.y > 1.03f) {
                        s.y = -0.03f
                        s.x = Random.nextFloat()
                    }
                }

                // Particles update
                val pit = particles.iterator()
                while (pit.hasNext()) {
                    val p = pit.next()
                    p.life -= dt * 1.8f
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.vx *= (1f - dt * 1.4f).coerceIn(0f, 1f)
                    p.vy += 980f * dt * 0.12f
                    if (p.life <= 0f) pit.remove()
                }
            }
        }
    }

    val levelSeconds = (levelElapsedMs / 1000L).toInt()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("闪球") },
                actions = {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("第 ${level.index} 关  ${levelSeconds}/${level.targetSeconds}s", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "总计：$score s · 最高：$bestScore",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    IconButton(
                        onClick = { if (running) paused = !paused },
                        enabled = running && !gameOver && !transitioning
                    ) {
                        Icon(
                            imageVector = if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (paused) "继续" else "暂停"
                        )
                    }
                }
            )
        }
    ) { padding ->
        val pulse = (0.5f + 0.5f * sin(bgPhase * 0.7f)).toFloat()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF070B18),
                            Color(0xFF101A3A),
                            Color(0xFF0B0F22)
                        )
                    )
                )
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDrag = { change, dragAmount ->
                                change.consumeAllChanges()
                                val w = arenaSize.width.toFloat().coerceAtLeast(1f)
                                val newPx = (playerX * w + dragAmount.x).coerceIn(0f, w)
                                playerX = (newPx / w).coerceIn(0f, 1f)
                            }
                        )
                    }
                    .onSizeChanged { arenaSize = it }
            ) {
                val width = size.width
                val height = size.height
                val minDim = width.coerceAtMost(height)

                val playerR = (minDim * 0.035f).coerceIn(14f, 28f)
                val player = Offset(playerX.coerceIn(0f, 1f) * width, height * 0.86f)

                // Vignette
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0B1026).copy(alpha = 0.0f),
                            Color(0xFF000000).copy(alpha = 0.55f)
                        ),
                        center = Offset(width * 0.5f, height * 0.45f),
                        radius = minDim * 0.9f
                    ),
                    size = size
                )

                // Stars
                for (s in stars) {
                    drawCircle(
                        color = Color.White.copy(alpha = s.a),
                        radius = s.r,
                        center = Offset(s.x * width, s.y * height)
                    )
                }

                // Obstacles (glow + core)
                for (o in obstacles) {
                    val c = Offset(o.x, o.y)
                    val glowR = o.r * (2.4f + 0.25f * pulse)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFF5A5F).copy(alpha = 0.35f),
                                Color(0xFFFF5A5F).copy(alpha = 0.0f)
                            ),
                            center = c,
                            radius = glowR
                        ),
                        radius = glowR,
                        center = c
                    )
                    drawCircle(color = Color(0xFFFF3D57), radius = o.r, center = c)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = o.r * 0.22f,
                        center = c + Offset(-o.r * 0.25f, -o.r * 0.25f)
                    )
                }

                // Particles
                for (p in particles) {
                    drawCircle(
                        color = p.color.copy(alpha = (p.life.coerceIn(0f, 1f)) * p.color.alpha),
                        radius = p.r,
                        center = Offset(p.x, p.y)
                    )
                }

                // Player trail
                var idx = 0
                for (pos in playerTrail) {
                    val t = (1f - idx / 22f).coerceIn(0f, 1f)
                    val rr = playerR * (0.55f + 0.55f * t)
                    val a = (0.02f + 0.18f * t).coerceIn(0f, 0.22f)
                    drawCircle(color = Color(0xFF29B6F6).copy(alpha = a), radius = rr, center = pos)
                    idx++
                    if (idx >= 22) break
                }

                // Player glow + core
                val playerGlowR = playerR * (2.9f + 0.18f * pulse)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF64FFDA).copy(alpha = 0.22f),
                            Color(0xFF29B6F6).copy(alpha = 0.0f)
                        ),
                        center = player,
                        radius = playerGlowR
                    ),
                    radius = playerGlowR,
                    center = player
                )
                drawCircle(color = Color(0xFF29B6F6), radius = playerR, center = player)
                drawCircle(
                    color = Color.White.copy(alpha = 0.28f),
                    radius = playerR * 0.22f,
                    center = player + Offset(-playerR * 0.25f, -playerR * 0.25f)
                )
            }

            if (!running && !gameOver) {
                CenterCard {
                    Text("拖动小球，躲开下落的红球。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text("第 1 关坚持 30 秒即可过关。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { resetAll() }) { Text("开始") }
                }
            }

            if (transitioning) {
                CenterCard {
                    Text("第 2 关：地狱模式", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("落球速度极快，小心！", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (paused && running) {
                CenterCard {
                    Text("已暂停", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { paused = false }) { Text("继续") }
                        Button(onClick = {
                            running = false
                            paused = false
                            obstacles.clear()
                            particles.clear()
                            playerTrail.clear()
                        }) { Text("退出") }
                    }
                }
            }

            if (gameOver) {
                CenterCard {
                    Text(
                        if (won) "通关！" else "失败",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("总计：$score 秒 · 最高：$bestScore", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { resetAll() }) { Text("再来") }
                        Button(onClick = {
                            gameOver = false
                            running = false
                            obstacles.clear()
                            particles.clear()
                            playerTrail.clear()
                        }) { Text("返回") }
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterCard(content: @Composable ColumnScope.() -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content
            )
        }
    }
}

