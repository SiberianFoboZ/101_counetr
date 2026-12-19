package com.counter.game.engine

import com.counter.game.data.entity.CardDefinitionEntity
import com.counter.game.data.entity.RuleEntity
import com.counter.game.data.entity.SettingsEntity
import com.counter.game.data.entity.RoundCardEntity

/**
 * Карты игрока в одном раунде. Удобно для тестов и движка — без зависимости от Room-DAO.
 */
data class RoundHand(
    val cards: List<RoundCardEntity>,
)

/**
 * Контекст для [RuleEngine]: всё, что нужно для одного раунда одного игрока.
 */
data class RuleContext(
    val settings: SettingsEntity,
    val cardDefs: Map<String, CardDefinitionEntity>,
    val hand: RoundHand,
    /**
     * Итоговый счёт игрока до раунда. Используется FINAL_ADJUSTMENT правилами.
     * Если не передано — считается 0 (полезно для превью в редакторе правил).
     */
    val totalScoreBeforeRound: Int = 0,
)

/**
 * Возвращает deltaScore (может быть отрицательным).
 */
class RuleEngine {
    fun prepare(rules: List<RuleEntity>) = rules.filter { it.enabled }
        .sortedByDescending { it.priority }
        .map { rule ->
            rule to requireNotNull(RuleDefinition.parseOrNull(rule.definitionJson)) {
                "Проверьте правило «${rule.name}» в настройках"
            }
        }

    /**
     * Алгоритм по ТЗ, раздел 2.6:
     * 1) сортируем включённые правила по priority DESC;
     * 2) для каждого правила: проверяем match.nominal, match.suit, match.condition;
     * 3) применяем then или else, домножая base_value на card_count;
     * 4) складываем всё в deltaScore.
     */
    fun compute(rules: List<RuleEntity>, ctx: RuleContext): Int {
        val sortedParsed = rules
            .filter { it.enabled }
            .mapNotNull { rule ->
                val def = RuleDefinition.parseOrNull(rule.definitionJson) ?: return@mapNotNull null
                rule to def
            }
            .sortedByDescending { it.first.priority }
        return computeWith(sortedParsed, ctx)
    }

    /**
     * Перегрузка, принимающая уже распарсенные и отсортированные правила. Используется
     * для пакетного применения правил (например, в [GamesRepository.saveRound]), чтобы
     * не парсить JSON по 12×N раз.
     */
    fun computeWith(
        parsedRules: List<Pair<RuleEntity, RuleDefinition.Rule>>,
        ctx: RuleContext,
    ): Int {
        // Фаза 1: per-card правила.
        var rawDelta = 0
        val perCard = parsedRules.filter { it.second.kind == RuleDefinition.Kind.PER_CARD }
        for ((rule, def) in perCard) {
            val handCount = ctx.hand.cards.filter { it.cardCode == rule.appliesToCard }
                .sumOf { it.count }
            if (handCount == 0) continue

            val cardDef = ctx.cardDefs[rule.appliesToCard] ?: continue
            val suitFromCode = suitOf(rule.appliesToCard)

            val nominalOk = when (val n = def.match.nominal) {
                RuleDefinition.NominalPredicate.Any -> true
                is RuleDefinition.NominalPredicate.Eq -> n.value == cardDef.baseValue
                is RuleDefinition.NominalPredicate.Ne -> n.value != cardDef.baseValue
                is RuleDefinition.NominalPredicate.In -> cardDef.baseValue in n.values
            }
            if (!nominalOk) continue

            val suitOk = when (def.match.suit) {
                RuleDefinition.SuitPredicate.ANY -> true
                RuleDefinition.SuitPredicate.SPADES -> suitFromCode == "spades"
                RuleDefinition.SuitPredicate.HEARTS -> suitFromCode == "hearts"
                RuleDefinition.SuitPredicate.DIAMONDS -> suitFromCode == "diamonds"
                RuleDefinition.SuitPredicate.CLUBS -> suitFromCode == "clubs"
                RuleDefinition.SuitPredicate.RED -> suitFromCode in setOf("hearts", "diamonds")
                RuleDefinition.SuitPredicate.BLACK -> suitFromCode in setOf("spades", "clubs")
                RuleDefinition.SuitPredicate.NON_SPADES -> suitFromCode != null && suitFromCode != "spades"
            }
            if (!suitOk) continue

            val condOk = def.match.condition?.let { c ->
                val l = resolveOperand(c.left, ctx, appliesTo = rule.appliesToCard, roundDelta = rawDelta)
                val r = resolveOperand(c.right, ctx, appliesTo = rule.appliesToCard, roundDelta = rawDelta)
                compare(c.op, l, r)
            } ?: true

            val action = if (condOk) def.then else def.elseAction
            val value = resolveAction(action, ctx, rule.appliesToCard, handCount)
            rawDelta += value
        }

        // Фаза 2: итоговые корректировки, включая сброс при точном попадании в лимит.
        return rawDelta + computeFinalAdjustments(parsedRules, ctx, rawDelta)
    }

    /**
     * Дельта раунда в ручном режиме ввода: карт нет, поэтому per-card правила не
     * применяются, но финальные корректировки (обнуление при 101 и т.п.) — применяются.
     * Итоговый счёт игрока считается так же, как в режиме карт: счёт до раунда
     * плюс введённая дельта.
     */
    fun computeManual(
        rules: List<RuleEntity>,
        ctx: RuleContext,
        manualDelta: Int,
    ): Int {
        val parsed = rules
            .filter { it.enabled }
            .mapNotNull { rule ->
                val def = RuleDefinition.parseOrNull(rule.definitionJson) ?: return@mapNotNull null
                rule to def
            }
            .sortedByDescending { it.first.priority }
        return computeManualWith(parsed, ctx, manualDelta)
    }

    /**
     * Дельта раунда в ручном режиме ввода: карт нет, поэтому per-card правила не
     * применяются, но финальные корректировки (обнуление при 101 и т.п.) — применяются.
     * Итоговый счёт игрока считается так же, как в режиме карт: счёт до раунда
     * плюс введённая дельта.
     */
    fun computeManualWith(
        parsedRules: List<Pair<RuleEntity, RuleDefinition.Rule>>,
        ctx: RuleContext,
        manualDelta: Int,
    ): Int = manualDelta + computeFinalAdjustments(parsedRules, ctx, manualDelta)

    /**
     * Только финальные корректировки (FINAL_ADJUSTMENT), без per-card фазы.
     *
     * @param roundDelta дельта раунда до корректировок; итог игрока для условия —
     *   это `ctx.totalScoreBeforeRound + roundDelta`.
     */
    private fun computeFinalAdjustments(
        parsedRules: List<Pair<RuleEntity, RuleDefinition.Rule>>,
        ctx: RuleContext,
        roundDelta: Int,
    ): Int {
        val totalAfter = ctx.totalScoreBeforeRound + roundDelta
        val finalAdjustments = parsedRules.filter { it.second.kind == RuleDefinition.Kind.FINAL_ADJUSTMENT }
        var finalDelta = 0
        for ((_, def) in finalAdjustments) {
            val condOk = def.match.condition?.let { c ->
                val l = resolveOperand(c.left, ctx, appliesTo = null, totalOverride = totalAfter, roundDelta = roundDelta)
                val r = resolveOperand(c.right, ctx, appliesTo = null, totalOverride = totalAfter, roundDelta = roundDelta)
                compare(c.op, l, r)
            } ?: true
            // Финальные правила: без аплиса и без карточной арифметики. Просто then.
            if (!condOk) continue
            val value = resolveFinalAction(def.then, totalAfter)
            finalDelta += value
        }
        return finalDelta
    }

    private fun resolveFinalAction(action: RuleDefinition.Action, totalAfter: Int): Int =
        when (action) {
            is RuleDefinition.Action.Const -> action.value
            RuleDefinition.Action.BaseValue -> 0
            is RuleDefinition.Action.Setting -> 0
            RuleDefinition.Action.SubtractTotal -> -totalAfter
        }

    private fun resolveOperand(
        op: RuleDefinition.Operand,
        ctx: RuleContext,
        appliesTo: String?,
        roundDelta: Int,
        totalOverride: Int? = null,
    ): Int = when (op) {
        is RuleDefinition.Operand.Const -> op.value
        RuleDefinition.Operand.ThresholdScore -> ctx.settings.thresholdScore
        RuleDefinition.Operand.CardCount -> {
            val code = appliesTo ?: return 0
            ctx.hand.cards.filter { it.cardCode == code }.sumOf { it.count }
        }
        RuleDefinition.Operand.RoundDeltaSoFar -> roundDelta
        RuleDefinition.Operand.DistinctCardCodes -> ctx.hand.cards
            .filter { it.count > 0 }
            .map { it.cardCode }
            .distinct()
            .size
        RuleDefinition.Operand.TotalScore -> totalOverride
            ?: (ctx.totalScoreBeforeRound)
    }

    private fun resolveAction(
        action: RuleDefinition.Action,
        ctx: RuleContext,
        appliesTo: String,
        cardCount: Int,
    ): Int = when (action) {
        is RuleDefinition.Action.Const -> action.value
        RuleDefinition.Action.BaseValue -> {
            val def = ctx.cardDefs[appliesTo] ?: return 0
            def.baseValue * cardCount
        }
        is RuleDefinition.Action.Setting -> when (action.key) {
            "queen_value" -> ctx.settings.queenValue
            "queen_spades_value" -> ctx.settings.queenSpadesValue
            "king_value" -> ctx.settings.kingValue
            "threshold_score" -> ctx.settings.thresholdScore
            else -> 0
        }
        RuleDefinition.Action.SubtractTotal -> 0 // только в final-adjustment
    }

    private fun compare(op: RuleDefinition.Op, l: Int, r: Int): Boolean = when (op) {
        RuleDefinition.Op.EQ -> l == r
        RuleDefinition.Op.NE -> l != r
        RuleDefinition.Op.LT -> l < r
        RuleDefinition.Op.LE -> l <= r
        RuleDefinition.Op.GT -> l > r
        RuleDefinition.Op.GE -> l >= r
    }

    private fun suitOf(code: String): String? = when {
        code.endsWith("_spades") -> "spades"
        code.endsWith("_hearts") -> "hearts"
        code.endsWith("_diamonds") -> "diamonds"
        code.endsWith("_clubs") -> "clubs"
        else -> null
    }
}
