package com.runestudio.runeblocks.core

data class ClearResult(
    val clearedRows: List<Int>,
    val clearedCols: List<Int>,
    val clearedCells: List<CellOffset>
) {
    val totalLines: Int get() = clearedRows.size + clearedCols.size
}

class BoardModel {
    companion object {
        const val SIZE = 8
    }

    private val grid = Array(SIZE) { IntArray(SIZE) }

    fun getCell(x: Int, y: Int): Int = grid[x][y]

    fun clearAll() {
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
                grid[x][y] = 0
            }
        }
    }

    fun canPlace(piece: PieceDefinition, originX: Int, originY: Int): Boolean {
        for (c in piece.cells) {
            val x = originX + c.x
            val y = originY + c.y
            if (x < 0 || x >= SIZE || y < 0 || y >= SIZE) return false
            if (grid[x][y] != 0) return false
        }
        return true
    }

    fun canPlaceAnywhere(piece: PieceDefinition): Boolean {
        for (x in 0..(SIZE - piece.width)) {
            for (y in 0..(SIZE - piece.height)) {
                if (canPlace(piece, x, y)) return true
            }
        }
        return false
    }

    fun place(piece: PieceDefinition, originX: Int, originY: Int, colorIndex: Int): ClearResult {
        for (c in piece.cells) {
            grid[originX + c.x][originY + c.y] = colorIndex
        }

        val rows = ArrayList<Int>()
        val cols = ArrayList<Int>()

        for (y in 0 until SIZE) {
            var full = true
            for (x in 0 until SIZE) {
                if (grid[x][y] == 0) {
                    full = false
                    break
                }
            }
            if (full) rows.add(y)
        }

        for (x in 0 until SIZE) {
            var full = true
            for (y in 0 until SIZE) {
                if (grid[x][y] == 0) {
                    full = false
                    break
                }
            }
            if (full) cols.add(x)
        }

        val clearedCells = ArrayList<CellOffset>()
        val visited = HashSet<Int>()

        for (y in rows) {
            for (x in 0 until SIZE) {
                if (visited.add(y * SIZE + x)) clearedCells.add(CellOffset(x, y))
                grid[x][y] = 0
            }
        }

        for (x in cols) {
            for (y in 0 until SIZE) {
                if (visited.add(y * SIZE + x)) clearedCells.add(CellOffset(x, y))
                grid[x][y] = 0
            }
        }

        return ClearResult(rows, cols, clearedCells)
    }

    fun previewClears(
        piece: PieceDefinition,
        originX: Int,
        originY: Int,
        rowsOut: MutableList<Int>,
        colsOut: MutableList<Int>
    ) {
        rowsOut.clear()
        colsOut.clear()
        if (!canPlace(piece, originX, originY)) return

        for (c in piece.cells) grid[originX + c.x][originY + c.y] = -1

        for (y in 0 until SIZE) {
            var full = true
            for (x in 0 until SIZE) {
                if (grid[x][y] == 0) {
                    full = false
                    break
                }
            }
            if (full) rowsOut.add(y)
        }

        for (x in 0 until SIZE) {
            var full = true
            for (y in 0 until SIZE) {
                if (grid[x][y] == 0) {
                    full = false
                    break
                }
            }
            if (full) colsOut.add(x)
        }

        for (c in piece.cells) grid[originX + c.x][originY + c.y] = 0
    }

    fun clearCenter4x4() {
        for (x in 2..5) {
            for (y in 2..5) {
                grid[x][y] = 0
            }
        }
    }

    fun exportFlat(): IntArray {
        val flat = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                flat[y * SIZE + x] = grid[x][y]
            }
        }
        return flat
    }

    fun importFlat(flat: IntArray) {
        if (flat.size != SIZE * SIZE) return
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                grid[x][y] = flat[y * SIZE + x]
            }
        }
    }
}
