package net.meekorah.skat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaBottomSheet
import net.meekorah.forma.component.FormaExpressiveButton
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaSegmentedOptionRow
import net.meekorah.forma.component.FormaSelectListItem
import net.meekorah.forma.component.FormaSelectionDialog
import net.meekorah.forma.component.FormaSwitchListItem
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaTextField
import net.meekorah.skat.R
import net.meekorah.skat.table.EnterResult
import net.meekorah.skat.table.Field
import net.meekorah.skat.table.FieldType
import net.meekorah.skat.table.GameInput
import net.meekorah.skat.table.TableEngine
import net.meekorah.skat.viewmodel.SkatViewModel

private val RowPadding = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)

/**
 * Entry sheet for one game. Everything shown comes from the table definition: the selectable game types
 * and the input fields with their applicability and enabled state (spec sections 5 and 6).
 */
@Composable
fun RoundEntrySheet(viewModel: SkatViewModel, onDismiss: () -> Unit) {
    val lang = viewModel.lang
    val types = viewModel.availableGameTypes()
    if (types.isEmpty()) { onDismiss(); return }

    var typeId by remember { mutableStateOf(types.first().id) }
    val values = remember { mutableStateMapOf<String, Any>() }
    val n = viewModel.players.size
    val activeMask = viewModel.activeMask()
    val allMask = (1 shl n) - 1

    fun pool(f: Field): List<Int> {
        val mask = if (f.from == "active") activeMask else allMask
        return (0 until n).filter { (mask shr it) and 1 == 1 }
    }

    val statuses = viewModel.fieldStatus(typeId, values.toMap())

    // The input handed to the engine: values of applicable, enabled fields (required players default to the first one).
    val given = HashMap<String, Any>()
    for (s in statuses) {
        if (!s.applies || !s.enabled) continue
        val f = s.field
        val v = values[f.id]
        if (v != null) given[f.id] = v
        else if (f.type == FieldType.PLAYER && !f.optional) pool(f).firstOrNull()?.let { given[f.id] = it }
    }
    val input = GameInput(typeId, given)
    val preview = viewModel.preview(input)

    FormaBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FormaText(
                text = stringResource(R.string.round_title, viewModel.nextGameNo),
                style = FormaDesign.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            FormaText(
                text = stringResource(R.string.round_dealer, viewModel.players[viewModel.dealer()]),
                style = FormaDesign.typography.labelMedium,
                color = FormaDesign.colorScheme.onSurfaceVariant,
            )
            ObligationBanner(viewModel.obligationMessages())

            // Game type
            FormaExpressiveGroup(title = stringResource(R.string.round_game_type)) {
                item {
                    val options = types.mapIndexed { i, t -> t.name.get(lang) to i }
                    val selected = types.indexOfFirst { it.id == typeId }.coerceAtLeast(0)
                    Choice(options, selected, enabled = true) { typeId = types[it].id }
                }
            }

            // Fields in definition order; consecutive switches share one group
            var i = 0
            while (i < statuses.size) {
                val s = statuses[i]
                if (!s.applies) { i++; continue }
                val f = s.field
                if (f.type == FieldType.BOOL) {
                    val run = ArrayList<TableEngine.FieldStatus>()
                    while (i < statuses.size && (!statuses[i].applies || statuses[i].field.type == FieldType.BOOL)) {
                        if (statuses[i].applies) run.add(statuses[i])
                        i++
                    }
                    FormaExpressiveGroup(title = stringResource(R.string.round_options)) {
                        for (b in run) item {
                            FormaSwitchListItem(
                                headline = b.field.label.get(lang),
                                supporting = b.field.help?.get(lang),
                                checked = b.value as Boolean,
                                onCheckedChange = { values[b.field.id] = it },
                                enabled = b.enabled,
                            )
                        }
                    }
                    continue
                }
                FormaExpressiveGroup(title = f.label.get(lang)) {
                    item { FieldEditor(f, s.value, s.enabled, ::pool, viewModel.players, lang) { values[f.id] = it } }
                }
                i++
            }

            // Live game value
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FormaText(text = stringResource(R.string.round_game_value), style = FormaDesign.typography.titleMedium)
                when (preview) {
                    is EnterResult.Ok -> Column(horizontalAlignment = Alignment.End) {
                        val r = preview.result
                        FormaText(
                            text = "${r.value}",
                            style = FormaDesign.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (r.lost) FormaDesign.colorScheme.error else FormaDesign.colorScheme.primary
                        )
                        val sub = listOf(r.outcome) + r.badges
                        FormaText(
                            text = sub.filter { it.isNotBlank() }.joinToString(" · "),
                            style = FormaDesign.typography.labelMedium,
                            color = FormaDesign.colorScheme.onSurfaceVariant
                        )
                    }
                    is EnterResult.Rejected -> FormaText(
                        text = stringResource(R.string.round_invalid, preview.message),
                        style = FormaDesign.typography.bodyMedium,
                        color = FormaDesign.colorScheme.error
                    )
                    null -> {}
                }
            }

            Spacer(Modifier.height(8.dp))

            FormaExpressiveButton(
                onClick = {
                    if (viewModel.addGame(input) is EnterResult.Ok) onDismiss()
                },
                label = stringResource(R.string.round_confirm),
                icon = Icons.Default.Check,
                enabled = preview is EnterResult.Ok,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Segmented row for few short options, otherwise a selection list item. */
@Composable
private fun Choice(options: List<Pair<String, Int>>, selected: Int, enabled: Boolean, title: String = "", onChange: (Int) -> Unit) {
    val compact = options.size <= 4 && options.sumOf { it.first.length } <= 30
    if (compact) {
        FormaSegmentedOptionRow(options, selected, onChange, RowPadding, enabled = enabled)
    } else {
        val current = options.firstOrNull { it.second == selected }?.first ?: ""
        FormaSelectListItem(
            headline = title.ifBlank { current },
            supporting = if (title.isBlank()) null else current,
            options = options, selectedValue = selected, onValueChange = onChange, enabled = enabled,
            selectionDialog = { dismiss ->
                FormaSelectionDialog(
                    onDismissRequest = dismiss,
                    title = title.ifBlank { current },
                    items = options,
                    itemLabel = { it.first },
                    onItemSelected = { onChange(it.second) },
                    isSelected = { it.second == selected },
                )
            },
        )
    }
}

@Composable
private fun FieldEditor(
    f: Field,
    value: Any,
    enabled: Boolean,
    pool: (Field) -> List<Int>,
    names: List<String>,
    lang: String,
    onChange: (Any) -> Unit,
) {
    when (f.type) {
        FieldType.BOOL -> {}
        FieldType.INT -> {
            val range = f.max - f.min + 1
            if (range <= 12) {
                Choice((f.min..f.max).map { "$it" to it }, value as Int, enabled, title = f.label.get(lang)) { onChange(it) }
            } else {
                var text by remember(f.id) { mutableStateOf((value as Int).toString()) }
                FormaTextField(
                    value = text,
                    onValueChange = { raw ->
                        text = raw.filter { c -> c.isDigit() }.take(10)
                        text.toLongOrNull()?.let { onChange(it.coerceIn(f.min.toLong(), f.max.toLong()).toInt()) }
                    },
                    label = f.label.get(lang),
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = RowPadding
                )
            }
        }
        FieldType.ENUM -> {
            val options = f.options.mapIndexed { i, o -> o.label.get(lang) to i }
            Choice(options, f.options.indexOfFirst { it.id == value }.coerceAtLeast(0), enabled, title = f.label.get(lang)) {
                onChange(f.options[it].id)
            }
        }
        FieldType.PLAYER -> {
            val players = pool(f)
            val options = players.map { names[it] to it } + if (f.optional) listOf(stringResource(R.string.round_none) to -1) else emptyList()
            val selected = (value as Int).let { v -> if (v >= 0 || f.optional) v else players.firstOrNull() ?: -1 }
            Choice(options, selected, enabled, title = f.label.get(lang)) { onChange(it) }
        }
        FieldType.PLAYER_SET -> {
            val mask = value as Int
            Column {
                for (p in pool(f)) {
                    FormaSwitchListItem(
                        headline = names[p],
                        checked = (mask shr p) and 1 == 1,
                        onCheckedChange = { on ->
                            val next = if (on) mask or (1 shl p) else mask and (1 shl p).inv()
                            onChange((0 until names.size).filter { (next shr it) and 1 == 1 })
                        },
                        enabled = enabled,
                    )
                }
            }
        }
    }
}

/** Hints of open obligations (e.g. a mandatory Ramsch), shown above the entry form and the table. */
@Composable
fun ObligationBanner(messages: List<String>) {
    for (m in messages) {
        FormaText(
            text = m,
            style = FormaDesign.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = FormaDesign.colorScheme.error,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        )
    }
}
