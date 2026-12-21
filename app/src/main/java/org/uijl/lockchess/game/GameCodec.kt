package org.uijl.lockchess.game

import org.json.JSONArray
import org.json.JSONObject

/** Versioned JSON codec. Decode validates structure; GameController validates chess semantics. */
object GameCodec {
    fun encode(saved: SavedGame): String {
        val root = JSONObject()
            .put("formatVersion", saved.formatVersion)
            .put("initialFen", saved.initialFen)
            .put("preset", presetToJson(saved.preset))
            .put("status", saved.status.name)
            .put("winner", saved.winner?.name ?: JSONObject.NULL)
            .put("clock", clockToJson(saved.clock))
            .put("finalFen", saved.finalFen)
            .put("moves", JSONArray().apply {
                saved.moves.forEach { move ->
                    put(JSONObject()
                        .put("uci", move.uci)
                        .put("san", move.san)
                        .put("clockBefore", clockToJson(move.clockBefore)))
                }
            })
        return root.toString()
    }

    fun decode(text: String): SavedGame {
        val root = JSONObject(text)
        val version = root.getInt("formatVersion")
        require(version == 1) { "Unsupported save version: $version" }
        val moves = root.getJSONArray("moves")
        val records = (0 until moves.length()).map { index ->
            val item = moves.getJSONObject(index)
            MoveRecord(
                uci = item.getString("uci"),
                san = item.getString("san"),
                clockBefore = clockFromJson(item.getJSONObject("clockBefore"))
            )
        }
        return SavedGame(
            formatVersion = version,
            initialFen = root.getString("initialFen"),
            preset = presetFromJson(root.getJSONObject("preset")),
            moves = records,
            status = GameStatus.valueOf(root.getString("status")),
            winner = if (root.isNull("winner")) null else PlayerColor.valueOf(root.getString("winner")),
            clock = clockFromJson(root.getJSONObject("clock")),
            finalFen = root.getString("finalFen")
        )
    }

    private fun presetToJson(preset: ClockPreset): JSONObject = JSONObject()
        .put("id", preset.id)
        .put("label", preset.label)
        .put("initialMillis", preset.initialMillis ?: JSONObject.NULL)
        .put("incrementMillis", preset.incrementMillis)

    private fun presetFromJson(json: JSONObject): ClockPreset = ClockPreset(
        id = json.getString("id"),
        label = json.optString("label", json.getString("id")),
        initialMillis = if (json.isNull("initialMillis")) null else json.getLong("initialMillis"),
        incrementMillis = json.optLong("incrementMillis", 0L)
    )

    private fun clockToJson(clock: ClockState): JSONObject = JSONObject()
        .put("whiteMillis", clock.whiteMillis)
        .put("blackMillis", clock.blackMillis)
        .put("activeColor", clock.activeColor?.name ?: JSONObject.NULL)
        .put("running", clock.running)
        .put("updatedAtEpochMillis", clock.updatedAtEpochMillis)
        .put("untimed", clock.untimed)
        .put("incrementMillis", clock.incrementMillis)

    private fun clockFromJson(json: JSONObject): ClockState = ClockState(
        whiteMillis = json.getLong("whiteMillis"),
        blackMillis = json.getLong("blackMillis"),
        activeColor = if (json.isNull("activeColor")) null else PlayerColor.valueOf(json.getString("activeColor")),
        running = json.getBoolean("running"),
        updatedAtEpochMillis = json.getLong("updatedAtEpochMillis"),
        untimed = json.getBoolean("untimed"),
        incrementMillis = json.optLong("incrementMillis", 0L)
    )
}
