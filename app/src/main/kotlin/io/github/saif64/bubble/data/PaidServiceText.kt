package io.github.saif64.bubble.data

import io.github.saif64.bubble.smart.PaidService

/** A text about a service that charges (v2.8), and what it says of it. */
data class PaidServiceText(
    val message: Message,
    val service: PaidService,
)

/**
 * The services still charging, one line each: the newest text about a service wins, and one that says it was stopped
 * takes it off. Texts are about the same service when the sender, or the number that stops it, gives the same name or
 * stop text. A renewal often leaves out how to stop, so what the newest text lacks comes from the older ones.
 */
fun stillCharging(newestFirst: List<PaidServiceText>): List<PaidServiceText> {
    val (named, unnamed) = newestFirst.partition { marksOf(it).isNotEmpty() }
    val lines = mutableListOf<Pair<PaidServiceText, Set<String>>>()
    named.forEach { text ->
        val marks = marksOf(text)
        val same = lines.filter { (_, known) -> known.any(marks::contains) }
        val newest = same.firstOrNull()
        if (newest == null) {
            lines += text to marks
        } else {
            // An older text can show that two lines were one all along.
            val older = same.drop(1).map { it.first } + text
            lines[lines.indexOf(newest)] = older.fold(newest.first, ::filled) to same.flatMap { it.second }.toSet() + marks
            lines -= same.drop(1).toSet()
        }
    }
    val charging = lines.map { it.first }.filterNot { it.service.stopped }.toMutableList()
    // "Your service was stopped" is clear only when the sender has one service.
    unnamed.distinctBy { it.message.address }.forEach { text ->
        val theirs = charging.filter { text.message.address in listOf(it.message.address, it.service.stopNumber) }
        when {
            theirs.isEmpty() && !text.service.stopped -> charging += text
            text.service.stopped -> theirs.singleOrNull()?.takeIf { it.message.date < text.message.date }?.let(charging::remove)
        }
    }
    return charging.sortedByDescending { it.message.date }
}

private fun marksOf(text: PaidServiceText): Set<String> {
    val service = text.service
    val names = listOfNotNull(service.name?.lowercase()?.filter(Char::isLetterOrDigit), service.stopText?.lowercase())
    return listOfNotNull(text.message.address, service.stopNumber).flatMap { from -> names.map { "${from.lowercase()} $it" } }.toSet()
}

/** [newer], with what only [older] says. */
private fun filled(
    newer: PaidServiceText,
    older: PaidServiceText,
): PaidServiceText {
    val (new, old) = newer.service to older.service
    if (new.stopped || old.stopped) return newer
    val cost = if (new.costMinor == null || (new.period == null && new.costMinor == old.costMinor)) old else new
    val stop = if (new.stopText == null) old else new
    return newer.copy(
        service =
            new.copy(
                name = new.name ?: old.name,
                costMinor = cost.costMinor,
                period = cost.period,
                stopText = stop.stopText,
                stopNumber = stop.stopNumber,
            ),
    )
}
