package org.uijl.lockchess.storage

import android.content.Context
import org.uijl.lockchess.game.GameCodec
import org.uijl.lockchess.game.SavedGame

/** Small private on-device store; no network or account is involved. */
class SaveStore(context: Context) {
    private val preferences = context.getSharedPreferences("lockchess-save", Context.MODE_PRIVATE)

    fun save(game: SavedGame) {
        preferences.edit().putString(KEY, GameCodec.encode(game)).apply()
    }

    fun load(): SavedGame? {
        val raw = preferences.getString(KEY, null) ?: return null
        return GameCodec.decode(raw)
    }

    fun clear() {
        preferences.edit().remove(KEY).apply()
    }

    companion object {
        private const val KEY = "current-game-v1"
    }
}
