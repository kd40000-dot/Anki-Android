// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import com.ichi2.anki.libanki.Card
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.Deck
import com.ichi2.anki.libanki.DeckId
import org.json.JSONObject

/** Stable storage identifiers must not depend on enum ordinals or translated labels. */
interface BooleanSetting {
    val key: String
    val defaultValue: Boolean
}

data class EffectiveBooleanSetting(
    val value: Boolean,
    val isOverridden: Boolean,
)

/**
 * Collection-wide defaults and independent per-deck overrides for one settings group.
 *
 * Call within CollectionManager.withCol (or on the collection-owning thread).
 * No shared scheduling preset or scheduler state is modified. An absent key inherits;
 * an explicitly stored false is just as significant as true.
 *
 * Custom deck metadata is written through the native backend, not SQL. Filtered decks
 * use the card's original deck, and cannot acquire their own overrides.
 */
class InheritedBooleanSettings<S : BooleanSetting> internal constructor(
    private val col: Collection,
    private val namespace: String,
) {
    private fun globalValues(): JSONObject = col.config.getObject(namespace, JSONObject())

    private fun deckValues(deck: Deck): JSONObject = deck.optJSONObject(namespace) ?: JSONObject()

    private fun JSONObject.booleanOrNull(setting: S): Boolean? = opt(setting.key) as? Boolean

    fun global(setting: S): Boolean = globalValues().booleanOrNull(setting) ?: setting.defaultValue

    fun setGlobal(

        setting: S,

        value: Boolean,

    ) {
        val values = globalValues()
        if (values.booleanOrNull(setting) == value) return
        values.put(setting.key, value)
        col.config.set(namespace, values)
    }

    fun resetGlobal(setting: S) {
        val values = globalValues()
        if (!values.has(setting.key)) return
        values.remove(setting.key)
        if (values.length() == 0) {
            col.config.remove(namespace)
        } else {
            col.config.set(namespace, values)
        }
    }

    fun forDeck(

        setting: S,

        deckId: DeckId,

    ): EffectiveBooleanSetting {
        val deck = col.decks.getLegacy(deckId)
        val override = deck?.takeIf { it.isNormal }?.let { deckValues(it).booleanOrNull(setting) }
        return EffectiveBooleanSetting(override ?: global(setting), override != null)
    }

    fun snapshot(

        settings: Iterable<S>,

        deckId: DeckId,

    ): Map<S, EffectiveBooleanSetting> {
        val globals = globalValues()
        val overrides =
            col.decks
                .getLegacy(deckId)
                ?.takeIf { it.isNormal }
                ?.let(::deckValues)
        return settings.associateWith { setting ->
            val override = overrides?.booleanOrNull(setting)
            EffectiveBooleanSetting(override ?: globals.booleanOrNull(setting) ?: setting.defaultValue, override != null)
        }
    }

    fun forCard(

        setting: S,

        card: Card,

    ): EffectiveBooleanSetting = forDeck(setting, card.currentDeckId())

    private fun requireNormalDeck(deckId: DeckId): Deck {
        val deck = requireNotNull(col.decks.getLegacy(deckId)) { "Deck does not exist: $deckId" }
        require(deck.isNormal) { "Filtered decks inherit their cards' original deck settings" }
        return deck
    }

    fun setDeckOverride(

        setting: S,

        deckId: DeckId,

        value: Boolean,

    ) {
        val deck = requireNormalDeck(deckId)
        val values = deckValues(deck)
        if (values.booleanOrNull(setting) == value) return
        values.put(setting.key, value)
        deck.put(namespace, values)
        col.decks.updateDict(deck)
    }

    fun resetDeckOverride(

        setting: S,

        deckId: DeckId,

    ) {
        val deck = requireNormalDeck(deckId)
        val values = deckValues(deck)
        if (!values.has(setting.key)) return
        values.remove(setting.key)
        if (values.length() == 0) {
            deck.remove(namespace)
        } else {
            deck.put(namespace, values)
        }
        col.decks.updateDict(deck)
    }

    fun resetAllDeckOverrides(deckId: DeckId) {
        val deck = requireNormalDeck(deckId)
        if (!deck.has(namespace)) return
        deck.remove(namespace)
        col.decks.updateDict(deck)
    }
}
