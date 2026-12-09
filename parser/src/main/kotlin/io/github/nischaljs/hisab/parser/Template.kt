package io.github.nischaljs.hisab.parser

private const val FORMAT = "v1"

class Template(val direction: Direction, val pattern: String) {

    private val regex = Regex(pattern)

    fun match(text: String): Transaction? {
        val groups = regex.matchEntire(text)?.groups ?: return null
        val paisa = groups["amount"]?.value?.let { parsePaisa(it.trimEnd(',')) } ?: return null
        return Transaction(
            direction = direction,
            paisa = paisa,
            accountHint = groups.optional("account"),
            counterparty = groups.optional("party")?.trim(),
            balancePaisa = groups.optional("balance")?.let { parsePaisa(it.trimEnd(',')) },
        )
    }

    fun encode(): String = "$FORMAT\n${direction.name}\n$pattern"

    companion object {
        fun decode(encoded: String): Template? {
            val parts = encoded.split("\n", limit = 3)
            if (parts.size != 3 || parts[0] != FORMAT) return null
            val direction = Direction.entries.firstOrNull { it.name == parts[1] } ?: return null
            return runCatching { Template(direction, parts[2]) }.getOrNull()
        }
    }
}

private fun MatchGroupCollection.optional(name: String): String? =
    runCatching { get(name)?.value }.getOrNull()
