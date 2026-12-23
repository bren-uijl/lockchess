package org.uijl.lockchess.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import java.util.Locale
import org.uijl.lockchess.game.ClockPreset
import org.uijl.lockchess.game.GameUiState
import org.uijl.lockchess.game.PlayerColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockChessApp(
    viewModel: LockChessViewModel,
    onShowWhenLocked: () -> Unit,
    onLockNow: () -> Unit,
    onUnlock: () -> Unit,
    onHideOverlay: () -> Unit = {}
) {
    val state by viewModel.state
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { TopAppBar(title = { Text("LockChess") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = state.message,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClockCard(
                    label = "Zwart",
                    millis = state.blackClockMillis,
                    untimed = state.untimed,
                    active = state.turn == PlayerColor.BLACK && state.clockRunning,
                    modifier = Modifier.weight(1f)
                )
                ClockCard(
                    label = "Wit",
                    millis = state.whiteClockMillis,
                    untimed = state.untimed,
                    active = state.turn == PlayerColor.WHITE && state.clockRunning,
                    modifier = Modifier.weight(1f)
                )
            }

            ChessBoard(state = state, onSquareTapped = viewModel::onSquareTapped)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = viewModel::undo,
                    enabled = state.canUndo,
                    modifier = Modifier.weight(1f)
                ) { Text("Zet terug") }
                OutlinedButton(
                    onClick = { viewModel.showResignDialog(true) },
                    modifier = Modifier.weight(1f)
                ) { Text("Opgeven") }
            }

            Text("Zetten (SAN)", style = MaterialTheme.typography.titleSmall)
            SanMoveList(state)

            Text("Nieuwe partij en klok", style = MaterialTheme.typography.titleSmall)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClockPreset.PRESETS.forEach { preset ->
                    if (preset.id == state.presetId) {
                        Button(onClick = { viewModel.newGame(preset.id) }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text(preset.label)
                        }
                    } else {
                        OutlinedButton(onClick = { viewModel.newGame(preset.id) }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text(preset.label)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = viewModel::saveFromUser, modifier = Modifier.weight(1f)) { Text("Opslaan") }
                OutlinedButton(onClick = viewModel::restoreFromUser, modifier = Modifier.weight(1f)) { Text("Herstellen") }
            }

            Text("Overlay en vergrendelen (alleen op eigen tik)", style = MaterialTheme.typography.titleSmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onShowWhenLocked, modifier = Modifier.weight(1f)) { Text("Overlay toon") }
                OutlinedButton(onClick = onHideOverlay, modifier = Modifier.weight(1f)) { Text("Overlay uit") }
            }
            OutlinedButton(onClick = onLockNow, modifier = Modifier.fillMaxWidth()) { Text("Vergrendel") }
            OutlinedButton(onClick = onUnlock, modifier = Modifier.fillMaxWidth()) { Text("Ontgrendel via systeem") }
            Text(
                text = "Overlay toon gebruikt een echte accessibility-overlay. Schakel LockChess eenmalig in bij Toegankelijkheid. Android blijft vergrendeld; je PIN, patroon of wachtwoord wordt niet omzeild.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (state.promotionMoves.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPromotion,
            title = { Text("Kies promotiestuk") },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.promotionMoves.map { it.promotion }.distinct().forEach { piece ->
                        TextButton(onClick = { viewModel.onPromotionSelected(piece) }) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(piece.fanSymbol, fontSize = 30.sp)
                                Text(promotionName(piece))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissPromotion) { Text("Annuleer") }
            }
        )
    }

    if (state.showResignDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.showResignDialog(false) },
            title = { Text("Partij opgeven") },
            text = { Text("Welke speler geeft op? Terugzetten is daarna niet meer mogelijk.") },
            confirmButton = {
                Row {
                    TextButton(onClick = { viewModel.resign(PlayerColor.WHITE) }) { Text("Wit") }
                    TextButton(onClick = { viewModel.resign(PlayerColor.BLACK) }) { Text("Zwart") }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.showResignDialog(false) }) { Text("Annuleer") }
            }
        )
    }
}

@Composable
private fun ClockCard(label: String, millis: Long, untimed: Boolean, active: Boolean, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = if (untimed) "∞" else formatClock(millis),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SanMoveList(state: GameUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (state.sanList.isEmpty()) {
                Text("Nog geen zetten", style = MaterialTheme.typography.bodySmall)
            } else {
                state.sanList.chunked(2).forEachIndexed { index, pair ->
                    Text(
                        text = "${index + 1}. ${pair.joinToString("  ")}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

private fun formatClock(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
    return String.format(Locale.getDefault(), "%d:%02d", seconds / 60L, seconds % 60L)
}

private fun promotionName(piece: Piece): String = when (piece.pieceType) {
    PieceType.QUEEN -> "Dame"
    PieceType.ROOK -> "Toren"
    PieceType.BISHOP -> "Loper"
    PieceType.KNIGHT -> "Paard"
    else -> "Stuk"
}
