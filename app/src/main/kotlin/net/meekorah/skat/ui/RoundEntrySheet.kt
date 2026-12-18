package net.meekorah.skat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.meekorah.forma.component.FormaBottomSheet
import net.meekorah.forma.component.FormaExpressiveButton
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaSegmentedOptionRow
import net.meekorah.forma.component.FormaSwitchListItem
import net.meekorah.forma.component.FormaTextField
import net.meekorah.skat.R
import net.meekorah.skat.model.GameType
import net.meekorah.skat.model.Suit
import net.meekorah.skat.viewmodel.SkatViewModel

@Composable
fun RoundEntrySheet(
    viewModel: SkatViewModel,
    onDismiss: () -> Unit
) {
    val activePlayers = viewModel.activePlayerIndices()

    // Round entry state
    var soloistIndex by remember { mutableIntStateOf(activePlayers.first()) }
    var gameType by remember { mutableStateOf(GameType.FARBSPIEL) }
    var suit by remember { mutableStateOf(Suit.KREUZ) }
    var sppielen by remember { mutableIntStateOf(2) }
    var hand by remember { mutableStateOf(false) }
    var schneider by remember { mutableStateOf(false) }
    var schneiderAngesagt by remember { mutableStateOf(false) }
    var schwarz by remember { mutableStateOf(false) }
    var schwarzAngesagt by remember { mutableStateOf(false) }
    var ouvert by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf(true) }
    var reizwertText by remember { mutableStateOf("18") }

    val reizwert by remember { derivedStateOf { reizwertText.toIntOrNull() ?: 18 } }

    // Live game value preview
    val preview by remember {
        derivedStateOf {
            viewModel.previewGameValue(
                gameType = gameType,
                suit = if (gameType == GameType.FARBSPIEL) suit else null,
                sppielen = sppielen,
                hand = hand,
                schneider = schneider,
                schneiderAngesagt = schneiderAngesagt,
                schwarz = schwarz,
                schwarzAngesagt = schwarzAngesagt,
                ouvert = ouvert,
                reizwert = reizwert
            )
        }
    }
    val gameValue = preview.first
    val ueberreizt = preview.second

    FormaBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FormaText(
                text = stringResource(R.string.round_title, viewModel.rounds.size + 1),
                style = FormaDesign.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            // Soloist selection
            FormaExpressiveGroup(title = stringResource(R.string.round_soloist)) {
                item {
                    FormaSegmentedOptionRow(
                        options = activePlayers.map { idx ->
                            viewModel.players[idx].name to idx
                        },
                        selectedValue = soloistIndex,
                        onValueChange = { soloistIndex = it },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Game type
            FormaExpressiveGroup(title = stringResource(R.string.round_game_type)) {
                item {
                    FormaSegmentedOptionRow(
                        options = listOf(
                            stringResource(R.string.game_suit) to 0,
                            stringResource(R.string.game_grand) to 1,
                            stringResource(R.string.game_null) to 2
                        ),
                        selectedValue = when {
                            gameType == GameType.FARBSPIEL -> 0
                            gameType == GameType.GRAND -> 1
                            else -> 2
                        },
                        onValueChange = { v ->
                            gameType = when (v) {
                                0 -> GameType.FARBSPIEL
                                1 -> GameType.GRAND
                                else -> GameType.NULL
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Suit selector (only for Farbspiel)
            if (gameType == GameType.FARBSPIEL) {
                FormaExpressiveGroup(title = stringResource(R.string.round_suit)) {
                    item {
                        FormaSegmentedOptionRow(
                            options = Suit.entries.map { stringResource(it.labelRes) to it.ordinal },
                            selectedValue = suit.ordinal,
                            onValueChange = { suit = Suit.entries[it] },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Null variant selector
            if (gameType.isNull) {
                FormaExpressiveGroup(title = stringResource(R.string.round_null_variant)) {
                    item {
                        FormaSegmentedOptionRow(
                            options = listOf(
                                stringResource(R.string.null_plain) to 0,
                                stringResource(R.string.null_hand) to 1,
                                stringResource(R.string.null_ouvert) to 2,
                                stringResource(R.string.null_ouvert_hand) to 3
                            ),
                            selectedValue = when (gameType) {
                                GameType.NULL -> 0
                                GameType.NULL_HAND -> 1
                                GameType.NULL_OUVERT -> 2
                                GameType.NULL_OUVERT_HAND -> 3
                                else -> 0
                            },
                            onValueChange = { v ->
                                gameType = when (v) {
                                    0 -> GameType.NULL
                                    1 -> GameType.NULL_HAND
                                    2 -> GameType.NULL_OUVERT
                                    3 -> GameType.NULL_OUVERT_HAND
                                    else -> GameType.NULL
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Modifiers for Farbe/Grand
            if (!gameType.isNull) {
                // Spitzen + Spiel
                FormaExpressiveGroup(title = stringResource(R.string.round_factor)) {
                    item {
                        FormaSegmentedOptionRow(
                            options = (2..6).map { "$it" to it },
                            selectedValue = sppielen,
                            onValueChange = { sppielen = it },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                // Game modifiers
                FormaExpressiveGroup(title = stringResource(R.string.round_announcements)) {
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.mod_hand),
                            supporting = stringResource(R.string.mod_hand_desc),
                            checked = hand,
                            onCheckedChange = {
                                hand = it
                                if (!it) {
                                    schneiderAngesagt = false
                                    schwarzAngesagt = false
                                    ouvert = false
                                }
                            }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.mod_schneider),
                            supporting = stringResource(R.string.mod_schneider_desc),
                            checked = schneider,
                            onCheckedChange = {
                                schneider = it
                                if (!it) {
                                    schwarz = false
                                    schwarzAngesagt = false
                                }
                            }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.mod_schneider_announced),
                            checked = schneiderAngesagt,
                            onCheckedChange = {
                                schneiderAngesagt = it
                                if (!it) schwarzAngesagt = false
                            },
                            enabled = hand
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.mod_schwarz),
                            supporting = stringResource(R.string.mod_schwarz_desc),
                            checked = schwarz,
                            onCheckedChange = {
                                schwarz = it
                                if (it) schneider = true
                            }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.mod_schwarz_announced),
                            checked = schwarzAngesagt,
                            onCheckedChange = {
                                schwarzAngesagt = it
                                if (it) schneiderAngesagt = true
                            },
                            enabled = hand
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.mod_ouvert),
                            supporting = stringResource(R.string.mod_ouvert_desc),
                            checked = ouvert,
                            onCheckedChange = { ouvert = it },
                            enabled = hand
                        )
                    }
                }
            }

            // Reizwert
            FormaExpressiveGroup(title = stringResource(R.string.round_bid)) {
                item {
                    FormaTextField(
                        value = reizwertText,
                        onValueChange = { reizwertText = it.filter { c -> c.isDigit() } },
                        label = stringResource(R.string.round_bid),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Result
            FormaExpressiveGroup(title = stringResource(R.string.round_result)) {
                item {
                    FormaSegmentedOptionRow(
                        options = listOf(stringResource(R.string.round_won) to 1, stringResource(R.string.round_lost) to 0),
                        selectedValue = if (won) 1 else 0,
                        onValueChange = { won = it == 1 },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Live game value display
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FormaText(
                    text = stringResource(R.string.round_game_value),
                    style = FormaDesign.typography.titleMedium
                )
                Column(horizontalAlignment = Alignment.End) {
                    FormaText(
                        text = "$gameValue",
                        style = FormaDesign.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (ueberreizt) FormaDesign.colorScheme.error
                        else FormaDesign.colorScheme.primary
                    )
                    if (ueberreizt) {
                        FormaText(
                            text = stringResource(R.string.round_overbid),
                            style = FormaDesign.typography.labelMedium,
                            color = FormaDesign.colorScheme.error
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Confirm button
            FormaExpressiveButton(
                onClick = {
                    viewModel.addRound(
                        soloistIndex = soloistIndex,
                        gameType = gameType,
                        suit = if (gameType == GameType.FARBSPIEL) suit else null,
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
                    onDismiss()
                },
                label = stringResource(R.string.round_confirm),
                icon = Icons.Default.Check,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
