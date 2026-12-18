package net.meekorah.skat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaDivider
import net.meekorah.forma.component.FormaEmptyState
import net.meekorah.forma.component.FormaFloatingActionButton
import net.meekorah.forma.component.FormaIcon
import net.meekorah.forma.component.FormaMenuTopAppBar
import net.meekorah.forma.component.FormaScaffold
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaTopBarIconButton
import net.meekorah.skat.R
import net.meekorah.skat.pdf.PdfExport
import net.meekorah.skat.viewmodel.SkatViewModel

@Composable
fun TableScreen(viewModel: SkatViewModel) {
    val context = LocalContext.current
    var showRoundEntry by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = !showRoundEntry) { showLeaveDialog = true }

    FormaScaffold(
        topBar = {
            FormaMenuTopAppBar(
                text = stringResource(R.string.table_title),
                onBackClick = { showLeaveDialog = true },
                backContentDescription = stringResource(R.string.table_back_cd),
                actions = {
                    FormaTopBarIconButton(
                        onClick = {
                            PdfExport.exportAndOpen(
                                context,
                                viewModel.players.toList(),
                                viewModel.rounds.toList(),
                                viewModel.maxRounds
                            )
                        },
                        icon = Icons.Default.PictureAsPdf,
                        contentDescription = stringResource(R.string.table_pdf_cd),
                        enabled = viewModel.rounds.isNotEmpty()
                    )
                }
            )
        },
        floatingActionButton = {
            if (viewModel.rounds.size < viewModel.maxRounds) {
                FormaFloatingActionButton(onClick = { showRoundEntry = true }) {
                    FormaIcon(Icons.Default.Add, contentDescription = stringResource(R.string.table_add_round_cd))
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (viewModel.rounds.isEmpty()) {
                FormaEmptyState(
                    icon = Icons.Default.TableChart,
                    title = stringResource(R.string.table_empty_title),
                    message = stringResource(R.string.table_empty_message),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ScoreTable(viewModel)
            }
        }
    }

    if (showLeaveDialog) {
        FormaConfirmationDialog(
            onDismissRequest = { showLeaveDialog = false },
            onConfirm = {
                showLeaveDialog = false
                viewModel.backToSetup()
            },
            title = stringResource(R.string.leave_title),
            message = stringResource(R.string.leave_message),
            confirmLabel = stringResource(R.string.leave_confirm),
            dismissLabel = stringResource(R.string.leave_cancel),
            isDestructive = true
        )
    }

    if (showRoundEntry) {
        RoundEntrySheet(
            viewModel = viewModel,
            onDismiss = { showRoundEntry = false }
        )
    }
}

private val ColumnWidth = 72.dp
private val HeaderColumnWidth = 48.dp

@Composable
private fun ScoreTable(viewModel: SkatViewModel) {
    val hScrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(hScrollState)
                .padding(vertical = 8.dp)
        ) {
            FormaText(
                text = stringResource(R.string.table_col_round),
                style = FormaDesign.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(HeaderColumnWidth),
                textAlign = TextAlign.Center
            )
            for (player in viewModel.players) {
                FormaText(
                    text = player.name,
                    style = FormaDesign.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(ColumnWidth),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        FormaDivider(visible = true)

        // Score rows
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            for ((roundIndex, round) in viewModel.rounds.withIndex()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScrollState)
                        .padding(vertical = 6.dp)
                ) {
                    FormaText(
                        text = "${round.number}",
                        style = FormaDesign.typography.bodyMedium,
                        modifier = Modifier.width(HeaderColumnWidth),
                        textAlign = TextAlign.Center,
                        color = FormaDesign.colorScheme.onSurfaceVariant
                    )
                    for (playerIndex in viewModel.players.indices) {
                        val score = viewModel.players[playerIndex].scores.getOrNull(roundIndex)
                        val delta = score ?: 0
                        val color = when {
                            delta > 0 -> FormaDesign.colorScheme.primary
                            delta < 0 -> FormaDesign.colorScheme.error
                            else -> FormaDesign.colorScheme.onSurfaceVariant
                        }
                        FormaText(
                            text = if (delta == 0) "·" else if (delta > 0) "+$delta" else "$delta",
                            style = FormaDesign.typography.bodyMedium,
                            color = color,
                            modifier = Modifier.width(ColumnWidth),
                            textAlign = TextAlign.Center
                        )
                    }
                }
                if (roundIndex < viewModel.rounds.lastIndex) {
                    FormaDivider(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        color = FormaDesign.colorScheme.outlineVariant.copy(alpha = 0.3f),
                        visible = true
                    )
                }
            }
        }

        // Sum row
        FormaDivider(visible = true)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(hScrollState)
                .padding(vertical = 10.dp)
        ) {
            FormaText(
                text = stringResource(R.string.table_col_sum),
                style = FormaDesign.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(HeaderColumnWidth),
                textAlign = TextAlign.Center
            )
            for (player in viewModel.players) {
                val color = when {
                    player.total > 0 -> FormaDesign.colorScheme.primary
                    player.total < 0 -> FormaDesign.colorScheme.error
                    else -> FormaDesign.colorScheme.onSurface
                }
                FormaText(
                    text = "${player.total}",
                    style = FormaDesign.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    modifier = Modifier.width(ColumnWidth),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
