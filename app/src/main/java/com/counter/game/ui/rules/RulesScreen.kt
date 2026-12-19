package com.counter.game.ui.rules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.counter.game.AppContainer
import com.counter.game.data.entity.RuleEntity
import com.counter.game.engine.RuleSerializer
import com.counter.game.ui.common.*
import com.counter.game.ui.viewModelFactory

@Composable
fun RulesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onEditRule: (Long?) -> Unit,
) {
    val vm: RulesViewModel = viewModel(factory = viewModelFactory(container))
    val state by vm.state.collectAsState()

    Scaffold(
        topBar = { ScreenHeader("Правила подсчёта", onBack) },
        bottomBar = { ActionBar("Новое правило", icon = Icons.Default.Add) { onEditRule(null) } },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.rules.isEmpty()) {
                EmptyListMessage(Icons.AutoMirrored.Filled.Rule, "Правил пока нет")
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.rules, key = { it.id }) { rule ->
                        Panel {
                            Column(
                                Modifier.fillMaxWidth().clickable { onEditRule(rule.id) }.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(rule.name, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                    Icon(Icons.Default.Edit, "Редактировать правило", Modifier.size(22.dp))
                                }
                                val card = state.cardLabels[rule.appliesToCard] ?: rule.appliesToCard
                                Text(remember(rule.definitionJson, card) { ruleSummary(rule, card) },
                                    style = MaterialTheme.typography.bodyMedium)
                                Text("Приоритет ${rule.priority}", style = MaterialTheme.typography.labelLarge)
                            }
                            HorizontalDivider()
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = { vm.movePriority(rule, +1) }, modifier = Modifier.size(52.dp)) {
                                    Icon(Icons.Default.ArrowUpward, "Повысить приоритет")
                                }
                                IconButton(onClick = { vm.movePriority(rule, -1) }, modifier = Modifier.size(52.dp)) {
                                    Icon(Icons.Default.ArrowDownward, "Понизить приоритет")
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { vm.toggleEnabled(rule) },
                                    modifier = Modifier.semantics { contentDescription = "Правило ${rule.name}" },
                                )
                                IconButton(onClick = { vm.requestDelete(rule) }, modifier = Modifier.size(52.dp)) {
                                    Icon(Icons.Default.DeleteOutline, "Удалить правило")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.pendingDelete?.let { rule ->
        ConfirmDialog(
            title = "Удалить правило?",
            text = "Правило «${rule.name}» будет удалено без возможности восстановления.",
            confirmLabel = "Удалить",
            onConfirm = vm::confirmDelete,
            onDismiss = vm::cancelDelete,
        )
    }
}

private fun ruleSummary(rule: RuleEntity, cardLabel: String): String {
    val form = RuleSerializer.decode(rule.definitionJson) ?: return "${cardLabel} · Проверьте параметры правила"
    val parts = mutableListOf<String>()
    parts += if (form.kind == RuleSerializer.Kind.FINAL_ADJUSTMENT) "Итог раунда" else cardLabel

    when (val n = form.nominal) {
        RuleSerializer.NominalForm.AnyNominal -> Unit
        is RuleSerializer.NominalForm.Eq -> parts += "номинал = ${n.value}"
        is RuleSerializer.NominalForm.Ne -> parts += "номинал ≠ ${n.value}"
        is RuleSerializer.NominalForm.In -> parts += "номинал ∈ {${n.values.joinToString(",")}}"
    }
    if (form.suit != RuleSerializer.SuitForm.ANY && !cardLabel.contains(form.suit.label())) {
        parts += form.suit.label()
    }
    form.condition?.let { c ->
        parts += "${c.left.short()} ${c.op.symbol()} ${c.rightLabel()}"
    }
    val then = describeAction(form.then)
    val els = describeAction(form.elseAction)
    val action = if (form.condition == null || then == els || form.kind == RuleSerializer.Kind.FINAL_ADJUSTMENT) {
        "→ $then"
    } else {
        "→ $then, иначе $els"
    }
    return parts.joinToString(" · ") + " " + action
}

private fun describeAction(a: RuleSerializer.ActionForm): String = when (a) {
    is RuleSerializer.ActionForm.Const -> a.value.toString()
    RuleSerializer.ActionForm.BaseValue -> "очки карты × количество"
    is RuleSerializer.ActionForm.Setting -> RuleLabels.settings[a.key]?.label ?: a.key
    RuleSerializer.ActionForm.SubtractTotal -> "вычесть итог"
}

private fun RuleSerializer.SuitForm.label(): String = when (this) {
    RuleSerializer.SuitForm.ANY -> "любая"
    RuleSerializer.SuitForm.SPADES -> "♠"
    RuleSerializer.SuitForm.HEARTS -> "♥"
    RuleSerializer.SuitForm.DIAMONDS -> "♦"
    RuleSerializer.SuitForm.CLUBS -> "♣"
    RuleSerializer.SuitForm.RED -> "красные"
    RuleSerializer.SuitForm.BLACK -> "чёрные"
    RuleSerializer.SuitForm.NON_SPADES -> "не пики"
}

private fun RuleSerializer.OperandForm.short(): String = when (this) {
    RuleSerializer.OperandForm.CARD_COUNT -> "количество"
    RuleSerializer.OperandForm.ROUND_DELTA_SO_FAR -> "начислено"
    RuleSerializer.OperandForm.DISTINCT_CARD_CODES -> "видов карт"
    RuleSerializer.OperandForm.TOTAL_SCORE -> "счёт"
}

private fun RuleSerializer.OpForm.symbol(): String = when (this) {
    RuleSerializer.OpForm.EQ -> "="
    RuleSerializer.OpForm.NE -> "!="
    RuleSerializer.OpForm.LT -> "<"
    RuleSerializer.OpForm.LE -> "<="
    RuleSerializer.OpForm.GT -> ">"
    RuleSerializer.OpForm.GE -> ">="
}
