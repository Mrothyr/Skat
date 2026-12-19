package net.meekorah.skat.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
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
import net.meekorah.forma.component.FormaListItem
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
    val readFailed = stringResource(R.string.setup_rules_read_failed)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (_: Exception) { null }
            if (bytes == null) viewModel.definitionReadFailed(readFailed) else viewModel.loadDefinition(bytes)
        }
    }

    val resumeReadFailed = stringResource(R.string.setup_resume_read_failed)
    val resumePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (_: Exception) { null }
            if (bytes == null) viewModel.resumeFailed(resumeReadFailed) else viewModel.resumeFromPdf(bytes)
        }
    }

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
        val def = viewModel.loaded.definition
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = FormaSpacing.listContentPadding(),
            verticalArrangement = Arrangement.spacedBy(FormaSpacing.sectionGap())
        ) {
            item {
                FormaExpressiveGroup(title = stringResource(R.string.setup_rules)) {
                    item {
                        FormaListItem(
                            headline = if (viewModel.isStandardDefinition) stringResource(R.string.setup_rules_standard)
                            else def.name.get(viewModel.lang),
                            supporting = def.description?.get(viewModel.lang),
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.setup_rules_load),
                            leadingIcon = Icons.Default.FolderOpen,
                            onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        )
                    }
                    if (!viewModel.isStandardDefinition) {
                        item {
                            FormaListItem(
                                headline = stringResource(R.string.setup_rules_reset),
                                leadingIcon = Icons.Default.Restore,
                                onClick = { viewModel.useStandardDefinition() },
                            )
                        }
                    }
                }
                viewModel.definitionError?.let {
                    FormaText(
                        text = stringResource(R.string.setup_rules_error, it),
                        style = FormaDesign.typography.bodySmall,
                        color = FormaDesign.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            item {
                FormaExpressiveGroup(title = stringResource(R.string.setup_resume)) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.setup_resume),
                            supporting = stringResource(R.string.setup_resume_hint),
                            leadingIcon = Icons.Default.PictureAsPdf,
                            onClick = { resumePicker.launch(arrayOf("application/pdf")) },
                        )
                    }
                }
                viewModel.resumeError?.let {
                    FormaText(
                        text = stringResource(R.string.setup_resume_error, it),
                        style = FormaDesign.typography.bodySmall,
                        color = FormaDesign.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            item {
                FormaExpressiveGroup(title = stringResource(R.string.setup_player_count)) {
                    item {
                        FormaSegmentedOptionRow(
                            options = (def.minPlayers..def.maxPlayers).map { "$it" to it },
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
