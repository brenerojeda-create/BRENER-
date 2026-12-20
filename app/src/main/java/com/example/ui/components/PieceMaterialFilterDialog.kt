package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PieceCountRule
import com.example.data.PieceMaterialFilter
import com.example.data.PieceSideRule
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBoardTheme
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian750
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.PieceRedFill
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PieceMaterialFilterDialog(
    current: PieceMaterialFilter,
    onApply: (PieceMaterialFilter) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalBoardTheme.current.accentColor
    var draft by remember(current) { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Filtrar por piezas",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Los reyes siempre están. Elige 0, 1 (singular) o 2+ (plural / coronadas) por lado.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Quick 1-tap presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPresetChip("Final peones", accent) {
                        draft = PieceMaterialFilter(
                            queens = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            rooks = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            bishops = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            knights = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            pawns = PieceSideRule(false),
                            allowColorSwap = draft.allowColorSwap
                        )
                    }
                    FilterPresetChip("Final torres", accent) {
                        draft = PieceMaterialFilter(
                            queens = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            rooks = PieceSideRule(true, PieceCountRule.ONE, PieceCountRule.ONE),
                            bishops = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            knights = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            pawns = PieceSideRule(false),
                            allowColorSwap = draft.allowColorSwap
                        )
                    }
                    FilterPresetChip("Solo damas", accent) {
                        draft = PieceMaterialFilter(
                            queens = PieceSideRule(true, PieceCountRule.ONE, PieceCountRule.ONE),
                            rooks = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            bishops = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            knights = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE),
                            pawns = PieceSideRule(false),
                            allowColorSwap = draft.allowColorSwap
                        )
                    }
                    FilterPresetChip("Sin damas", NeonAmber) {
                        draft = draft.copy(
                            queens = PieceSideRule(true, PieceCountRule.NONE, PieceCountRule.NONE)
                        )
                    }
                }

                PieceRuleCard(
                    symbol = "♕",
                    title = "Reina / Reinas",
                    subtitle = "2+ incluye coronadas",
                    rule = draft.queens,
                    onChange = { draft = draft.copy(queens = it) }
                )
                PieceRuleCard(
                    symbol = "♖",
                    title = "Torre / Torres",
                    subtitle = "Por cada bando",
                    rule = draft.rooks,
                    onChange = { draft = draft.copy(rooks = it) }
                )
                PieceRuleCard(
                    symbol = "♗",
                    title = "Alfil / Alfiles",
                    subtitle = "Por cada bando",
                    rule = draft.bishops,
                    onChange = { draft = draft.copy(bishops = it) }
                )
                PieceRuleCard(
                    symbol = "♘",
                    title = "Caballo / Caballos",
                    subtitle = "Por cada bando",
                    rule = draft.knights,
                    onChange = { draft = draft.copy(knights = it) }
                )
                PieceRuleCard(
                    symbol = "♙",
                    title = "Peón / Peones",
                    subtitle = "1 (singular) o 2+ (plural)",
                    rule = draft.pawns,
                    onChange = { draft = draft.copy(pawns = it) }
                )

                Surface(
                    color = Obsidian850,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Obsidian700, RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Permitir colores invertidos",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Ej: si pides 1 reina en Claras, también acepta 1 en Rojas",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = draft.allowColorSwap,
                            onCheckedChange = { draft = draft.copy(allowColorSwap = it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Obsidian950,
                                checkedTrackColor = accent,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = Obsidian750
                            )
                        )
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { draft = PieceMaterialFilter.EMPTY },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Limpiar", color = NeonAmber)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cerrar", color = TextSecondary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(draft)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Obsidian950),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("apply_piece_filter_btn")
            ) {
                Text("Aplicar", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun FilterPresetChip(label: String, color: Color, onClick: () -> Unit) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .height(48.dp)
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        }
    }
}

@Composable
private fun PieceRuleCard(
    symbol: String,
    title: String,
    subtitle: String,
    rule: PieceSideRule,
    onChange: (PieceSideRule) -> Unit
) {
    val accent = LocalBoardTheme.current.accentColor
    val borderColor = if (rule.enabled) accent.copy(alpha = 0.65f) else Obsidian700
    Surface(
        color = if (rule.enabled) Obsidian800 else Obsidian850,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onChange(rule.copy(enabled = !rule.enabled)) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = rule.enabled,
                    onCheckedChange = { onChange(rule.copy(enabled = it)) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = accent,
                        uncheckedColor = TextMuted,
                        checkmarkColor = Obsidian950
                    )
                )
                Text(symbol, fontSize = 18.sp, color = if (rule.enabled) TextPrimary else TextMuted)
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (rule.enabled) TextPrimary else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (rule.enabled) {
                Spacer(Modifier.height(4.dp))
                SideCountRow(
                    sideLabel = "Claras",
                    sideColor = Color(0xFFF1F5F9),
                    selected = rule.white,
                    onSelect = { onChange(rule.copy(enabled = true, white = it)) }
                )
                Spacer(Modifier.height(4.dp))
                SideCountRow(
                    sideLabel = "Rojas",
                    sideColor = PieceRedFill,
                    selected = rule.black,
                    onSelect = { onChange(rule.copy(enabled = true, black = it)) }
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SideCountRow(
    sideLabel: String,
    sideColor: Color,
    selected: PieceCountRule,
    onSelect: (PieceCountRule) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = sideLabel,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = sideColor,
            modifier = Modifier.width(46.dp)
        )
        PieceCountRule.entries.forEach { option ->
            val isSel = option == selected
            Surface(
                color = if (isSel) NeonCyan.copy(alpha = 0.25f) else Obsidian900,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(
                        width = if (isSel) 1.5.dp else 1.dp,
                        color = if (isSel) NeonCyan else Obsidian700,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelect(option) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = option.label,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp,
                        color = if (isSel) NeonCyan else TextSecondary
                    )
                }
            }
        }
    }
}
