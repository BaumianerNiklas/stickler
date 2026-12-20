package me.baumian.stickler.library

private val automaticId = Regex("(still|motion)([2-9]|[1-9][0-9]+)?")

internal fun automaticNumber(id: String): Int? {
    val suffix = automaticId.matchEntire(id)?.groupValues?.get(2) ?: return null
    return if (suffix.isEmpty()) 1 else suffix.toIntOrNull()
}

internal fun packName(id: String): String {
    val number = automaticNumber(id) ?: return "Stickler • $id"
    val base = if (id.startsWith("motion")) "Stickler Animated" else "Stickler"
    return if (number == 1) base else "$base $number"
}

data class Destination(val pack: Pack, val items: List<Int>) {
    val fillers
        get() = if (!pack.published) (pack.missing - items.size).coerceAtLeast(0) else 0
}

// Plan against a snapshot. Empty destinations aren't published until the user confirms.
fun destinations(packs: List<Pack>, inputs: Map<Int, Boolean>): List<Destination> {
    val result = mutableListOf<Destination>()
    for ((motion, indices) in inputs.keys.groupBy { inputs.getValue(it) }) {
        val series =
            packs
                .filter { it.animated == motion && automaticNumber(it.id) != null }
                .sortedByDescending { automaticNumber(it.id) }
        val available = series.filter { it.automatic && it.personal.size < 30 }.iterator()
        var number = series.firstOrNull()?.let { automaticNumber(it.id)!! } ?: 0
        var position = 0
        while (position < indices.size) {
            val pack =
                if (available.hasNext()) available.next()
                else {
                    number++
                    val base = if (motion) "motion" else "still"
                    Pack(if (number == 1) base else "$base$number", 0, emptyList())
                }
            val end = minOf(indices.size, position + 30 - pack.personal.size)
            result.add(Destination(pack, indices.subList(position, end)))
            position = end
        }
    }
    return result
}
