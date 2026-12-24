package org.uijl.lockchess.ui

import android.app.Application
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.uijl.lockchess.game.ClockPreset
import org.uijl.lockchess.game.GameController
import org.uijl.lockchess.game.GameStatus
import org.uijl.lockchess.game.GameUiState
import org.uijl.lockchess.game.PlayerColor
import org.uijl.lockchess.storage.SaveStore

class LockChessViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SaveStore(application)
    private val controller = GameController()
    private val mutableState = mutableStateOf(GameUiState())
    val state: State<GameUiState> = mutableState
    private val mutableLockNotice = mutableStateOf<String?>(null)
    val lockNotice: State<String?> = mutableLockNotice
    private var notice: String? = null

    fun setLockNotice(message: String) {
        mutableLockNotice.value = message
    }

    init {
        controller.newGame(ClockPreset.UNTIMED, now())
        val restored = try {
            store.load()?.let {
                controller.restore(it, now())
                true
            } ?: false
        } catch (error: Exception) {
            notice = "Opgeslagen spel kon niet worden geverifieerd: ${error.message}"
            false
        }
        if (restored) notice = "Spel hersteld; alle zetten en SAN zijn geverifieerd"
        refresh()
        viewModelScope.launch {
            while (true) {
                delay(250L)
                tickClock()
            }
        }
    }

    fun onSquareTapped(square: Square) {
        val current = mutableState.value
        if (current.promotionMoves.isNotEmpty() || current.showResignDialog) return
        val engine = controller.engine
        if (engine.status != GameStatus.ONGOING) return
        val selected = current.selected
        if (selected != null) {
            val candidates = engine.legalMoves().filter { it.from == selected && it.to == square }
            if (candidates.isNotEmpty()) {
                if (candidates.size > 1) {
                    mutableState.value = current.copy(promotionMoves = candidates)
                    refresh()
                } else {
                    play(candidates.first())
                }
                return
            }
        }
        val piece = engine.pieceAt(square)
        val newSelection = if (piece != Piece.NONE && PlayerColor.fromSide(piece.pieceSide) == engine.sideToMove) {
            square
        } else {
            null
        }
        mutableState.value = current.copy(selected = newSelection, promotionMoves = emptyList())
        refresh()
    }

    fun onPromotionSelected(piece: Piece) {
        val move = mutableState.value.promotionMoves.firstOrNull { it.promotion == piece } ?: return
        play(move)
    }

    fun dismissPromotion() {
        mutableState.value = mutableState.value.copy(promotionMoves = emptyList())
        refresh()
    }

    fun undo() {
        val undone = controller.undo(now())
        notice = if (undone) "Laatste halve zet teruggezet" else "Terugzetten is na timeout of opgeven niet toegestaan"
        mutableState.value = mutableState.value.copy(selected = null, promotionMoves = emptyList())
        refresh()
        saveSilently()
    }

    fun showResignDialog(show: Boolean) {
        mutableState.value = mutableState.value.copy(showResignDialog = show)
    }

    fun resign(color: PlayerColor) {
        controller.resign(color, now())
        notice = "${colorName(color)} geeft op"
        mutableState.value = mutableState.value.copy(showResignDialog = false, selected = null)
        refresh()
        saveSilently()
    }

    fun newGame(presetId: String) {
        controller.newGame(ClockPreset.byId(presetId), now())
        notice = "Nieuw spel gestart"
        mutableState.value = GameUiState()
        refresh()
        saveSilently()
    }

    fun saveFromUser() {
        saveSilently()
        notice = "Spel opgeslagen"
        refresh()
    }

    fun restoreFromUser() {
        try {
            val saved = store.load() ?: throw IllegalArgumentException("Er is geen opgeslagen spel")
            controller.restore(saved, now())
            notice = "Spel hersteld; alle zetten en SAN zijn geverifieerd"
        } catch (error: Exception) {
            notice = "Herstellen mislukt: ${error.message}"
        }
        mutableState.value = mutableState.value.copy(selected = null, promotionMoves = emptyList())
        refresh()
    }

    fun saveSilently() {
        try {
            store.save(controller.save(now()))
        } catch (_: Exception) {
            // The UI remains usable if private storage is temporarily unavailable.
        }
    }

    private fun play(move: Move) {
        val record = controller.play(move, now())
        notice = if (record == null) "De klok is verlopen" else "Zet gespeeld: ${record.san}"
        mutableState.value = mutableState.value.copy(selected = null, promotionMoves = emptyList())
        refresh()
        saveSilently()
    }

    private fun tickClock() {
        val oldStatus = controller.engine.status
        controller.tick(now())
        if (oldStatus != controller.engine.status) {
            notice = statusText()
            saveSilently()
        }
        refresh()
    }

    private fun refresh() {
        val engine = controller.engine
        val old = mutableState.value
        val selected = old.selected
        val legal = if (selected == null) emptyList() else engine.legalMovesFrom(selected)
        mutableState.value = GameUiState(
            pieces = engine.pieceViews(),
            turn = engine.sideToMove,
            selected = selected,
            legalMoves = legal,
            lastMove = engine.lastMove,
            checkSquare = engine.checkSquare(),
            sanList = engine.sans,
            status = engine.status,
            winner = engine.winner,
            whiteClockMillis = controller.clock.whiteMillis,
            blackClockMillis = controller.clock.blackMillis,
            clockRunning = controller.clock.running,
            untimed = controller.clock.untimed,
            presetId = controller.preset.id,
            canUndo = engine.canUndo,
            message = notice ?: statusText(),
            promotionMoves = old.promotionMoves,
            showResignDialog = old.showResignDialog
        )
    }

    private fun statusText(): String {
        val engine = controller.engine
        val turn = colorName(engine.sideToMove)
        val winner = engine.winner?.let(::colorName)
        return when (engine.status) {
            GameStatus.ONGOING -> if (engine.isInCheck()) "$turn staat schaak" else "$turn is aan zet"
            GameStatus.CHECKMATE -> "Schaakmat. $winner wint"
            GameStatus.STALEMATE -> "Pat. Remise"
            GameStatus.DRAW -> "Remise"
            GameStatus.TIMEOUT -> "Tijd verstreken. $winner wint"
            GameStatus.RESIGNED -> "$winner wint door opgeven"
        }
    }

    private fun colorName(color: PlayerColor): String = if (color == PlayerColor.WHITE) "Wit" else "Zwart"

    private fun now(): Long = System.currentTimeMillis()

    override fun onCleared() {
        saveSilently()
        super.onCleared()
    }

    companion object {
        // The Activity and the accessibility overlay must edit the same game,
        // not two independent ViewModels with different boards and clocks.
        private val sharedStore = ViewModelStore()

        fun get(application: Application): LockChessViewModel {
            val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(application)
            return ViewModelProvider(sharedStore, factory).get(LockChessViewModel::class.java)
        }
    }
}
