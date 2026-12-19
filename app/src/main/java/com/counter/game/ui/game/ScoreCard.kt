package com.counter.game.ui.game

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.counter.game.data.dao.ScoreRow
import com.counter.game.ui.common.ScoreChange
import kotlin.math.roundToInt

internal fun scoreAt(total: Int, delta: Int, progress: Float): Int =
    (total.toDouble() - delta * (1.0 - progress.coerceIn(0f, 1f))).roundToInt()

@Composable
internal fun ScoreCard(player: ScoreRow, threshold: Int, winner: Boolean, progress: Float) {
    val colors = MaterialTheme.colorScheme
    val delta = player.lastDelta
    val score = scoreAt(player.totalScore, delta, progress)
    val out = score > threshold
    val ink = if (out) colors.onSurface.copy(alpha = 0.6f) else colors.onSurface
    Surface(
        color = colors.surface,
        contentColor = ink,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (winner) 2.dp else 1.dp, if (winner) colors.primary else colors.outline),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (winner) Icon(Icons.Default.EmojiEvents, "Победитель")
                Column(Modifier.weight(1f)) {
                    Text(player.displayName, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (out) Text("Выбыл", style = MaterialTheme.typography.labelMedium)
                }
                if (delta != 0) {
                    ScoreChange(delta, Modifier.graphicsLayer {
                        translationY = (1f - progress) * (if (delta > 0) 9.dp.toPx() else -9.dp.toPx())
                    })
                }
                Text(
                    score.toString().replace('-', '−'),
                    modifier = Modifier.widthIn(min = 58.dp),
                    textAlign = TextAlign.End,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                .background(colors.onSurface.copy(alpha = 0.09f))) {
                val fraction = (score.toFloat() / threshold.coerceAtLeast(1)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(ink, RoundedCornerShape(4.dp)))
            }
        }
    }
}
