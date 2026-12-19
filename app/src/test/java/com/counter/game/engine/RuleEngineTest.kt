package com.counter.game.engine

import com.counter.game.data.entity.CardDefinitionEntity
import com.counter.game.data.entity.RuleEntity
import com.counter.game.data.entity.SettingsEntity
import com.counter.game.data.entity.RoundCardEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleEngineTest {
    @Test
    fun defaultResetFollowsGameLimitInBothInputModes() {
        val rules = com.counter.game.data.db.DatabaseSeeder.RulesSeed.rows.map {
            rule(it.name, it.appliesToCard, it.priority, it.definitionJson)
        }
        val engine = RuleEngine()
        val prepared = engine.prepare(rules)
        val reset = rules.single { it.appliesToCard == "_final" }
        val form = requireNotNull(RuleSerializer.decode(reset.definitionJson))
        val edited = reset.copy(definitionJson = RuleSerializer.encode(form))
        for (limit in listOf(51, 101, 201)) {
            for (total in listOf(limit - 1, limit, limit + 1, 101)) {
                val ctx = RuleContext(settings.copy(thresholdScore = limit), cardDefs, handOf("6" to 1), total - 6)
                val expected = if (total == limit) 6 - limit else 6
                assertEquals(expected, engine.computeWith(prepared, ctx))
                assertEquals(expected, engine.computeManualWith(prepared, ctx, 6))
                assertEquals(expected, engine.computeManual(listOf(edited), ctx, 6))
            }
        }
    }


    @Test
    fun accumulatedDeltaWorksInBothPhases() {
        val base = rule("base", "6", 20, """
            {"version":2,"match":{"nominal":{"op":"any"},"suit":"any"},
             "then":{"type":"base_value"},"else":{"type":"const","value":0}}
        """)
        val bonus = rule("bonus", "6", 10, """
            {"version":2,"match":{"nominal":{"op":"any"},"suit":"any",
             "condition":{"op":"==","left":"round_delta_so_far","right":{"type":"const","value":6}}},
             "then":{"type":"const","value":3},"else":{"type":"const","value":0}}
        """)
        val ctx = RuleContext(settings, cardDefs, handOf("6" to 1))
        val engine = RuleEngine()
        assertEquals(9, engine.computeWith(engine.prepare(listOf(bonus, base)), ctx))
        val final = bonus.copy(definitionJson = bonus.definitionJson.replace(
            "{", """{"kind":"final_adjustment",""",
        ))
        assertEquals(9, engine.computeManualWith(engine.prepare(listOf(final)), ctx, 6))
    }

    @Test(expected = IllegalArgumentException::class)
    fun malformedEnabledRuleBlocksScoring() {
        RuleEngine().prepare(listOf(rule("invalid", "6", 0, "{")))
    }


    private val cardDefs: Map<String, CardDefinitionEntity> = listOf(
        CardDefinitionEntity(code = "6", label = "6", baseValue = 6, isFace = false),
        CardDefinitionEntity(code = "9", label = "9", baseValue = 0, isFace = false),
        CardDefinitionEntity(code = "J", label = "Валет", baseValue = 2, isFace = true),
        CardDefinitionEntity(code = "A", label = "Туз", baseValue = 11, isFace = true),
        CardDefinitionEntity(code = "Q_hearts", label = "Дама ♥", baseValue = 3, isFace = true),
        CardDefinitionEntity(code = "Q_diamonds", label = "Дама ♦", baseValue = 3, isFace = true),
        CardDefinitionEntity(code = "Q_clubs", label = "Дама ♣", baseValue = 3, isFace = true),
        CardDefinitionEntity(code = "Q_spades", label = "Дама ♠", baseValue = 3, isFace = true),
        CardDefinitionEntity(code = "K_hearts", label = "Король ♥", baseValue = 4, isFace = true),
        CardDefinitionEntity(code = "K_diamonds", label = "Король ♦", baseValue = 4, isFace = true),
        CardDefinitionEntity(code = "K_clubs", label = "Король ♣", baseValue = 4, isFace = true),
        CardDefinitionEntity(code = "K_spades", label = "Король ♠", baseValue = 4, isFace = true),
    ).associateBy { it.code }

    private val settings = SettingsEntity(queenValue = 3, queenSpadesValue = 25, kingValue = 4)

    private fun rule(name: String, code: String, priority: Int, json: String) = RuleEntity(
        name = name,
        appliesToCard = code,
        priority = priority,
        enabled = true,
        definitionJson = json,
    )

    @Test
    fun `king of spades as only card in hand costs 50`() {
        // «Единственная карта в руке» = distinct_card_codes == 1.
        val rules = listOf(
            rule("Король пик", "K_spades", 100, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"spades",
                             "condition": {"op":"==","left":"distinct_card_codes","right":{"type":"const","value":1}} },
                  "then": {"type":"const","value":50},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf("K_spades" to 1))
        assertEquals(50, RuleEngine().compute(rules, ctx))
    }

    @Test
    fun `king of spades alongside other cards costs base value`() {
        // Несколько разных карт → distinct_card_codes > 1 → base_value (=4).
        val rules = listOf(
            rule("Король пик", "K_spades", 100, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"spades",
                             "condition": {"op":"==","left":"distinct_card_codes","right":{"type":"const","value":1}} },
                  "then": {"type":"const","value":50},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf("K_spades" to 1, "J" to 1))
        assertEquals(4, RuleEngine().compute(rules, ctx))
    }

    @Test
    fun `queen of spades as only card in hand costs 40`() {
        val rules = listOf(
            rule("Дама пик", "Q_spades", 90, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"spades",
                             "condition": {"op":"==","left":"distinct_card_codes","right":{"type":"const","value":1}} },
                  "then": {"type":"const","value":40},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf("Q_spades" to 1))
        assertEquals(40, RuleEngine().compute(rules, ctx))
    }

    @Test
    fun `queen of spades alongside other cards costs base value`() {
        val rules = listOf(
            rule("Дама пик", "Q_spades", 90, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"spades",
                             "condition": {"op":"==","left":"distinct_card_codes","right":{"type":"const","value":1}} },
                  "then": {"type":"const","value":40},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf("Q_spades" to 1, "J" to 1))
        assertEquals(3, RuleEngine().compute(rules, ctx))
    }

    @Test
    fun `queen of hearts scales with card count`() {
        // Базовая дама = base_value * card_count.
        val rules = listOf(
            rule("Дама", "Q_hearts", 50, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"non_spades" },
                  "then": {"type":"base_value"},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf("Q_hearts" to 3))
        assertEquals(9, RuleEngine().compute(rules, ctx))
    }

    @Test
    fun `queen of spades with two of them costs 40`() {
        // Q_spades × 2 в руке без других карт → distinct_card_codes == 1 → +40.
        // «Единственная карта в руке» = единственный уникальный код.
        val rules = listOf(
            rule("Дама пик", "Q_spades", 90, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"spades",
                             "condition": {"op":"==","left":"distinct_card_codes","right":{"type":"const","value":1}} },
                  "then": {"type":"const","value":40},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf("Q_spades" to 2))
        assertEquals(40, RuleEngine().compute(rules, ctx))
    }

    @Test
    fun `basic card 9 contributes 0`() {
        val rules = listOf(
            rule("Базовая: 9", "9", 10, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"any" },
                  "then": {"type":"base_value"},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf("9" to 5))
        assertEquals(0, RuleEngine().compute(rules, ctx))
    }

    @Test
    fun `two aces give 22`() {
        val rules = listOf(
            rule("Базовая: Туз", "A", 10, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"any" },
                  "then": {"type":"base_value"},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf("A" to 2))
        assertEquals(22, RuleEngine().compute(rules, ctx))
    }

    @Test
    fun `empty hand contributes 0`() {
        val rules = listOf(
            rule("Базовая: 6", "6", 10, """
                { "version": 2,
                  "match": { "nominal": {"op":"any"}, "suit":"any" },
                  "then": {"type":"base_value"},
                  "else": {"type":"base_value"} }
            """.trimIndent()),
        )
        val ctx = RuleContext(settings = settings, cardDefs = cardDefs, hand = handOf())
        assertEquals(0, RuleEngine().compute(rules, ctx))
    }

    private fun handOf(vararg pairs: Pair<String, Int>): RoundHand {
        return RoundHand(
            cards = pairs.map { (code, count) ->
                RoundCardEntity(roundEntryId = 1L, cardCode = code, count = count)
            },
        )
    }

    @Test
    fun `final adjustment subtracts total when total reaches 101`() {
        // Per-card правило: 1 шестёрка → +6.
        val perCard = rule("Базовая: 6", "6", 10, """
            { "version": 2,
              "match": { "nominal": {"op":"==","value":6}, "suit":"any" },
              "then": {"type":"const","value":6},
              "else": {"type":"const","value":0} }
        """.trimIndent())
        // Final-adjustment: если total >= 101 — вычесть total.
        val finalRule = rule(
            name = "Обнуление при 101",
            code = "_final",
            priority = 200,
            json = """
                { "version": 2,
                  "kind": "final_adjustment",
                  "match": { "nominal": {"op":"any"}, "suit":"any",
                             "condition": {"op":">=","left":"total_score","right":{"type":"const","value":101}} },
                  "then": {"type":"subtract_total"},
                  "else": {"type":"const","value":0} }
            """.trimIndent(),
        )
        // totalScoreBefore = 100, после +6 от per-card должно быть 106, финал: -106.
        val ctx = RuleContext(
            settings = settings,
            cardDefs = cardDefs,
            hand = handOf("6" to 1),
            totalScoreBeforeRound = 100,
        )
        val delta = RuleEngine().compute(listOf(perCard, finalRule), ctx)
        assertEquals(6 + (-106), delta) // = -100
    }

    @Test
    fun `final adjustment does nothing when total stays below 101`() {
        val finalRule = rule(
            name = "Обнуление при 101",
            code = "_final",
            priority = 200,
            json = """
                { "version": 2,
                  "kind": "final_adjustment",
                  "match": { "nominal": {"op":"any"}, "suit":"any",
                             "condition": {"op":">=","left":"total_score","right":{"type":"const","value":101}} },
                  "then": {"type":"subtract_total"},
                  "else": {"type":"const","value":0} }
            """.trimIndent(),
        )
        val ctx = RuleContext(
            settings = settings,
            cardDefs = cardDefs,
            hand = handOf(),
            totalScoreBeforeRound = 50,
        )
        assertEquals(0, RuleEngine().compute(listOf(finalRule), ctx))
    }

    @Test
    fun `manual mode resets score when total reaches 101`() {
        // Тот же seed-правило, что и в БД: total_score == 101 → delta -101.
        val finalRule = rule(
            name = "Обнуление при 101",
            code = "_final",
            priority = 1000,
            json = """
                { "version": 2,
                  "kind": "final_adjustment",
                  "match": { "nominal": {"op":"any"}, "suit":"any",
                             "condition": {"op":"==","left":"total_score","right":{"type":"const","value":101}} },
                  "then": {"type":"const","value":-101},
                  "else": {"type":"base_value"} }
            """.trimIndent(),
        )
        // Счёт до раунда 95, вручную введено +6 → итог 101 → обнуление.
        val ctx = RuleContext(
            settings = settings,
            cardDefs = cardDefs,
            hand = handOf(),
            totalScoreBeforeRound = 95,
        )
        assertEquals(6 + (-101), RuleEngine().computeManual(listOf(finalRule), ctx, 6))
    }

    @Test
    fun `manual mode resets score when total passes 101`() {
        // Вариант правила «total_score ≥ 101 → вычесть итог»: игрок перескакивает 101.
        val finalRule = rule(
            name = "Обнуление при 101",
            code = "_final",
            priority = 1000,
            json = """
                { "version": 2,
                  "kind": "final_adjustment",
                  "match": { "nominal": {"op":"any"}, "suit":"any",
                             "condition": {"op":">=","left":"total_score","right":{"type":"const","value":101}} },
                  "then": {"type":"subtract_total"},
                  "else": {"type":"const","value":0} }
            """.trimIndent(),
        )
        val ctx = RuleContext(
            settings = settings,
            cardDefs = cardDefs,
            hand = handOf(),
            totalScoreBeforeRound = 95,
        )
        // 95 + 10 = 105 → вычитаем весь итог: 10 - 105 = -95.
        assertEquals(10 + (-105), RuleEngine().computeManual(listOf(finalRule), ctx, 10))
    }

    @Test
    fun `manual mode keeps delta when total stays below 101`() {
        val finalRule = rule(
            name = "Обнуление при 101",
            code = "_final",
            priority = 1000,
            json = """
                { "version": 2,
                  "kind": "final_adjustment",
                  "match": { "nominal": {"op":"any"}, "suit":"any",
                             "condition": {"op":"==","left":"total_score","right":{"type":"const","value":101}} },
                  "then": {"type":"const","value":-101},
                  "else": {"type":"base_value"} }
            """.trimIndent(),
        )
        val ctx = RuleContext(
            settings = settings,
            cardDefs = cardDefs,
            hand = handOf(),
            totalScoreBeforeRound = 50,
        )
        assertEquals(6, RuleEngine().computeManual(listOf(finalRule), ctx, 6))
    }

    @Test
    fun `manual mode ignores per card rules`() {
        // В ручном режиме карт нет: per-card правила не применяются, берётся только
        // введённая дельта. Даже если в контексте лежит рука, её номиналы не учитываются.
        val perCard = rule("Базовая: 6", "6", 10, """
            { "version": 2,
              "match": { "nominal": {"op":"any"}, "suit":"any" },
              "then": {"type":"base_value"},
              "else": {"type":"base_value"} }
        """.trimIndent())
        val ctx = RuleContext(
            settings = settings,
            cardDefs = cardDefs,
            hand = handOf("6" to 1),
            totalScoreBeforeRound = 50,
        )
        assertEquals(6, RuleEngine().computeManual(listOf(perCard), ctx, 6))
    }
}
