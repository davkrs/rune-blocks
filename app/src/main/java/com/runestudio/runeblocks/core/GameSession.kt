package com.runestudio.runeblocks.core

import com.runestudio.runeblocks.services.SaveData
import kotlin.random.Random

data class TraySlot(
    var pieceId: Int = 0,
    var colorIndex: Int = 1,
    var isPlaced: Boolean = false
)

data class PlaceOutcome(
    val placed: Boolean,
    val clearResult: ClearResult = ClearResult(emptyList(), emptyList(), emptyList()),
    val gainedPoints: Int = 0,
    val isNewRecord: Boolean = false
)

class GameSession {
    val board = BoardModel()
    val tray = Array(3) { TraySlot() }

    var score: Int = 0
        private set
    var bestScore: Int = 0
        private set
    var comboStreak: Int = 0
        private set
    var movesSinceClear: Int = 0
        private set
    var usedSecondChance: Boolean = false
        private set
    var isGameOver: Boolean = false
        private set

    fun startOrRestore(save: SaveData) {
        bestScore = save.bestScore
        if (save.hasActiveGame && save.grid.size == 64 && save.trayPieceIds.size == 3) {
            board.importFlat(save.grid)
            score = save.currentScore
            comboStreak = save.comboStreak
            movesSinceClear = save.movesSinceClear
            usedSecondChance = save.usedSecondChance
            isGameOver = false

            for (i in 0 until 3) {
                tray[i] = TraySlot(
                    pieceId = save.trayPieceIds[i],
                    colorIndex = save.trayColorIndices[i],
                    isPlaced = save.trayPlaced[i]
                )
            }
            if (allTrayPlaced()) spawnNewTray()
            checkGameOverState()
        } else {
            startNewGame()
        }
    }

    fun startNewGame() {
        board.clearAll()
        score = 0
        comboStreak = 0
        movesSinceClear = 0
        usedSecondChance = false
        isGameOver = false
        spawnNewTray()
    }

    fun tryPlaceTrayPiece(slotIndex: Int, originX: Int, originY: Int): PlaceOutcome {
        if (isGameOver || slotIndex !in 0..2 || tray[slotIndex].isPlaced) {
            return PlaceOutcome(false)
        }

        val piece = PieceLibrary.getById(tray[slotIndex].pieceId)
        if (!board.canPlace(piece, originX, originY)) {
            return PlaceOutcome(false)
        }

        val clearResult = board.place(piece, originX, originY, tray[slotIndex].colorIndex)
        tray[slotIndex].isPlaced = true

        var gained = piece.cells.size
        val lines = clearResult.totalLines
        if (lines > 0) {
            comboStreak++
            movesSinceClear = 0
            gained += lines * lines * 10 + comboStreak * 10
        } else {
            movesSinceClear++
            if (movesSinceClear >= 3) comboStreak = 0
        }

        score += gained
        val isNewRecord = score > bestScore
        if (isNewRecord) bestScore = score

        if (allTrayPlaced()) spawnNewTray()
        checkGameOverState()

        return PlaceOutcome(
            placed = true,
            clearResult = clearResult,
            gainedPoints = gained,
            isNewRecord = isNewRecord
        )
    }

    fun applySecondChance() {
        if (usedSecondChance) return
        usedSecondChance = true
        isGameOver = false
        board.clearCenter4x4()
        spawnNewTray()
    }

    fun writeToSave(save: SaveData) {
        save.bestScore = bestScore
        save.hasActiveGame = !isGameOver
        save.currentScore = score
        save.comboStreak = comboStreak
        save.movesSinceClear = movesSinceClear
        save.usedSecondChance = usedSecondChance
        save.grid = board.exportFlat()
        save.trayPieceIds = IntArray(3) { tray[it].pieceId }
        save.trayColorIndices = IntArray(3) { tray[it].colorIndex }
        save.trayPlaced = BooleanArray(3) { tray[it].isPlaced }
    }

    private fun allTrayPlaced(): Boolean = tray.all { it.isPlaced }

    private fun spawnNewTray() {
        for (i in 0 until 3) {
            tray[i] = TraySlot(
                pieceId = Random.nextInt(PieceLibrary.all.size),
                colorIndex = Random.nextInt(1, PieceLibrary.colorCount + 1),
                isPlaced = false
            )
        }

        // Anti-Frustration: гарантируем хотя бы 1 подходящую фигуру
        val anyFits = tray.any { board.canPlaceAnywhere(PieceLibrary.getById(it.pieceId)) }
        if (!anyFits) {
            val fitting = PieceLibrary.all.filter { board.canPlaceAnywhere(it) }
            if (fitting.isNotEmpty()) {
                tray[0].pieceId = fitting[Random.nextInt(fitting.size)].id
            }
        }
    }

    private fun checkGameOverState() {
        for (slot in tray) {
            if (!slot.isPlaced && board.canPlaceAnywhere(PieceLibrary.getById(slot.pieceId))) {
                isGameOver = false
                return
            }
        }
        isGameOver = true
    }
}
