package net.meekorah.skat.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import net.meekorah.skat.logic.GameValueCalculator
import net.meekorah.skat.logic.SeegerScoring
import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Player
import net.meekorah.skat.model.Round
import net.meekorah.skat.model.Suit

/** Screen state for the app. */
enum class Screen { SETUP, TABLE }

class SkatViewModel : ViewModel() {

    // --- Setup state ---
    var playerCount by mutableIntStateOf(3)
        private set
    /** Entered names; blank entries fall back to a localized default in [startGame]. */
    val playerNames = mutableStateListOf("", "", "")

    // --- Game state ---
    var screen by mutableStateOf(Screen.SETUP)
        private set
    val players = mutableStateListOf<Player>()
    val rounds = mutableStateListOf<Round>()
    var dealerIndex by mutableIntStateOf(0)
        private set

    /** Games per table: every player deals 12 times (36 / 48 / 60). */
    val maxRounds: Int get() = playerCount * 12

    // --- Setup actions ---

    fun updatePlayerCount(count: Int) {
        val clamped = count.coerceIn(3, 5)
        playerCount = clamped
        while (playerNames.size < clamped) {
            playerNames.add("")
        }
        while (playerNames.size > clamped) {
            playerNames.removeAt(playerNames.lastIndex)
        }
    }

    fun setPlayerName(index: Int, name: String) {
        if (index in playerNames.indices) {
            playerNames[index] = name
        }
    }

    fun startGame(defaultName: (Int) -> String) {
        players.clear()
        rounds.clear()
        dealerIndex = 0
        for (name in playerNames) {
            players.add(Player(name = name.trim().ifBlank { defaultName(players.size + 1) }))
        }
        screen = Screen.TABLE
    }

    fun backToSetup() {
        screen = Screen.SETUP
    }

    // --- Round entry ---

    /**
     * Returns the indices of players who are actively playing this round
     * (i.e., not the dealer for 4+ player games).
     */
    fun activePlayerIndices(): List<Int> {
        return if (playerCount <= 3) {
            players.indices.toList()
        } else {
            players.indices.filter { it != dealerIndex }
        }
    }

    fun addRound(
        soloistIndex: Int,
        gameType: GameType,
        suit: Suit?,
        sppielen: Int,
        hand: Boolean,
        schneider: Boolean,
        schneiderAngesagt: Boolean,
        schwarz: Boolean,
        schwarzAngesagt: Boolean,
        ouvert: Boolean,
        won: Boolean,
        reizwert: Int
    ) {
        val roundNumber = rounds.size + 1
        val raw = Round(
            number = roundNumber,
            soloistIndex = soloistIndex,
            gameType = gameType,
            suit = suit,
            sppielen = sppielen,
            hand = hand,
            schneider = schneider,
            schneiderAngesagt = schneiderAngesagt,
            schwarz = schwarz,
            schwarzAngesagt = schwarzAngesagt,
            ouvert = ouvert,
            won = won,
            reizwert = reizwert
        )
        val calculated = GameValueCalculator.calculate(raw)
        rounds.add(calculated)

        // Apply Seeger scoring
        val deltas = SeegerScoring.scoreDeltas(calculated, playerCount)
        for (i in players.indices) {
            val player = players[i]
            players[i] = player.copy(scores = player.scores + deltas[i])
        }

        // Advance dealer (rotates for 4+ players)
        if (playerCount >= 4) {
            dealerIndex = (dealerIndex + 1) % playerCount
        }
    }

    /** Preview: calculate game value without committing a round. */
    fun previewGameValue(
        gameType: GameType,
        suit: Suit?,
        sppielen: Int,
        hand: Boolean,
        schneider: Boolean,
        schneiderAngesagt: Boolean,
        schwarz: Boolean,
        schwarzAngesagt: Boolean,
        ouvert: Boolean,
        reizwert: Int
    ): Pair<Int, Boolean> {
        val raw = Round(
            number = 0,
            soloistIndex = 0,
            gameType = gameType,
            suit = suit,
            sppielen = sppielen,
            hand = hand,
            schneider = schneider,
            schneiderAngesagt = schneiderAngesagt,
            schwarz = schwarz,
            schwarzAngesagt = schwarzAngesagt,
            ouvert = ouvert,
            reizwert = reizwert
        )
        val calculated = GameValueCalculator.calculate(raw)
        return calculated.gameValue to calculated.ueberreizt
    }
}
