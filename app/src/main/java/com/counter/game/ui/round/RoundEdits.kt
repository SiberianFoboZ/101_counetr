package com.counter.game.ui.round

data class RoundEdit(
    val playerId: Long,
    val mode: InputMode,
    val hand: Map<String, Int>? = null,
    val points: Int? = null,
)

val RoundInputState.lastEdit: RoundEdit?
    get() = edits.lastOrNull { it.mode == inputMode }

fun RoundInputState.isComplete(id: Long): Boolean =
    if (inputMode == InputMode.CARDS) id in handCounts else id in manualDelta

fun RoundInputState.nextUnfilled(after: Long): Long? {
    val start = players.indexOfFirst { it.id == after }
    return (1 until players.size).firstNotNullOfOrNull { offset ->
        val id = players[(start + offset) % players.size].id
        id.takeIf { it != winnerGamePlayerId && !isComplete(it) }
    }
}

private fun RoundInputState.editable(id: Long, mode: InputMode) =
    step == RoundStep.SCORES && !isSaving && inputMode == mode &&
        id != winnerGamePlayerId && players.any { it.id == id }

private fun RoundInputState.record(edit: RoundEdit) = (edits + edit).takeLast(100)

private fun <T : Any> Map<Long, T>.replaceOrRemove(id: Long, value: T?) =
    if (value == null) this - id else this + (id to value)

private fun RoundInputState.withHand(id: Long, hand: Map<String, Int>?) = copy(
    handCounts = handCounts.replaceOrRemove(id, hand),
    edits = record(RoundEdit(id, InputMode.CARDS, hand = handCounts[id])),
)

fun RoundInputState.confirmEmptyHand(id: Long): RoundInputState =
    if (editable(id, InputMode.CARDS) && id !in handCounts) withHand(id, emptyMap()) else this

fun RoundInputState.editCard(id: Long, code: String, step: Int): RoundInputState {
    if (!editable(id, InputMode.CARDS)) return this
    val hand = handCounts[id].orEmpty()
    val count = hand[code] ?: 0
    when (step) {
        1 -> if (canAddCard(handCounts, id, code, winnerDelta) !is AddCardResult.Ok) return this
        -1 -> if (count == 0) return this
        else -> return this
    }
    val changed = if (count + step == 0) hand - code else hand + (code to count + step)
    return withHand(id, changed.ifEmpty { null })
}

fun RoundInputState.editPoints(id: Long, points: Int): RoundInputState {
    if (!editable(id, InputMode.MANUAL) || manualDelta[id] == points) return this
    return copy(
        manualDelta = manualDelta + (id to points),
        edits = record(RoundEdit(id, InputMode.MANUAL, points = manualDelta[id])),
    )
}

fun RoundInputState.undoEdit(): RoundInputState {
    if (isSaving || step != RoundStep.SCORES) return this
    val index = edits.indexOfLast { it.mode == inputMode }
    if (index < 0) return this
    val edit = edits[index]
    val remaining = edits.filterIndexed { i, _ -> i != index }
    return when (inputMode) {
        InputMode.CARDS -> copy(
            handCounts = handCounts.replaceOrRemove(edit.playerId, edit.hand),
            edits = remaining,
        )
        InputMode.MANUAL -> copy(
            manualDelta = manualDelta.replaceOrRemove(edit.playerId, edit.points),
            edits = remaining,
        )
    }
}
