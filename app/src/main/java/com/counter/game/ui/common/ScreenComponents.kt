package com.counter.game.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, subtitle: String? = null) {
    val colors = MaterialTheme.colorScheme
    TopAppBar(
        title = {
            Column {
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium)
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", Modifier.size(28.dp))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.surface,
            navigationIconContentColor = colors.onSurface,
            titleContentColor = colors.onSurface,
        ),
    )
}

@Composable
fun ActionBar(
    label: String,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    cancel: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(shadowElevation = 4.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (cancel != null) {
                OutlinedButton(onClick = cancel, modifier = Modifier.heightIn(min = 56.dp)) { Text("Отмена") }
            }
            Button(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp))
                Text(label, fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outline),
    ) {
        Column(content = content)
    }
}

@Composable
fun EmptyListMessage(icon: ImageVector, message: String) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f))
        Spacer(Modifier.height(12.dp))
        Text(message, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun ScoreChange(delta: Int, modifier: Modifier = Modifier) {
    val color = when {
        delta > 0 -> Color(0xFFAD243B)
        delta < 0 -> Color(0xFF116448)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val background = when {
        delta > 0 -> Color(0xFFFFE9ED)
        delta < 0 -> Color(0xFFE4F5EC)
        else -> color.copy(alpha = 0.08f)
    }
    Text(
        if (delta > 0) "+$delta" else delta.toString().replace('-', '−'),
        color = color,
        fontWeight = FontWeight.Bold,
        modifier = modifier.background(background, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
fun MenuAction(
    title: String,
    icon: ImageVector,
    subtitle: String? = null,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (primary) colors.primary else colors.surface,
        contentColor = if (primary) colors.onPrimary else colors.onSurface,
        border = if (primary) null else BorderStroke(1.dp, colors.outline),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (primary) 76.dp else 64.dp)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, null, Modifier.size(28.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}
