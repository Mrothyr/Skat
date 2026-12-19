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
                            viewModel.sheetData()?.let {
                                PdfExport.exportAndOpen(context, it, viewModel.loaded.bytes, viewModel.players.toList())
                            }
                        },
                        icon = Icons.Default.PictureAsPdf,
                        contentDescription = stringResource(R.string.table_pdf_cd),
                        enabled = viewModel.results.isNotEmpty()
                    )
                }
            )
        },
        floatingActionButton = {
            if (!viewModel.isSheetComplete) {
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
            ObligationBanner(viewModel.obligationMessages())
            if (viewModel.isSheetComplete) {
                FormaText(
                    text = stringResource(R.string.table_sheet_full_title) + " – " + stringResource(R.string.table_sheet_full_message),
                    style = FormaDesign.typography.bodyMedium,
                    color = FormaDesign.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            if (viewModel.results.isEmpty()) {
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
            for (name in viewModel.players) {
                FormaText(
                    text = name,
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
            val results = viewModel.results
            for ((roundIndex, game) in results.withIndex()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScrollState)
                        .padding(top = 6.dp)
                ) {
                    FormaText(
                        text = "${game.gameNo}",
                        style = FormaDesign.typography.bodyMedium,
                        modifier = Modifier.width(HeaderColumnWidth),
                        textAlign = TextAlign.Center,
                        color = FormaDesign.colorScheme.onSurfaceVariant
                    )
                    for (playerIndex in viewModel.players.indices) {
                        val delta = game.deltas[playerIndex]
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
                // Caption: game type, listed fields, abbreviations, outcome, badges and notes
                val caption = listOf(
                    game.gameType.name.get(viewModel.lang), game.details, game.markers.joinToString(" "),
                    game.outcome, game.badges.joinToString(" "), game.notes.joinToString(", ")
                ).filter { it.isNotBlank() }.joinToString(" · ")
                FormaText(
                    text = caption,
                    style = FormaDesign.typography.labelSmall,
                    color = FormaDesign.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)
                )
                if (roundIndex < results.lastIndex) {
                    FormaDivider(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        color = FormaDesign.colorScheme.outlineVariant.copy(alpha = 0.3f),
                        visible = true
                    )
                }
            }
        }

        // Sum row (sheet only); after the last game the settlement and the final result follow
        FormaDivider(visible = true)
        SumRow(stringResource(R.string.table_col_sum), viewModel.totals, hScrollState, signed = false)
        val settlement = viewModel.settlement
        if (viewModel.isSheetComplete && settlement.any { it != 0 }) {
            SumRow(stringResource(R.string.table_settlement), settlement, hScrollState, signed = true)
            FormaDivider(visible = true)
            SumRow(stringResource(R.string.table_final), viewModel.totals.zip(settlement) { a, b -> a + b }, hScrollState, signed = false)
        }
    }
}

@Composable
private fun SumRow(label: String, values: List<Int>, hScrollState: androidx.compose.foundation.ScrollState, signed: Boolean) {
    run {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(hScrollState)
                .padding(vertical = 10.dp)
        ) {
            FormaText(
                text = label,
                style = FormaDesign.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(HeaderColumnWidth),
                textAlign = TextAlign.Center
            )
            for ((i, total) in values.withIndex()) {
                val color = when {
                    total > 0 -> FormaDesign.colorScheme.primary
                    total < 0 -> FormaDesign.colorScheme.error
                    else -> FormaDesign.colorScheme.onSurface
                }
                FormaText(
                    text = if (signed && total > 0) "+$total" else "$total",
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
