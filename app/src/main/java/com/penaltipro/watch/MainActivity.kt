package com.penaltipro.watch

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.*
import kotlin.random.Random

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(PenaltyGameView(this))
    }
}

data class BootItem(
    val id: String,
    val name: String,
    val desc: String,
    val price: Int,
    val color1: Int,
    val color2: Int,
    val lace: Int,
    val powerMult: Float,
    val curlMult: Float,
    val coinMult: Float,
    val particle: String
)

data class BallItem(
    val id: String,
    val name: String,
    val desc: String,
    val price: Int,
    val baseColor: Int,
    val patchColor: Int,
    val isPaw: Boolean = false
)

data class DiffConfig(
    val key: String,
    val label: String,
    val react: Float,
    val reach: Float,
    val readChance: Float,
    val reward: Int,
    val color: Int
)

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    var decay: Float,
    var color: Int,
    var size: Float,
    var isHeart: Boolean = false
)

class PenaltyGameView(context: Context) : View(context) {

    private val prefs = context.getSharedPreferences("penalti_pro_watch_v1", Context.MODE_PRIVATE)
    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private var toneGen: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 85)
    } catch (_: Exception) {
        null
    }

    // Saved State
    private var coins = prefs.getInt("coins", 120)
    private var goals = prefs.getInt("goals", 0)
    private var streak = prefs.getInt("streak", 0)
    private var equippedBootId = prefs.getString("eq_boot", "classic") ?: "classic"
    private var equippedBallId = prefs.getString("eq_ball", "classic_ball") ?: "classic_ball"
    private val ownedBoots = (prefs.getStringSet("own_boots", setOf("classic")) ?: setOf("classic")).toMutableSet()
    private val ownedBalls = (prefs.getStringSet("own_balls", setOf("classic_ball")) ?: setOf("classic_ball")).toMutableSet()
    private var diffKey = prefs.getString("diff", "normal") ?: "normal"
    private var soundOn = prefs.getBoolean("sound", true)
    private var vibeOn = prefs.getBoolean("vibe", true)
    private var guideOn = prefs.getBoolean("guide", true)

    private val boots = listOf(
        BootItem("classic", "Klasik Deri", "Dengeli şut • Çim izi", 0, Color.WHITE, Color.parseColor("#1E293B"), Color.parseColor("#00F5A0"), 1.0f, 1.0f, 1.0f, "grass"),
        BootItem("neon", "Neon Şimşek", "+15% Hız • Elektrik izi", 90, Color.parseColor("#00D9F5"), Color.parseColor("#0F172A"), Color.parseColor("#FEF08A"), 1.15f, 1.05f, 1.0f, "spark"),
        BootItem("ice", "Buzul Falso", "+30% Falso • Buz izi", 160, Color.parseColor("#A5F3FC"), Color.parseColor("#0284C7"), Color.WHITE, 1.05f, 1.32f, 1.1f, "ice"),
        BootItem("fire", "Alev Yırtıcı", "+25% Güç • Ateş izi", 250, Color.parseColor("#FF4D00"), Color.parseColor("#1C0A00"), Color.parseColor("#FFBE0B"), 1.25f, 1.1f, 1.2f, "fire"),
        BootItem("gold", "Altın Kral", "2x Altın • Yıldız izi", 400, Color.parseColor("#FFD166"), Color.parseColor("#78350F"), Color.WHITE, 1.2f, 1.25f, 2.0f, "gold")
    )

    private val balls = listOf(
        BallItem("classic_ball", "Klasik Yıldız", "Standart maç topu", 0, Color.WHITE, Color.parseColor("#1E293B")),
        BallItem("cyber_ball", "Siber Neon", "AMOLED parlak yeşil", 80, Color.parseColor("#090D16"), Color.parseColor("#00F5A0")),
        BallItem("cute_paw", "Sevimli Pati", "Pati & kalp partikülleri!", 150, Color.parseColor("#FFE4E6"), Color.parseColor("#FB7185"), true),
        BallItem("lava_ball", "Magma Çekirdek", "Kızgın lav topu", 230, Color.parseColor("#290D05"), Color.parseColor("#FF6B00")),
        BallItem("champ_gold", "Şampiyon Altın", "Efsanevi altın top", 350, Color.parseColor("#FEF08A"), Color.parseColor("#D97706"))
    )

    private val diffs = listOf(
        DiffConfig("easy", "ÇAYLAK", 0.36f, 0.78f, 0.18f, 10, Color.parseColor("#4ADE80")),
        DiffConfig("normal", "ORTA", 0.54f, 0.92f, 0.36f, 15, Color.parseColor("#38BDF8")),
        DiffConfig("pro", "PRO", 0.74f, 1.04f, 0.55f, 25, Color.parseColor("#FBBF24")),
        DiffConfig("legend", "EFSANE", 0.92f, 1.15f, 0.74f, 40, Color.parseColor("#FB7185"))
    )

    // Logical 466x466 Watch Geometry
    private val W = 466f
    private val H = 466f
    private val CX = 233f
    private val CY = 233f
    private val goalL = 113f
    private val goalR = 353f
    private val goalT = 132f
    private val goalB = 236f
    private val spotX = 233f
    private val spotY = 368f

    // Game State
    private var state = "AIMING" // AIMING, CHARGING, SHOOTING, RESULT
    private var modal = "NONE"   // NONE, SHOP, SETTINGS
    private var shopTab = "BOOTS"
    private var shopScrollIndex = 0

    private var aimX = CX - 55f
    private var aimY = goalT + 38f
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var curl = 0f
    private var power = 0f
    private var powerDir = 1f

    private var ballX = spotX
    private var ballY = spotY
    private var ballR = 17f
    private var ballSpin = 0f
    private var shotT = 0f
    private var shotDur = 0.55f
    private var targetX = CX
    private var targetY = goalT + 45f
    private var curvePx = 0f
    private var rebVx = 0f
    private var rebVy = 0f
    private var hasRebound = false

    private var keeperX = CX
    private var keeperY = goalB - 6f
    private var keeperStartX = CX
    private var keeperTargetX = CX
    private var keeperTargetY = goalB - 6f
    private var keeperDiveDir = 0
    private var keeperDiveProg = 0f
    private var idlePhase = 0f

    private var netRipple = 0f
    private var netRipX = CX
    private var netRipY = goalT + 50f
    private var shakeMag = 0f
    private var bannerText = ""
    private var bannerSub = ""
    private var bannerColor = Color.parseColor("#00F5A0")
    private var bannerAlpha = 0f
    private var resultTimer = 0f

    private val particles = mutableListOf<Particle>()
    private val crowd = List(60) { i ->
        val a = PI.toFloat() + (i / 59f) * PI.toFloat()
        val d = 175f + (i % 3) * 14f
        val cols = intArrayOf(
            Color.parseColor("#38BDF8"),
            Color.parseColor("#F43F5E"),
            Color.parseColor("#FBBF24"),
            Color.parseColor("#A78bfa"),
            Color.parseColor("#34D399")
        )
        Triple(CX + cos(a) * d, CY + 12f + sin(a) * (d * 0.72f), cols[i % 5])
    }

    // Touch Hit Rects (in 466x466 logical space)
    private val btnShopRect = RectF(118f, 404f, 246f, 442f)
    private val btnSetRect = RectF(256f, 404f, 348f, 442f)
    private val btnCloseRect = RectF(153f, 402f, 313f, 438f)
    private val tabBootsRect = RectF(115f, 84f, 228f, 114f)
    private val tabBallsRect = RectF(238f, 84f, 351f, 114f)
    private val btnPrevRect = RectF(78f, 230f, 114f, 280f)
    private val btnNextRect = RectF(352f, 230f, 388f, 280f)
    private val cardActionRects = listOf(
        RectF(275f, 132f, 348f, 166f),
        RectF(275f, 198f, 348f, 232f),
        RectF(275f, 264f, 348f, 298f)
    )
    private val diffRects = listOf(
        RectF(96f, 128f, 162f, 162f),
        RectF(166f, 128f, 232f, 162f),
        RectF(236f, 128f, 302f, 162f),
        RectF(306f, 128f, 372f, 162f)
    )
    private val toggleSoundRect = RectF(96f, 182f, 370f, 224f)
    private val toggleVibeRect = RectF(96f, 234f, 370f, 276f)
    private val toggleGuideRect = RectF(96f, 286f, 370f, 328f)
    private val resetRect = RectF(135f, 342f, 331f, 378f)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastFrameNs = System.nanoTime()

    private fun currentBoot() = boots.find { it.id == equippedBootId } ?: boots[0]
    private fun currentBall() = balls.find { it.id == equippedBallId } ?: balls[0]
    private fun currentDiff() = diffs.find { it.key == diffKey } ?: diffs[1]

    private fun saveProgress() {
        prefs.edit()
            .putInt("coins", coins)
            .putInt("goals", goals)
            .putInt("streak", streak)
            .putString("eq_boot", equippedBootId)
            .putString("eq_ball", equippedBallId)
            .putStringSet("own_boots", ownedBoots)
            .putStringSet("own_balls", ownedBalls)
            .putString("diff", diffKey)
            .putBoolean("sound", soundOn)
            .putBoolean("vibe", vibeOn)
            .putBoolean("guide", guideOn)
            .apply()
    }

    private fun playTone(type: String) {
        if (!soundOn) return
        try {
            when (type) {
                "kick" -> toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
                "goal" -> toneGen?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 260)
                "post" -> toneGen?.startTone(ToneGenerator.TONE_PROP_NACK, 160)
                "save" -> toneGen?.startTone(ToneGenerator.TONE_CDMA_SOFT_ERROR_LITE, 180)
                "coin" -> toneGen?.startTone(ToneGenerator.TONE_PROP_ACK, 110)
            }
        } catch (_: Exception) {}
    }

    private fun buzz(ms: Long) {
        if (!vibeOn) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(ms)
            }
        } catch (_: Exception) {}
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val scale = min(width, height) / W
        val offX = (width - W * scale) / 2f
        val offY = (height - H * scale) / 2f
        val x = (event.x - offX) / scale
        val y = (event.y - offY) / scale

        if (modal != "NONE") {
            if (event.action == MotionEvent.ACTION_DOWN) handleModalTouch(x, y)
            return true
        }

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (btnShopRect.contains(x, y)) {
                    modal = "SHOP"
                    shopScrollIndex = 0
                    playTone("kick")
                    return true
                }
                if (btnSetRect.contains(x, y)) {
                    modal = "SETTINGS"
                    playTone("kick")
                    return true
                }
                if (state == "AIMING" && y < 395f) {
                    aimX = x.coerceIn(goalL - 32f, goalR + 32f)
                    aimY = y.coerceIn(goalT - 26f, goalB - 6f)
                    dragStartX = x
                    dragStartY = y
                    curl = 0f
                    power = 0.12f
                    powerDir = 1f
                    state = "CHARGING"
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (state == "CHARGING") {
                    val dx = x - dragStartX
                    curl = (dx / 72f).coerceIn(-1f, 1f) * currentBoot().curlMult
                    val dy = (y - dragStartY) * 0.06f
                    aimY = (aimY + dy).coerceIn(goalT - 24f, goalB - 6f)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (state == "CHARGING") executeShot()
            }
        }
        return true
    }

    private fun handleModalTouch(x: Float, y: Float) {
        if (btnCloseRect.contains(x, y)) {
            modal = "NONE"
            playTone("kick")
            return
        }
        if (modal == "SHOP") {
            if (tabBootsRect.contains(x, y)) {
                shopTab = "BOOTS"
                shopScrollIndex = 0
                playTone("kick")
                return
            }
            if (tabBallsRect.contains(x, y)) {
                shopTab = "BALLS"
                shopScrollIndex = 0
                playTone("kick")
                return
            }
            val total = if (shopTab == "BOOTS") boots.size else balls.size
            if (btnPrevRect.contains(x, y) && shopScrollIndex > 0) {
                shopScrollIndex--
                playTone("kick")
                return
            }
            if (btnNextRect.contains(x, y) && shopScrollIndex + 3 < total) {
                shopScrollIndex++
                playTone("kick")
                return
            }
            for (i in 0 until 3) {
                val idx = shopScrollIndex + i
                if (idx < total && cardActionRects[i].contains(x, y)) {
                    if (shopTab == "BOOTS") {
                        val b = boots[idx]
                        if (ownedBoots.contains(b.id)) {
                            equippedBootId = b.id
                            playTone("kick")
                        } else if (coins >= b.price) {
                            coins -= b.price
                            ownedBoots.add(b.id)
                            equippedBootId = b.id
                            playTone("coin")
                            buzz(35)
                        }
                    } else {
                        val bl = balls[idx]
                        if (ownedBalls.contains(bl.id)) {
                            equippedBallId = bl.id
                            playTone("kick")
                        } else if (coins >= bl.price) {
                            coins -= bl.price
                            ownedBalls.add(bl.id)
                            equippedBallId = bl.id
                            playTone("coin")
                            buzz(35)
                        }
                    }
                    saveProgress()
                    return
                }
            }
        } else if (modal == "SETTINGS") {
            diffs.forEachIndexed { idx, d ->
                if (diffRects[idx].contains(x, y)) {
                    diffKey = d.key
                    playTone("kick")
                    saveProgress()
                    return
                }
            }
            if (toggleSoundRect.contains(x, y)) {
                soundOn = !soundOn
                if (soundOn) playTone("coin")
                saveProgress()
                return
            }
            if (toggleVibeRect.contains(x, y)) {
                vibeOn = !vibeOn
                if (vibeOn) buzz(30)
                saveProgress()
                return
            }
            if (toggleGuideRect.contains(x, y)) {
                guideOn = !guideOn
                playTone("kick")
                saveProgress()
                return
            }
            if (resetRect.contains(x, y)) {
                coins = 120
                goals = 0
                streak = 0
                equippedBootId = "classic"
                equippedBallId = "classic_ball"
                ownedBoots.clear(); ownedBoots.add("classic")
                ownedBalls.clear(); ownedBalls.add("classic_ball")
                playTone("post")
                saveProgress()
            }
        }
    }

    private fun executeShot() {
        state = "SHOOTING"
        val boot = currentBoot()
        val diff = currentDiff()
        val overLift = if (power > 0.87f) (power - 0.87f) * 250f else 0f

        targetX = aimX
        targetY = aimY - overLift
        curvePx = curl * 58f
        shotT = 0f
        val speedMult = (0.78f + power * 0.55f) * boot.powerMult
        shotDur = max(0.32f, 0.65f / speedMult)
        hasRebound = false

        playTone("kick")
        buzz(25)
        spawnParticles(spotX, spotY + 6f, boot.particle, 16)

        val reads = Random.nextFloat() < diff.readChance
        keeperDiveDir = if (reads) {
            when {
                targetX < CX - 22f -> -1
                targetX > CX + 22f -> 1
                else -> 0
            }
        } else {
            listOf(-1, 0, 1).random()
        }
        keeperStartX = keeperX
        keeperDiveProg = 0f
        val maxDive = 86f * diff.reach
        when (keeperDiveDir) {
            -1 -> {
                keeperTargetX = max(goalL + 22f, CX - maxDive * (0.65f + Random.nextFloat() * 0.35f))
                keeperTargetY = if (targetY < goalT + 48f && reads) goalT + 38f else goalB - 18f
            }
            1 -> {
                keeperTargetX = min(goalR - 22f, CX + maxDive * (0.65f + Random.nextFloat() * 0.35f))
                keeperTargetY = if (targetY < goalT + 48f && reads) goalT + 38f else goalB - 18f
            }
            else -> {
                keeperTargetX = CX + (Random.nextFloat() - 0.5f) * 24f
                keeperTargetY = if (targetY < goalT + 52f && reads) goalT + 42f else goalB - 10f
            }
        }
    }

    private fun evaluateOutcome() {
        val boot = currentBoot()
        val diff = currentDiff()

        val hitLeft = abs(ballX - goalL) < 9f && ballY in (goalT - 5f)..(goalB + 4f)
        val hitRight = abs(ballX - goalR) < 9f && ballY in (goalT - 5f)..(goalB + 4f)
        val hitTop = abs(ballY - goalT) < 8f && ballX in (goalL - 5f)..(goalR + 5f)

        if (hitLeft || hitRight || hitTop) {
            playTone("post")
            buzz(60)
            shakeMag = 9f
            spawnParticles(ballX, ballY, "spark", 22)
            hasRebound = true
            rebVx = (if (ballX < CX) 1f else -1f) * 150f
            rebVy = 160f
            streak = 0
            saveProgress()
            showBanner("DİREKTEN DÖNDÜ!", "Çok yakındı!", Color.parseColor("#FFBE0B"))
            state = "RESULT"; resultTimer = 1.4f
            return
        }

        if (ballX <= goalL + 4f || ballX >= goalR - 4f || ballY <= goalT + 4f || ballY > goalB + 6f) {
            playTone("save")
            buzz(40)
            streak = 0
            saveProgress()
            showBanner(if (ballY <= goalT) "ÜSTTEN AUT!" else "AUT!", "Hedefi ortala", Color.parseColor("#94A3B8"))
            state = "RESULT"; resultTimer = 1.4f
            return
        }

        val gloveDist = hypot(ballX - keeperX, ballY - (keeperY - 16f))
        if (gloveDist < 26f * diff.reach) {
            playTone("save")
            buzz(55)
            shakeMag = 6f
            spawnParticles(ballX, ballY, "spark", 18)
            hasRebound = true
            rebVx = (if (keeperDiveDir != 0) keeperDiveDir.toFloat() else 1f) * 165f
            rebVy = 135f
            streak = 0
            saveProgress()
            showBanner("KALECİ KURTARDI!", "Köşeyi okudu!", Color.parseColor("#FF3B5C"))
            state = "RESULT"; resultTimer = 1.4f
            return
        }

        // GOOOOL!
        playTone("goal")
        buzz(90)
        shakeMag = 8f
        netRipple = 1f; netRipX = ballX; netRipY = ballY

        val isTopCorner = ballY < goalT + 32f && (ballX < goalL + 46f || ballX > goalR - 46f)
        val baseGold = diff.reward + (if (isTopCorner) 10 else 0) + min(streak * 2, 20)
        val earned = (baseGold * boot.coinMult).roundToInt()

        goals++
        streak++
        coins += earned
        saveProgress()

        spawnParticles(ballX, ballY, "confetti", 34)
        spawnParticles(ballX, ballY, boot.particle, 18)
        showBanner(if (isTopCorner) "DOKSANA GOOOL!" else "GOOOOL!", "+$earned Altın", Color.parseColor("#00F5A0"))
        state = "RESULT"; resultTimer = 1.4f
    }

    private fun showBanner(t: String, s: String, c: Int) {
        bannerText = t; bannerSub = s; bannerColor = c; bannerAlpha = 1f
    }

    private fun spawnParticles(x: Float, y: Float, type: String, count: Int) {
        repeat(count) { i ->
            val a = Random.nextFloat() * PI.toFloat() * 2f
            val sp = 35f + Random.nextFloat() * 140f
            val col = when (type) {
                "grass" -> if (i % 2 == 0) Color.parseColor("#22C55E") else Color.parseColor("#86EFAC")
                "spark" -> if (i % 2 == 0) Color.parseColor("#00D9F5") else Color.parseColor("#FEF08A")
                "fire" -> if (i % 2 == 0) Color.parseColor("#FF4D00") else Color.parseColor("#FFBE0B")
                "ice" -> if (i % 2 == 0) Color.parseColor("#A5F3FC") else Color.WHITE
                "gold" -> Color.parseColor("#FFD166")
                "heart" -> Color.parseColor("#FB7185")
                else -> intArrayOf(
                    Color.parseColor("#00F5A0"),
                    Color.parseColor("#00D9F5"),
                    Color.parseColor("#FFBE0B"),
                    Color.parseColor("#FF3B5C")
                )[i % 4]
            }
            particles.add(
                Particle(
                    x, y, cos(a) * sp, sin(a) * sp,
                    1f, 1.2f + Random.nextFloat() * 0.8f, col,
                    if (type == "heart") 5f else 3.5f,
                    type == "heart"
                )
            )
        }
    }

    private fun update(dt: Float) {
        idlePhase += dt * 5.2f

        if (state == "CHARGING") {
            power += powerDir * dt * 1.35f
            if (power >= 1f) { power = 1f; powerDir = -1f }
            if (power <= 0.1f) { power = 0.1f; powerDir = 1f }
        } else if (state == "SHOOTING") {
            shotT += dt / shotDur
            val t = min(1f, shotT)
            val ctrlX = (spotX + targetX) / 2f - curvePx * 1.65f
            val ctrlY = (spotY + targetY) / 2f - 28f
            val inv = 1f - t
            ballX = inv * inv * spotX + 2f * inv * t * ctrlX + t * t * targetX
            ballY = inv * inv * spotY + 2f * inv * t * ctrlY + t * t * targetY
            ballR = 17f - t * 8.2f
            ballSpin += (12f + abs(curl) * 18f) * dt

            if (Random.nextFloat() < 0.85f) {
                val pType = if (currentBall().isPaw) "heart" else currentBoot().particle
                spawnParticles(ballX, ballY, pType, 1)
            }

            val diff = currentDiff()
            keeperDiveProg = min(1f, t * (0.85f + diff.react * 0.45f))
            val ease = 1f - (1f - keeperDiveProg).pow(3)
            keeperX = keeperStartX + (keeperTargetX - keeperStartX) * ease
            keeperY = (goalB - 6f) + (keeperTargetY - (goalB - 6f)) * ease

            if (t >= 1f) evaluateOutcome()
        } else if (state == "RESULT") {
            resultTimer -= dt
            if (hasRebound) {
                ballX += rebVx * dt
                ballY += rebVy * dt
                rebVy += 260f * dt
            }
            if (resultTimer <= 0f) {
                state = "AIMING"
                ballX = spotX; ballY = spotY; ballR = 17f; ballSpin = 0f; hasRebound = false
                keeperX = CX; keeperY = goalB - 6f; keeperDiveDir = 0; keeperDiveProg = 0f
                curl = 0f; power = 0f
            }
        }

        if (netRipple > 0f) netRipple = max(0f, netRipple - dt * 2.2f)
        if (shakeMag > 0f) shakeMag = max(0f, shakeMag - dt * 28f)
        if (bannerAlpha > 0f && state != "RESULT") bannerAlpha = max(0f, bannerAlpha - dt * 2.5f)

        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 85f * dt
            p.life -= p.decay * dt
            if (p.life <= 0f) it.remove()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = min(0.05f, (now - lastFrameNs) / 1_000_000_000f)
        lastFrameNs = now
        update(dt)

        canvas.drawColor(Color.BLACK)
        val scale = min(width, height) / W
        val offX = (width - W * scale) / 2f
        val offY = (height - H * scale) / 2f

        canvas.save()
        canvas.translate(offX, offY)
        canvas.scale(scale, scale)

        // Clip to 47mm Round Watch Bezel
        val clipPath = Path().apply { addCircle(CX, CY, 231f, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        if (shakeMag > 0f) {
            canvas.translate((Random.nextFloat() - 0.5f) * shakeMag, (Random.nextFloat() - 0.5f) * shakeMag)
        }

        drawStadium(canvas)
        drawGoal(canvas)
        drawKeeper(canvas)
        drawAimAndGuide(canvas)
        drawBallAndBoot(canvas)
        drawParticlesAndBanner(canvas)
        drawHUD(canvas)

        if (modal == "SHOP") drawShopModal(canvas)
        else if (modal == "SETTINGS") drawSettingsModal(canvas)

        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawStadium(c: Canvas) {
        paint.shader = RadialGradient(CX, 95f, 250f, Color.parseColor("#13284C"), Color.parseColor("#040811"), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, paint)
        paint.shader = null

        // Crowd
        val jump = if (state == "RESULT" && bannerColor == Color.parseColor("#00F5A0")) 5f else 1.2f
        crowd.forEachIndexed { i, (fx, fy, col) ->
            paint.color = col
            paint.alpha = 185
            c.drawCircle(fx, fy + sin(idlePhase * 1.4f + i) * jump, 2.4f, paint)
        }
        paint.alpha = 255

        // Pitch
        val top = goalB - 4f
        paint.shader = LinearGradient(0f, top, 0f, H, Color.parseColor("#0F5132"), Color.parseColor("#0B3D24"), Shader.TileMode.CLAMP)
        c.drawRect(0f, top, W, H, paint)
        paint.shader = null

        paint.color = Color.argb(12, 255, 255, 255)
        for (i in 0..5 step 2) c.drawRect(0f, top + i * 40f, W, top + (i + 1) * 40f, paint)

        // Box lines
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = Color.argb(140, 255, 255, 255)
        c.drawLine(45f, top + 2f, W - 45f, top + 2f, paint)
        val boxPath = Path().apply {
            moveTo(76f, top + 2f); lineTo(28f, 355f); lineTo(W - 28f, 355f); lineTo(W - 76f, top + 2f)
        }
        c.drawPath(boxPath, paint)
        paint.style = Paint.Style.FILL

        // Penalty spot
        paint.color = Color.argb(215, 255, 255, 255)
        c.drawOval(spotX - 9f, spotY + 4f, spotX + 9f, spotY + 12f, paint)
    }

    private fun drawGoal(c: Canvas) {
        paint.color = Color.argb(95, 0, 0, 0)
        c.drawRect(goalL, goalT, goalR, goalB, paint)

        // Net
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f
        paint.color = Color.argb(75, 226, 232, 240)
        val gw = goalR - goalL
        val gh = goalB - goalT
        for (col in 0..14) {
            val nx = goalL + (gw / 14f) * col
            c.drawLine(nx, goalT, nx, goalB, paint)
        }
        for (row in 0..7) {
            val ny = goalT + (gh / 7f) * row
            c.drawLine(goalL, ny, goalR, ny, paint)
        }

        // Posts
        paint.strokeWidth = 7f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.WHITE
        val goalPath = Path().apply {
            moveTo(goalL, goalB); lineTo(goalL, goalT); lineTo(goalR, goalT); lineTo(goalR, goalB)
        }
        c.drawPath(goalPath, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawKeeper(c: Canvas) {
        c.save()
        val bounce = if (keeperDiveDir == 0) abs(sin(idlePhase)) * 3.5f else 0f
        val ky = keeperY - bounce

        paint.color = Color.argb(105, 0, 0, 0)
        c.drawOval(keeperX - 18f, goalB - 7f, keeperX + 18f, goalB + 3f, paint)

        c.translate(keeperX, ky - 22f)
        c.rotate(keeperDiveDir * keeperDiveProg * 68f)

        // Legs
        paint.strokeWidth = 5f
        paint.color = Color.parseColor("#0F172A")
        c.drawLine(-5f, 8f, -7f, 21f, paint)
        c.drawLine(5f, 8f, 7f, 21f, paint)

        // Jersey
        val jCol = currentDiff().color
        paint.color = jCol
        c.drawRoundRect(-10f, -10f, 10f, 10f, 5f, 5f, paint)

        // Head
        paint.color = Color.parseColor("#FDE68A")
        c.drawCircle(0f, -16f, 6.5f, paint)

        // Arms & Neon Gloves
        val spread = if (keeperDiveDir != 0) 22f else 16f + sin(idlePhase) * 2f
        val armY = if (keeperDiveDir != 0) -14f else -4f
        paint.strokeWidth = 4.5f
        paint.color = jCol
        c.drawLine(-9f, -6f, -spread, armY, paint)
        c.drawLine(9f, -6f, spread, armY, paint)

        paint.color = Color.parseColor("#00F5A0")
        c.drawCircle(-spread, armY, 5.2f, paint)
        c.drawCircle(spread, armY, 5.2f, paint)
        c.restore()
    }

    private fun drawAimAndGuide(c: Canvas) {
        if (state != "AIMING" && state != "CHARGING") return

        if (guideOn) {
            val ctrlX = (spotX + aimX) / 2f - (curl * 58f) * 1.65f
            val ctrlY = (spotY + aimY) / 2f - 28f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.4f
            paint.color = if (state == "CHARGING") Color.parseColor("#FFBE0B") else Color.argb(150, 0, 245, 160)
            paint.pathEffect = DashPathEffect(floatArrayOf(5f, 7f), 0f)
            val path = Path().apply { moveTo(spotX, spotY); quadTo(ctrlX, ctrlY, aimX, aimY) }
            c.drawPath(path, paint)
            paint.pathEffect = null
            paint.style = Paint.Style.FILL
        }

        val ringCol = when {
            state != "CHARGING" -> Color.parseColor("#00F5A0")
            power > 0.87f -> Color.parseColor("#FF3B5C")
            power > 0.6f -> Color.parseColor("#FFBE0B")
            else -> Color.parseColor("#00F5A0")
        }
        val rad = (if (state == "CHARGING") 16f - power * 5f else 14f) * (1f + sin(idlePhase * 1.8f) * 0.12f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.6f
        paint.color = ringCol
        c.drawCircle(aimX, aimY, rad, paint)
        paint.style = Paint.Style.FILL
        c.drawCircle(aimX, aimY, 3f, paint)

        if (state == "CHARGING") {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            paint.color = Color.argb(45, 255, 255, 255)
            c.drawArc(spotX - 29f, spotY - 29f, spotX + 29f, spotY + 29f, 144f, 252f, false, paint)
            paint.color = ringCol
            c.drawArc(spotX - 29f, spotY - 29f, spotX + 29f, spotY + 29f, 144f, 252f * power, false, paint)
            paint.style = Paint.Style.FILL
        }
    }

    private fun drawBallAndBoot(c: Canvas) {
        val skin = currentBall()
        val boot = currentBoot()

        paint.color = Color.argb(110, 0, 0, 0)
        c.drawOval(ballX - ballR * 0.85f, ballY + ballR * 0.55f, ballX + ballR * 0.85f, ballY + ballR * 1.15f, paint)

        c.save()
        c.translate(ballX, ballY)
        c.rotate(ballSpin * 57.3f)
        paint.color = skin.baseColor
        c.drawCircle(0f, 0f, ballR, paint)

        paint.color = skin.patchColor
        if (skin.isPaw) {
            c.drawCircle(0f, 2f, ballR * 0.32f, paint)
            val s = ballR / 17f
            c.drawCircle(-5f * s, -4f * s, ballR * 0.14f, paint)
            c.drawCircle(0f, -6f * s, ballR * 0.14f, paint)
            c.drawCircle(5f * s, -4f * s, ballR * 0.14f, paint)
        } else {
            for (i in 0..4) {
                val a = (i / 5f) * PI.toFloat() * 2f
                c.drawCircle(cos(a) * ballR * 0.52f, sin(a) * ballR * 0.52f, ballR * 0.24f, paint)
            }
        }
        c.restore()

        if (state == "AIMING" || state == "CHARGING") {
            val pull = if (state == "CHARGING") power * 15f else 0f
            c.save()
            c.translate(spotX - 28f - pull * 0.5f, spotY + 10f + pull)
            c.rotate(-20f - power * 18f)
            paint.color = boot.color1
            c.drawRoundRect(-14f, -7f, 14f, 6f, 6f, 6f, paint)
            paint.color = boot.color2
            c.drawRect(-13f, 4f, 12f, 7f, paint)
            paint.strokeWidth = 2.2f
            paint.color = boot.lace
            c.drawLine(-2f, -6f, 6f, -2f, paint)
            c.restore()
        }
    }

    private fun drawParticlesAndBanner(c: Canvas) {
        particles.forEach { p ->
            paint.color = p.color
            paint.alpha = (p.life.coerceIn(0f, 1f) * 255).toInt()
            if (p.isHeart) {
                c.drawCircle(p.x - 2f, p.y, p.size * 0.55f, paint)
                c.drawCircle(p.x + 2f, p.y, p.size * 0.55f, paint)
            } else {
                c.drawCircle(p.x, p.y, p.size * 0.6f, paint)
            }
        }
        paint.alpha = 255

        if (bannerAlpha > 0.02f) {
            paint.color = Color.argb(225, 6, 12, 22)
            c.drawRoundRect(CX - 115f, CY - 42f, CX + 115f, CY + 6f, 24f, 24f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.2f
            paint.color = bannerColor
            c.drawRoundRect(CX - 115f, CY - 42f, CX + 115f, CY + 6f, 24f, 24f, paint)
            paint.style = Paint.Style.FILL

            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 16f
            paint.typeface = Typeface.DEFAULT_BOLD
            c.drawText(bannerText, CX, CY - 20f, paint)

            paint.color = Color.parseColor("#E2E8F0")
            paint.textSize = 11.5f
            c.drawText(bannerSub, CX, CY - 3f, paint)
        }
    }

    private fun drawHUD(c: Canvas) {
        // Top pills
        paint.color = Color.argb(210, 8, 13, 22)
        c.drawRoundRect(128f, 24f, 222f, 52f, 14f, 14f, paint)
        c.drawRoundRect(230f, 24f, 338f, 52f, 14f, 14f, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 12.5f
        paint.color = Color.parseColor("#FFD166")
        c.drawText("Altın: $coins", 175f, 43f, paint)

        paint.color = Color.parseColor("#00F5A0")
        c.drawText("Gol: $goals (S:$streak)", 284f, 43f, paint)

        val d = currentDiff()
        paint.textSize = 10.5f
        paint.color = d.color
        c.drawText("ZORLUK: ${d.label}", CX, 68f, paint)

        if (state == "AIMING" || state == "CHARGING") {
            paint.color = Color.argb(195, 5, 10, 18)
            c.drawRoundRect(108f, 372f, 358f, 396f, 12f, 12f, paint)
            paint.color = Color.parseColor("#E2E8F0")
            paint.textSize = 11f
            val tip = if (state == "CHARGING") "Güç doluyor! Bırakınca vurur" else "Kaleye dokun & basılı tutup şut çek!"
            c.drawText(tip, CX, 388f, paint)
        }

        // Bottom Buttons
        paint.color = Color.parseColor("#141E30")
        c.drawRoundRect(btnShopRect, 19f, 19f, paint)
        c.drawRoundRect(btnSetRect, 19f, 19f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f
        paint.color = Color.parseColor("#FFD166")
        c.drawRoundRect(btnShopRect, 19f, 19f, paint)
        paint.color = Color.parseColor("#38BDF8")
        c.drawRoundRect(btnSetRect, 19f, 19f, paint)
        paint.style = Paint.Style.FILL

        paint.textSize = 12.5f
        paint.color = Color.parseColor("#FFD166")
        c.drawText("Mağaza", btnShopRect.centerX(), btnShopRect.centerY() + 4.5f, paint)
        paint.color = Color.parseColor("#7DD3FC")
        c.drawText("Ayarlar", btnSetRect.centerX(), btnSetRect.centerY() + 4.5f, paint)
    }

    private fun drawShopModal(c: Canvas) {
        paint.color = Color.argb(248, 7, 11, 20)
        c.drawCircle(CX, CY, 231f, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 15f
        paint.color = Color.parseColor("#00F5A0")
        c.drawText("MAĞAZA  (Altın: $coins)", CX, 66f, paint)

        // Tabs
        paint.color = if (shopTab == "BOOTS") Color.parseColor("#00F5A0") else Color.parseColor("#1E293B")
        c.drawRoundRect(tabBootsRect, 15f, 15f, paint)
        paint.color = if (shopTab == "BALLS") Color.parseColor("#00F5A0") else Color.parseColor("#1E293B")
        c.drawRoundRect(tabBallsRect, 15f, 15f, paint)

        paint.textSize = 11.5f
        paint.color = if (shopTab == "BOOTS") Color.BLACK else Color.WHITE
        c.drawText("Kramponlar", tabBootsRect.centerX(), tabBootsRect.centerY() + 4f, paint)
        paint.color = if (shopTab == "BALLS") Color.BLACK else Color.WHITE
        c.drawText("Toplar", tabBallsRect.centerX(), tabBallsRect.centerY() + 4f, paint)

        val total = if (shopTab == "BOOTS") boots.size else balls.size
        for (i in 0 until 3) {
            val idx = shopScrollIndex + i
            if (idx >= total) break
            val top = 124f + i * 66f
            val bot = top + 56f

            val name: String
            val desc: String
            val price: Int
            val isOwned: Boolean
            val isEq: Boolean
            val iconCol: Int

            if (shopTab == "BOOTS") {
                val b = boots[idx]
                name = b.name; desc = b.desc; price = b.price
                isOwned = ownedBoots.contains(b.id); isEq = equippedBootId == b.id
                iconCol = b.color1
            } else {
                val bl = balls[idx]
                name = bl.name; desc = bl.desc; price = bl.price
                isOwned = ownedBalls.contains(bl.id); isEq = equippedBallId == bl.id
                iconCol = bl.patchColor
            }

            paint.color = if (isEq) Color.argb(40, 0, 245, 160) else Color.argb(18, 255, 255, 255)
            c.drawRoundRect(114f, top, 354f, bot, 14f, 14f, paint)
            if (isEq) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.6f
                paint.color = Color.parseColor("#00F5A0")
                c.drawRoundRect(114f, top, 354f, bot, 14f, 14f, paint)
                paint.style = Paint.Style.FILL
            }

            paint.color = iconCol
            c.drawCircle(134f, (top + bot) / 2f, 11f, paint)

            paint.textAlign = Paint.Align.LEFT
            paint.color = Color.WHITE
            paint.textSize = 12f
            c.drawText(name, 152f, top + 23f, paint)
            paint.color = Color.parseColor("#94A3B8")
            paint.textSize = 9.5f
            c.drawText(desc, 152f, top + 39f, paint)

            val btnR = cardActionRects[i]
            paint.color = when {
                isEq -> Color.parseColor("#00F5A0")
                isOwned -> Color.parseColor("#0284C7")
                coins >= price -> Color.parseColor("#FFBE0B")
                else -> Color.parseColor("#334155")
            }
            c.drawRoundRect(btnR, 14f, 14f, paint)
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 10.5f
            paint.color = if (isEq || (!isOwned && coins >= price)) Color.BLACK else Color.WHITE
            val label = when {
                isEq -> "Seçili"
                isOwned -> "Kuşan"
                else -> "$price Altın"
            }
            c.drawText(label, btnR.centerX(), btnR.centerY() + 4f, paint)
        }

        // Page arrows
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 18f
        paint.color = if (shopScrollIndex > 0) Color.parseColor("#00F5A0") else Color.DKGRAY
        c.drawText("<", btnPrevRect.centerX(), btnPrevRect.centerY() + 6f, paint)
        paint.color = if (shopScrollIndex + 3 < total) Color.parseColor("#00F5A0") else Color.DKGRAY
        c.drawText(">", btnNextRect.centerX(), btnNextRect.centerY() + 6f, paint)

        drawCloseButton(c)
    }

    private fun drawSettingsModal(c: Canvas) {
        paint.color = Color.argb(248, 7, 11, 20)
        c.drawCircle(CX, CY, 231f, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 15f
        paint.color = Color.parseColor("#00D9F5")
        c.drawText("OYUN AYARLARI", CX, 68f, paint)

        paint.textSize = 11.5f
        paint.color = Color.WHITE
        c.drawText("Kaleci Zorluğu (+${currentDiff().reward} Altın/Gol)", CX, 114f, paint)

        diffs.forEachIndexed { i, d ->
            val r = diffRects[i]
            val active = d.key == diffKey
            paint.color = if (active) d.color else Color.parseColor("#1E293B")
            c.drawRoundRect(r, 10f, 10f, paint)
            paint.textSize = 10f
            paint.color = if (active) Color.BLACK else Color.WHITE
            c.drawText(d.label, r.centerX(), r.centerY() + 4f, paint)
        }

        drawToggleRow(c, toggleSoundRect, "Ses Efektleri", soundOn)
        drawToggleRow(c, toggleVibeRect, "Titreşim (Haptik)", vibeOn)
        drawToggleRow(c, toggleGuideRect, "Falso Yörünge Çizgisi", guideOn)

        paint.color = Color.argb(55, 255, 59, 92)
        c.drawRoundRect(resetRect, 14f, 14f, paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 11f
        paint.color = Color.parseColor("#FDA4AF")
        c.drawText("İlerlemeyi Sıfırla", resetRect.centerX(), resetRect.centerY() + 4f, paint)

        drawCloseButton(c)
    }

    private fun drawToggleRow(c: Canvas, r: RectF, title: String, on: Boolean) {
        paint.color = Color.argb(18, 255, 255, 255)
        c.drawRoundRect(r, 12f, 12f, paint)
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 12f
        paint.color = Color.WHITE
        c.drawText(title, r.left + 14f, r.centerY() + 4f, paint)

        paint.color = if (on) Color.parseColor("#00F5A0") else Color.parseColor("#475569")
        c.drawRoundRect(r.right - 56f, r.centerY() - 10f, r.right - 14f, r.centerY() + 10f, 10f, 10f, paint)
        paint.color = Color.WHITE
        val cxKnob = if (on) r.right - 24f else r.right - 46f
        c.drawCircle(cxKnob, r.centerY(), 7.5f, paint)
    }

    private fun drawCloseButton(c: Canvas) {
        paint.color = Color.argb(65, 255, 59, 92)
        c.drawRoundRect(btnCloseRect, 18f, 18f, paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 12f
        paint.color = Color.parseColor("#FDA4AF")
        c.drawText("Sahaya Dön", btnCloseRect.centerX(), btnCloseRect.centerY() + 4f, paint)
    }
}
