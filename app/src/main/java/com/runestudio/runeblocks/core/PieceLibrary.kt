package com.runestudio.runeblocks.core

import android.graphics.Color

data class CellOffset(val x: Int, val y: Int)

class PieceDefinition(val id: Int, vararg val cells: CellOffset) {
    val width: Int = (cells.maxOfOrNull { it.x } ?: 0) + 1
    val height: Int = (cells.maxOfOrNull { it.y } ?: 0) + 1
}

object PieceLibrary {
    val all: Array<PieceDefinition> = arrayOf(
        // Одиночный и линии
        PieceDefinition(0, CellOffset(0, 0)),
        PieceDefinition(1, CellOffset(0, 0), CellOffset(1, 0)),
        PieceDefinition(2, CellOffset(0, 0), CellOffset(0, 1)),
        PieceDefinition(3, CellOffset(0, 0), CellOffset(1, 0), CellOffset(2, 0)),
        PieceDefinition(4, CellOffset(0, 0), CellOffset(0, 1), CellOffset(0, 2)),
        PieceDefinition(5, CellOffset(0, 0), CellOffset(1, 0), CellOffset(2, 0), CellOffset(3, 0)),
        PieceDefinition(6, CellOffset(0, 0), CellOffset(0, 1), CellOffset(0, 2), CellOffset(0, 3)),
        // Квадраты
        PieceDefinition(7, CellOffset(0, 0), CellOffset(1, 0), CellOffset(0, 1), CellOffset(1, 1)),
        PieceDefinition(
            8,
            CellOffset(0, 0), CellOffset(1, 0), CellOffset(2, 0),
            CellOffset(0, 1), CellOffset(1, 1), CellOffset(2, 1),
            CellOffset(0, 2), CellOffset(1, 2), CellOffset(2, 2)
        ),
        // Малые уголки
        PieceDefinition(9, CellOffset(0, 0), CellOffset(1, 0), CellOffset(0, 1)),
        PieceDefinition(10, CellOffset(0, 0), CellOffset(1, 0), CellOffset(1, 1)),
        PieceDefinition(11, CellOffset(0, 0), CellOffset(0, 1), CellOffset(1, 1)),
        PieceDefinition(12, CellOffset(1, 0), CellOffset(0, 1), CellOffset(1, 1)),
        // Т и L фигуры
        PieceDefinition(13, CellOffset(0, 0), CellOffset(1, 0), CellOffset(2, 0), CellOffset(1, 1)),
        PieceDefinition(14, CellOffset(0, 0), CellOffset(1, 0), CellOffset(2, 0), CellOffset(0, 1)),
        PieceDefinition(15, CellOffset(0, 0), CellOffset(1, 0), CellOffset(2, 0), CellOffset(2, 1))
    )

    private val palette: IntArray = intArrayOf(
        Color.rgb(38, 42, 62),    // 0: пустая клетка
        Color.rgb(242, 89, 97),   // 1: рубин
        Color.rgb(61, 199, 143),  // 2: изумруд
        Color.rgb(71, 158, 245),  // 3: сапфир
        Color.rgb(250, 194, 64),  // 4: янтарь
        Color.rgb(184, 107, 242), // 5: аметист
        Color.rgb(245, 133, 61)   // 6: медь
    )

    val colorCount: Int get() = palette.size - 1

    fun getColor(colorIndex: Int): Int {
        if (colorIndex < 0 || colorIndex >= palette.size) return palette[0]
        return palette[colorIndex]
    }

    fun getById(id: Int): PieceDefinition {
        if (id < 0 || id >= all.size) return all[0]
        return all[id]
    }
}
