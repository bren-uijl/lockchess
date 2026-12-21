package org.uijl.lockchess.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.bhlangonijr.chesslib.Square
import org.uijl.lockchess.game.GameUiState

private val LightSquare = Color(0xFFEBEDD3)
private val DarkSquare = Color(0xFF7FA36B)
private val LastMove = Color(0xFFF2CF63)
private val SelectedSquare = Color(0xFFE9A25F)
private val CheckSquare = Color(0xFFE36C5C)

/** A tap board whose orientation follows the side to move automatically. */
@Composable
fun ChessBoard(
    state: GameUiState,
    onSquareTapped: (Square) -> Unit,
    modifier: Modifier = Modifier
) {
    val pieces = state.pieces.associateBy { it.square }
    val destinations = state.legalMoves.map { it.to }.toSet()
    val lastSquares = listOfNotNull(state.lastMove?.from, state.lastMove?.to).toSet()
    Column(modifier = modifier.fillMaxWidth().aspectRatio(1f)) {
        for (displayRow in 0 until 8) {
            Row(modifier = Modifier.weight(1f)) {
                for (displayColumn in 0 until 8) {
                    val rank = if (state.flipped) displayRow else 7 - displayRow
                    val file = if (state.flipped) 7 - displayColumn else displayColumn
                    val square = Square.squareAt(rank * 8 + file)
                    val pieceView = pieces[square]
                    val isLight = (rank + file) % 2 != 0
                    val baseColor = when {
                        state.checkSquare == square -> CheckSquare
                        state.selected == square -> SelectedSquare
                        square in lastSquares -> LastMove
                        else -> if (isLight) LightSquare else DarkSquare
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(baseColor)
                            .then(
                                if (state.selected == square) {
                                    Modifier.border(3.dp, Color(0xFF7B3F00))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSquareTapped(square) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (pieceView != null) {
                            Text(
                                text = pieceView.piece.fanSymbol,
                                color = Color(0xFF17202A),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (square in destinations) {
                            Box(
                                modifier = Modifier
                                    .size(if (pieceView == null) 14.dp else 22.dp)
                                    .background(
                                        color = if (pieceView == null) Color(0x55173F2D) else Color(0x00000000),
                                        shape = CircleShape
                                    )
                                    .then(
                                        if (pieceView != null) {
                                            Modifier.border(3.dp, Color(0x88173F2D), CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .align(Alignment.Center)
                            )
                        }
                    }
                }
            }
        }
    }
}
