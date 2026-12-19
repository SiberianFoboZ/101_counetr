package com.counter.game.ui.round

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ink = Color(0xFF172621)
private val red = Color(0xFFB51D39)
private val green = Color(0xFF116448)

@Composable
internal fun DeckCard(
    code: String,
    name: String,
    count: Int,
    available: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val selected = count > 0
    val faded = !available && !selected
    val shape = RoundedCornerShape(10.dp)
    val face = code.endsWith("_hearts")
    val spades = code.endsWith("_spades")
    val title = if (face) (if (code.startsWith("Q")) "Дама" else "Король") + " без пик" else name
    val suit = when {
        spades -> "♠"
        face -> "♥♦♣"
        else -> "♥♦♣♠"
    }
    Surface(
        onClick = onClick,
        enabled = available,
        shape = shape,
        color = when {
            selected -> Color(0xFFE4F5EC)
            faded -> Color(0xFFE8EBE9)
            else -> Color.White
        },
        modifier = modifier.sizeIn(minHeight = 76.dp)
            .border(if (selected) 2.dp else 1.dp, if (selected) green else Color(0xFFBFCBC5), shape)
            .semantics { contentDescription = "$title, выбрано $count" },
    ) {
        Box(Modifier.padding(6.dp)) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    code.substringBefore('_'), color = if (faded) Color.Gray else ink,
                    fontSize = 25.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
                )
                Row {
                    suit.forEach { symbol ->
                        val tint = when {
                            faded -> Color.Gray
                            symbol == '♥' || symbol == '♦' -> red
                            else -> ink
                        }
                        Text("$symbol\uFE0E", color = tint, fontSize = if (spades) 18.sp else 12.sp)
                    }
                }
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).background(green, CircleShape).sizeIn(19.dp, 19.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(count.toString(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
