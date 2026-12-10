package com.goda87.ajedrez.chess

/**
 * The same position with the other side to move, as if this side passed: lessons use it to keep a side still. No
 * en passant square, the clocks kept. `null` when passing is impossible because this side is in check (the other
 * side would move with the king attacked).
 */
public fun Position.passTurn(): Position? {
    if (isCheck) return null
    val fields = fen.split(' ').toMutableList()
    fields[PassFields.SIDE] = if (sideToMove == Side.WHITE) "b" else "w"
    fields[PassFields.EN_PASSANT] = "-"
    return Position.fromFen(fields.joinToString(" "))
}

private object PassFields {
    const val SIDE = 1
    const val EN_PASSANT = 3
}
