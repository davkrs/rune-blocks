package com.runestudio.runeblocks

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import com.runestudio.runeblocks.core.BoardModel
import com.runestudio.runeblocks.core.GameSession
import com.runestudio.runeblocks.core.PieceDefinition
import com.runestudio.runeblocks.core.PieceLibrary
import com.runestudio.runeblocks.services.AdsService
import com.runestudio.runeblocks.services.RetroSoundEngine
import com.runestudio.runeblocks.services.RuStoreService
import com.runestudio.runeblocks.services.SaveData
import com.runestudio.runeblocks.services.SaveService
import com.runestudio.runeblocks.services.VibrationService
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

class GameView(
    context: Context,
    private val saveService: SaveService,
    private val adsService: AdsService,
    private val ruStoreService: RuStoreService,
    private val sound: RetroSoundEngine,
    private val vibration: VibrationService
) : View(context) {

    private val session = GameSession()
    private val saveData: SaveData = saveService.load()

    // Safe Area отступы (вырезы экрана и системные панели)
    private var safeTop = 0f
    private var safeBottom = 0f
    private var safeLeft = 0f
    private var safeRight = 0f

    // Геометрия поля и трея
    private var cellSize = 90f
    private var boardLeft = 0f
    private var boardTop = 0f
    private var boardSizePx = 0f
    private var trayCenterY = 0f
    private val trayCentersX = FloatArray(3)
    private val trayScale = 0.50f

    // Состояние перетаскивания
    private var draggingSlot = -1
    private var dragCenterX = 0f
    private var dragCenterY = 0f
    private val previewRows = ArrayList<Int>()
    private val previewCols = ArrayList<Int>()

    // UI состояния и кнопки
    private var isPaused = false
    private var showGameOver = false
    private var lastWasNewRecord = false
    private var gamesCompleted = 0

    private val pauseBtnRect = RectF()
    private val pauseResumeRect = RectF()
    private val pauseSoundRect = RectF()
    private val pauseVibroRect = RectF()
    private val pauseRestartRect = RectF()
    private val goSecondChanceRect = RectF()
    private val goRestartRect = RectF()

    // Эффекты (частицы и всплывающие очки)
    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        var color: Int,
        var life: Float,
        val maxLife: Float
    )

    private data class FloatingText(
        var x: Float,
        var y: Float,
        val text: String,
        val color: Int,
        var life: Float,
        val maxLife: Float
    )

    private val particles = ArrayList<Particle>()
    private val floatingTexts = ArrayList<FloatingText>()
    private var lastFrameNanos = 0L

    // Кисти (предсозданные, 0 аллокаций в onDraw)
    private val paint = Paint().apply { isAntiAlias = false }
    private val textPaint = Paint().apply {
        isAntiAlias = true
        typeface = Typeface.MONOSPACE
        isFakeBoldText = true
    }
    private val tmpRect = RectF()

    init {
        sound.enabled = saveData.soundEnabled
        vibration.enabled = saveData.vibrationEnabled
        session.startOrRestore(saveData)
        showGameOver = session.isGameOver

        setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sys = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                safeTop = sys.top.toFloat()
                safeBottom = sys.bottom.toFloat()
                safeLeft = sys.left.toFloat()
                safeRight = sys.right.toFloat()
            } else {
                @Suppress("DEPRECATION")
                run {
                    safeTop = insets.systemWindowInsetTop.toFloat()
                    safeBottom = insets.systemWindowInsetBottom.toFloat()
                    safeLeft = insets.systemWindowInsetLeft.toFloat()
                    safeRight = insets.systemWindowInsetRight.toFloat()
                }
            }
            recalcLayout(width, height)
            invalidate()
            insets
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recalcLayout(w, h)
    }

    private fun recalcLayout(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return

        val availW = w - safeLeft - safeRight
        val availH = h - safeTop - safeBottom
        val topHudH = availH * 0.16f
        val bottomTrayH = availH * 0.24f
        val boardAreaH = availH - topHudH - bottomTrayH

        val maxBoardW = availW * 0.90f
        val maxBoardH = boardAreaH * 0.94f
        boardSizePx = min(maxBoardW, maxBoardH)
        cellSize = boardSizePx / BoardModel.SIZE

        boardLeft = safeLeft + (availW - boardSizePx) * 0.5f
        boardTop = safeTop + topHudH + (boardAreaH - boardSizePx) * 0.5f

        trayCenterY = boardTop + boardSizePx + bottomTrayH * 0.52f
        val slotW = availW / 3f
        for (i in 0 until 3) {
            trayCentersX[i] = safeLeft + slotW * (i + 0.5f)
        }

        val btnSize = min(availW * 0.12f, 128f)
        val pad = availW * 0.045f
        pauseBtnRect.set(
            safeLeft + availW - pad - btnSize,
            safeTop + pad,
            safeLeft + availW - pad,
            safeTop + pad + btnSize
        )
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1_000_000_000f).coerceAtMost(0.05f)
        lastFrameNanos = now

        updateEffects(dt)

        // Фон
        canvas.drawColor(Color.rgb(23, 26, 41))

        drawHud(canvas)
        drawBoard(canvas)
        drawPreview(canvas)
        drawTray(canvas)
        drawDraggedPiece(canvas)
        drawParticles(canvas)
        drawFloatingTexts(canvas)

        if (isPaused) {
            drawPauseOverlay(canvas)
        } else if (showGameOver) {
            drawGameOverOverlay(canvas)
        }

        if (particles.isNotEmpty() || floatingTexts.isNotEmpty() || draggingSlot != -1) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawHud(canvas: Canvas) {
        val availW = width - safeLeft - safeRight
        val pad = availW * 0.045f

        // Рекорд слева
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.rgb(255, 205, 117)
        textPaint.textSize = (cellSize * 0.34f).coerceAtLeast(28f)
        canvas.drawText("РЕКОРД: ${session.bestScore}", safeLeft + pad, safeTop + pad + textPaint.textSize, textPaint)

        // Текущий счёт по центру
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE
        textPaint.textSize = (cellSize * 0.78f).coerceAtLeast(56f)
        val centerX = safeLeft + availW * 0.5f
        val scoreY = safeTop + pad + textPaint.textSize * 1.45f
        canvas.drawText(session.score.toString(), centerX, scoreY, textPaint)

        // Комбо
        if (session.comboStreak >= 2) {
            textPaint.color = Color.rgb(89, 235, 166)
            textPaint.textSize = (cellSize * 0.34f).coerceAtLeast(26f)
            canvas.drawText("КОМБО x${session.comboStreak}!", centerX, scoreY + textPaint.textSize * 1.25f, textPaint)
        }

        // Кнопка паузы
        drawPixelButton(canvas, pauseBtnRect, "||", Color.rgb(48, 56, 86), (pauseBtnRect.height() * 0.42f))
    }

    private fun drawBoard(canvas: Canvas) {
        val framePad = cellSize * 0.16f
        paint.color = Color.rgb(15, 17, 28)
        canvas.drawRect(
            boardLeft - framePad,
            boardTop - framePad,
            boardLeft + boardSizePx + framePad,
            boardTop + boardSizePx + framePad,
            paint
        )

        val gap = (cellSize * 0.06f).coerceAtLeast(2f)
        for (x in 0 until BoardModel.SIZE) {
            for (y in 0 until BoardModel.SIZE) {
                val left = boardLeft + x * cellSize
                val top = boardTop + y * cellSize
                val value = session.board.getCell(x, y)
                if (value == 0) {
                    paint.color = PieceLibrary.getColor(0)
                    canvas.drawRect(left + gap, top + gap, left + cellSize - gap, top + cellSize - gap, paint)
                } else {
                    drawPixelBlock(canvas, left, top, cellSize, PieceLibrary.getColor(value), 255)
                }
            }
        }
    }

    private fun drawPreview(canvas: Canvas) {
        if (draggingSlot == -1) return
        val slot = session.tray[draggingSlot]
        if (slot.isPlaced) return

        val piece = PieceLibrary.getById(slot.pieceId)
        val (ox, oy) = screenToGridOrigin(dragCenterX, dragCenterY, piece)
        if (!session.board.canPlace(piece, ox, oy)) return

        val color = PieceLibrary.getColor(slot.colorIndex)
        for (c in piece.cells) {
            val left = boardLeft + (ox + c.x) * cellSize
            val top = boardTop + (oy + c.y) * cellSize
            drawPixelBlock(canvas, left, top, cellSize, color, 115)
        }

        // Подсветка линий, которые сгорят
        session.board.previewClears(piece, ox, oy, previewRows, previewCols)
        if (previewRows.isNotEmpty() || previewCols.isNotEmpty()) {
            paint.color = Color.argb(95, 255, 240, 150)
            for (row in previewRows) {
                val top = boardTop + row * cellSize
                canvas.drawRect(boardLeft, top, boardLeft + boardSizePx, top + cellSize, paint)
            }
            for (col in previewCols) {
                val left = boardLeft + col * cellSize
                canvas.drawRect(left, boardTop, left + cellSize, boardTop + boardSizePx, paint)
            }
        }
    }

    private fun drawTray(canvas: Canvas) {
        val miniCell = cellSize * trayScale
        for (i in 0 until 3) {
            val slot = session.tray[i]
            if (slot.isPlaced || i == draggingSlot) continue
            val piece = PieceLibrary.getById(slot.pieceId)
            val color = PieceLibrary.getColor(slot.colorIndex)
            drawPieceCentered(canvas, piece, trayCentersX[i], trayCenterY, miniCell, color, 255)
        }
    }

    private fun drawDraggedPiece(canvas: Canvas) {
        if (draggingSlot == -1) return
        val slot = session.tray[draggingSlot]
        if (slot.isPlaced) return
        val piece = PieceLibrary.getById(slot.pieceId)
        val color = PieceLibrary.getColor(slot.colorIndex)
        drawPieceCentered(canvas, piece, dragCenterX, dragCenterY, cellSize, color, 240)
    }

    private fun drawPieceCentered(
        canvas: Canvas,
        piece: PieceDefinition,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
        alpha: Int
    ) {
        val startX = cx - piece.width * size * 0.5f
        val startY = cy - piece.height * size * 0.5f
        for (c in piece.cells) {
            drawPixelBlock(canvas, startX + c.x * size, startY + c.y * size, size, color, alpha)
        }
    }

    private fun drawPixelBlock(canvas: Canvas, left: Float, top: Float, size: Float, baseColor: Int, alpha: Int) {
        val px = (size / 16f).coerceAtLeast(1f)
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)

        // Тёмная пиксельная рамка
        paint.color = Color.argb(alpha, 20, 22, 34)
        canvas.drawRect(left, top, left + size, top + size, paint)

        // Основное тело
        paint.color = Color.argb(alpha, r, g, b)
        canvas.drawRect(left + px, top + px, left + size - px, top + size - px, paint)

        // Верхний и левый блик
        paint.color = Color.argb(alpha, (r + 55).coerceAtMost(255), (g + 55).coerceAtMost(255), (b + 55).coerceAtMost(255))
        canvas.drawRect(left + px, top + px, left + size - px, top + px * 2.5f, paint)
        canvas.drawRect(left + px, top + px, left + px * 2.5f, top + size - px, paint)

        // Нижняя и правая тень
        paint.color = Color.argb(alpha, (r * 0.62f).toInt(), (g * 0.62f).toInt(), (b * 0.62f).toInt())
        canvas.drawRect(left + px, top + size - px * 2.5f, left + size - px, top + size - px, paint)
        canvas.drawRect(left + size - px * 2.5f, top + px, left + size - px, top + size - px, paint)

        // Центральный пиксель-руна
        paint.color = Color.argb((alpha * 0.75f).toInt(), 255, 255, 255)
        canvas.drawRect(left + px * 6f, top + px * 6f, left + px * 10f, top + px * 10f, paint)
    }

    private fun drawPauseOverlay(canvas: Canvas) {
        paint.color = Color.argb(185, 0, 0, 0)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        val cardW = (width - safeLeft - safeRight) * 0.80f
        val cardH = cardW * 1.15f
        val left = (width - cardW) * 0.5f
        val top = (height - cardH) * 0.5f

        drawCard(canvas, left, top, cardW, cardH)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE
        textPaint.textSize = cardW * 0.10f
        canvas.drawText("ПАУЗА", width * 0.5f, top + cardH * 0.15f, textPaint)

        val btnW = cardW * 0.82f
        val btnH = cardH * 0.145f
        val bx = left + (cardW - btnW) * 0.5f
        val textSz = cardW * 0.062f

        pauseResumeRect.set(bx, top + cardH * 0.24f, bx + btnW, top + cardH * 0.24f + btnH)
        pauseSoundRect.set(bx, top + cardH * 0.42f, bx + btnW, top + cardH * 0.42f + btnH)
        pauseVibroRect.set(bx, top + cardH * 0.60f, bx + btnW, top + cardH * 0.60f + btnH)
        pauseRestartRect.set(bx, top + cardH * 0.78f, bx + btnW, top + cardH * 0.78f + btnH)

        drawPixelButton(canvas, pauseResumeRect, "ПРОДОЛЖИТЬ", Color.rgb(61, 184, 128), textSz)
        drawPixelButton(canvas, pauseSoundRect, if (saveData.soundEnabled) "ЗВУК: ВКЛ" else "ЗВУК: ВЫКЛ", Color.rgb(66, 79, 117), textSz)
        drawPixelButton(canvas, pauseVibroRect, if (saveData.vibrationEnabled) "ВИБРАЦИЯ: ВКЛ" else "ВИБРАЦИЯ: ВЫКЛ", Color.rgb(66, 79, 117), textSz)
        drawPixelButton(canvas, pauseRestartRect, "НАЧАТЬ ЗАНОВО", Color.rgb(217, 97, 97), textSz)
    }

    private fun drawGameOverOverlay(canvas: Canvas) {
        paint.color = Color.argb(190, 0, 0, 0)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        val cardW = (width - safeLeft - safeRight) * 0.82f
        val cardH = cardW * 1.05f
        val left = (width - cardW) * 0.5f
        val top = (height - cardH) * 0.5f

        drawCard(canvas, left, top, cardW, cardH)

        val cx = width * 0.5f
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.rgb(245, 107, 107)
        textPaint.textSize = cardW * 0.088f
        canvas.drawText("ИГРА ОКОНЧЕНА", cx, top + cardH * 0.17f, textPaint)

        textPaint.color = Color.WHITE
        textPaint.textSize = cardW * 0.095f
        canvas.drawText("СЧЁТ: ${session.score}", cx, top + cardH * 0.34f, textPaint)

        if (lastWasNewRecord) {
            textPaint.color = Color.rgb(255, 210, 90)
            textPaint.textSize = cardW * 0.062f
            canvas.drawText("НОВЫЙ РЕКОРД!", cx, top + cardH * 0.45f, textPaint)
        }

        val btnW = cardW * 0.82f
        val btnH = cardH * 0.16f
        val bx = left + (cardW - btnW) * 0.5f
        val textSz = cardW * 0.064f

        val canRevive = !session.usedSecondChance && adsService.isRewardedAvailable
        if (canRevive) {
            goSecondChanceRect.set(bx, top + cardH * 0.54f, bx + btnW, top + cardH * 0.54f + btnH)
            drawPixelButton(canvas, goSecondChanceRect, "ВТОРОЙ ШАНС", Color.rgb(235, 166, 51), textSz)
        } else {
            goSecondChanceRect.setEmpty()
        }

        goRestartRect.set(bx, top + cardH * 0.74f, bx + btnW, top + cardH * 0.74f + btnH)
        drawPixelButton(canvas, goRestartRect, "ИГРАТЬ СНОВА", Color.rgb(61, 184, 128), textSz)
    }

    private fun drawCard(canvas: Canvas, left: Float, top: Float, w: Float, h: Float) {
        paint.color = Color.rgb(12, 14, 24)
        canvas.drawRect(left - 8f, top - 8f, left + w + 8f, top + h + 8f, paint)
        paint.color = Color.rgb(36, 41, 64)
        canvas.drawRect(left, top, left + w, top + h, paint)
    }

    private fun drawPixelButton(canvas: Canvas, rect: RectF, label: String, color: Int, textSize: Float) {
        paint.color = Color.rgb(14, 16, 26)
        tmpRect.set(rect.left - 4f, rect.top - 4f, rect.right + 4f, rect.bottom + 4f)
        canvas.drawRect(tmpRect, paint)

        paint.color = color
        canvas.drawRect(rect, paint)

        // Нижняя пиксельная полоса объёма
        paint.color = Color.argb(65, 0, 0, 0)
        canvas.drawRect(rect.left, rect.bottom - 8f, rect.right, rect.bottom, paint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE
        textPaint.textSize = textSize
        val textY = rect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
        canvas.drawText(label, rect.centerX(), textY, textPaint)
    }

    private fun screenToGridOrigin(cx: Float, cy: Float, piece: PieceDefinition): Pair<Int, Int> {
        val cell0CenterX = cx - (piece.width - 1) * cellSize * 0.5f
        val cell0CenterY = cy - (piece.height - 1) * cellSize * 0.5f
        val ox = ((cell0CenterX - boardLeft) / cellSize - 0.5f).roundToInt()
        val oy = ((cell0CenterY - boardTop) / cellSize - 0.5f).roundToInt()
        return ox to oy
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        if (isPaused) {
            if (event.action == MotionEvent.ACTION_UP) {
                when {
                    pauseResumeRect.contains(x, y) -> {
                        sound.playClick()
                        isPaused = false
                        invalidate()
                    }
                    pauseSoundRect.contains(x, y) -> {
                        saveData.soundEnabled = !saveData.soundEnabled
                        sound.enabled = saveData.soundEnabled
                        sound.playClick()
                        saveProgress()
                        invalidate()
                    }
                    pauseVibroRect.contains(x, y) -> {
                        saveData.vibrationEnabled = !saveData.vibrationEnabled
                        vibration.enabled = saveData.vibrationEnabled
                        sound.playClick()
                        vibration.lightTap()
                        saveProgress()
                        invalidate()
                    }
                    pauseRestartRect.contains(x, y) -> {
                        sound.playClick()
                        isPaused = false
                        restartGame()
                    }
                }
            }
            return true
        }

        if (showGameOver) {
            if (event.action == MotionEvent.ACTION_UP) {
                when {
                    goSecondChanceRect.contains(x, y) -> {
                        sound.playClick()
                        adsService.showRewarded {
                            session.applySecondChance()
                            showGameOver = false
                            saveProgress()
                            invalidate()
                        }
                    }
                    goRestartRect.contains(x, y) -> {
                        sound.playClick()
                        restartGame()
                    }
                }
            }
            return true
        }

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (pauseBtnRect.contains(x, y)) {
                    sound.playClick()
                    isPaused = true
                    draggingSlot = -1
                    invalidate()
                    return true
                }

                val pickRadius = cellSize * 2.1f
                var bestSlot = -1
                var bestDist = pickRadius
                for (i in 0 until 3) {
                    if (session.tray[i].isPlaced) continue
                    val d = hypot(x - trayCentersX[i], y - trayCenterY)
                    if (d < bestDist) {
                        bestDist = d
                        bestSlot = i
                    }
                }

                if (bestSlot != -1) {
                    draggingSlot = bestSlot
                    dragCenterX = x
                    dragCenterY = y - cellSize * 2.1f
                    sound.playPickup()
                    postInvalidateOnAnimation()
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (draggingSlot != -1) {
                    dragCenterX = x
                    dragCenterY = y - cellSize * 2.1f
                    postInvalidateOnAnimation()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (draggingSlot != -1) {
                    val slot = session.tray[draggingSlot]
                    val piece = PieceLibrary.getById(slot.pieceId)
                    val color = PieceLibrary.getColor(slot.colorIndex)
                    val (ox, oy) = screenToGridOrigin(dragCenterX, dragCenterY, piece)

                    val outcome = session.tryPlaceTrayPiece(draggingSlot, ox, oy)
                    draggingSlot = -1

                    if (outcome.placed) {
                        if (outcome.clearResult.totalLines > 0) {
                            sound.playClear(session.comboStreak)
                            vibration.mediumImpact()
                            spawnClearParticles(outcome.clearResult.clearedCells, color)
                            val label = if (session.comboStreak >= 2) {
                                "+${outcome.gainedPoints} КОМБО x${session.comboStreak}!"
                            } else {
                                "+${outcome.gainedPoints}"
                            }
                            floatingTexts.add(
                                FloatingText(
                                    x = boardLeft + boardSizePx * 0.5f,
                                    y = boardTop + boardSizePx * 0.45f,
                                    text = label,
                                    color = Color.rgb(255, 224, 102),
                                    life = 0.85f,
                                    maxLife = 0.85f
                                )
                            )
                        } else {
                            sound.playPlace()
                            vibration.lightTap()
                        }

                        if (session.isGameOver) {
                            lastWasNewRecord = outcome.isNewRecord
                            showGameOver = true
                            sound.playGameOver()
                            gamesCompleted++
                            if (outcome.isNewRecord || gamesCompleted == 3) {
                                ruStoreService.requestReview()
                            }
                        }

                        saveProgress()
                    }
                    postInvalidateOnAnimation()
                }
            }
        }
        return true
    }

    private fun spawnClearParticles(cells: List<com.runestudio.runeblocks.core.CellOffset>, fallbackColor: Int) {
        for (c in cells) {
            val cx = boardLeft + (c.x + 0.5f) * cellSize
            val cy = boardTop + (c.y + 0.5f) * cellSize
            for (k in 0 until 3) {
                val angle = Random.nextFloat() * 6.283f
                val speed = cellSize * (1.8f + Random.nextFloat() * 3.0f)
                particles.add(
                    Particle(
                        x = cx,
                        y = cy,
                        vx = kotlin.math.cos(angle) * speed,
                        vy = kotlin.math.sin(angle) * speed,
                        size = cellSize * (0.14f + Random.nextFloat() * 0.14f),
                        color = if (k == 0) Color.WHITE else fallbackColor,
                        life = 0.42f,
                        maxLife = 0.42f
                    )
                )
            }
        }
    }

    private fun updateEffects(dt: Float) {
        var i = particles.size - 1
        while (i >= 0) {
            val p = particles[i]
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += cellSize * 6f * dt
            p.life -= dt
            if (p.life <= 0f) particles.removeAt(i)
            i--
        }

        var j = floatingTexts.size - 1
        while (j >= 0) {
            val ft = floatingTexts[j]
            ft.y -= cellSize * 1.4f * dt
            ft.life -= dt
            if (ft.life <= 0f) floatingTexts.removeAt(j)
            j--
        }
    }

    private fun drawParticles(canvas: Canvas) {
        for (p in particles) {
            val a = ((p.life / p.maxLife) * 255).toInt().coerceIn(0, 255)
            paint.color = Color.argb(a, Color.red(p.color), Color.green(p.color), Color.blue(p.color))
            val half = p.size * 0.5f
            canvas.drawRect(p.x - half, p.y - half, p.x + half, p.y + half, paint)
        }
    }

    private fun drawFloatingTexts(canvas: Canvas) {
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = (cellSize * 0.52f).coerceAtLeast(36f)
        for (ft in floatingTexts) {
            val a = ((ft.life / ft.maxLife) * 255).toInt().coerceIn(0, 255)
            textPaint.color = Color.argb(a, Color.red(ft.color), Color.green(ft.color), Color.blue(ft.color))
            canvas.drawText(ft.text, ft.x, ft.y, textPaint)
        }
    }

    private fun restartGame() {
        showGameOver = false
        lastWasNewRecord = false
        draggingSlot = -1
        adsService.showInterstitialIfReady()
        session.startNewGame()
        saveProgress()
        invalidate()
    }

    fun saveProgress() {
        session.writeToSave(saveData)
        saveService.save(saveData)
    }
}
