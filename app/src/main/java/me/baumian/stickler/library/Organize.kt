package me.baumian.stickler.library

import java.util.UUID

class TemporaryNeeded : IllegalStateException("Temporary stickers required")

fun customPack(name: String, motion: Boolean) =
    Pack(
        "custom" + UUID.randomUUID().toString().replace("-", ""),
        0,
        emptyList(),
        motion,
        name.trim(),
        false,
    )

fun List<Pack>.updated(pack: Pack) = map { if (it.id == pack.id) pack else it }

fun List<Pack>.without(names: Set<String>) = map { it.copy(personal = it.personal - names) }

fun List<Pack>.move(names: Set<String>, target: Pack): List<Pack> {
    val moving = flatMap { it.personal }.filter { it in names && it !in target.personal }
    require(moving.size + target.personal.size <= 30)
    require(none { it.animated != target.animated && it.personal.any(names::contains) })
    return filterNot { it.id == target.id }.without(moving.toSet()) +
        target.copy(personal = target.personal + moving)
}

fun List<Pack>.redistribute(pack: Pack): List<Pack> {
    val result = filterNot { it.id == pack.id }.toMutableList()
    // Reserve the current ID while choosing continuation numbers.
    val input = pack.personal.indices.associateWith { pack.animated }
    for (group in destinations(updated(pack.copy(automatic = false)), input)) {
        result.removeAll { it.id == group.pack.id }
        result.add(
            group.pack.copy(personal = group.pack.personal + group.items.map { pack.personal[it] })
        )
    }
    return result
}

fun List<Pack>.continuation(pack: Pack): Pack {
    val base = pack.name.replace(Regex(" [0-9]+$"), "")
    val names = map { it.name }.toSet()
    val next =
        generateSequence(2) { it + 1 }
            .map { n ->
                val suffix = " $n"
                base.take(100 - suffix.length) + suffix
            }
            .first { it !in names }
    return customPack(next, pack.animated)
}
