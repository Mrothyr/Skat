package net.meekorah.skat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.FormaSpacing
import net.meekorah.forma.component.FormaExpressiveButton
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaScaffold
import net.meekorah.forma.component.FormaSegmentedOptionRow
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaTextField
import net.meekorah.forma.component.FormaTopAppBar
import net.meekorah.skat.R
import net.meekorah.skat.viewmodel.SkatViewModel

@Composable
fun SetupScreen(viewModel: SkatViewModel) {
    val context = LocalContext.current
    val playerLabel = { n: Int -> context.getString(R.string.player_label, n) }

    FormaScaffold(
        topBar = {
            FormaTopAppBar(
                titleContent = {
                    FormaText(
                        text = stringResource(R.string.setup_title),
                        fontWeight = FontWeight.Bold,
                        style = FormaDesign.typography.titleLarge
                    )
                }
            )
        }
    ) { padding ->
        val labels = List(viewModel.playerCount) { playerLabel(it + 1) }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = FormaSpacing.listContentPadding(),
            verticalArrangement = Arrangement.spacedBy(FormaSpacing.sectionGap())
        ) {
            item {
                FormaExpressiveGroup(title = stringResource(R.string.setup_player_count)) {
                    item {
                        FormaSegmentedOptionRow(
                            options = listOf("3" to 3, "4" to 4, "5" to 5),
                            selectedValue = viewModel.playerCount,
                            onValueChange = { viewModel.updatePlayerCount(it) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            item {
                FormaExpressiveGroup(title = stringResource(R.string.setup_player_names)) {
                    for (i in 0 until viewModel.playerCount) {
                        item(key = "player_$i") {
                            FormaTextField(
                                value = viewModel.playerNames[i],
                                onValueChange = { viewModel.setPlayerName(i, it) },
                                label = labels[i],
                                singleLine = true,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            item {
                FormaExpressiveButton(
                    onClick = { viewModel.startGame { n -> playerLabel(n) } },
                    label = stringResource(R.string.setup_start),
                    icon = Icons.Default.PlayArrow,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
