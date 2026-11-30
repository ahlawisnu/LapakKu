package com.lapakku.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lapakku.app.domain.model.StatusPencairan

@Composable
fun StatusLapakBadge(status: String, modifier: Modifier = Modifier) {
    val (bg, fg, label) = when (status.lowercase()) {
        "aktif" -> Triple(Color(0xFFDCFCE7), Color(0xFF166534), "Aktif")
        "dipesan" -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), "Dipesan")
        "kosong" -> Triple(Color(0xFFE0F2FE), Color(0xFF075985), "Kosong")
        "nonaktif" -> Triple(Color(0xFFF1F5F9), Color(0xFF475569), "Nonaktif")
        else -> Triple(Color(0xFFF1F5F9), Color(0xFF334155), status)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun StatusPencairanBadge(status: StatusPencairan, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        StatusPencairan.LUNAS -> Color(0xFFDCFCE7) to Color(0xFF166534)
        StatusPencairan.SEBAGIAN -> Color(0xFFDBEAFE) to Color(0xFF1E40AF)
        StatusPencairan.BELUM -> Color(0xFFFEE2E2) to Color(0xFF991B1B)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Text(
            text = status.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * Menyoroti teks yang cocok dengan query pencarian (mendukung pengabaian spasi/tanda baca pada nomor lapak).
 */
@Composable
fun buildHighlightedText(
    text: String,
    query: String,
    highlightBg: Color = MaterialTheme.colorScheme.primaryContainer,
    highlightFg: Color = MaterialTheme.colorScheme.onPrimaryContainer
): AnnotatedString {
    val cleanQuery = query.trim()
    if (cleanQuery.isEmpty() || text.isEmpty()) return AnnotatedString(text)

    // 1. Cek kecocokan substring langsung (case-insensitive)
    val directIdx = text.indexOf(cleanQuery, ignoreCase = true)
    if (directIdx >= 0) {
        return buildAnnotatedString {
            append(text.substring(0, directIdx))
            withStyle(SpanStyle(background = highlightBg, color = highlightFg, fontWeight = FontWeight.Bold)) {
                append(text.substring(directIdx, directIdx + cleanQuery.length))
            }
            append(text.substring(directIdx + cleanQuery.length))
        }
    }

    // 2. Cek kecocokan yang mengabaikan tanda baca/spasi (misal query "a 01" cocok dengan "A-01")
    val normQuery = cleanQuery.lowercase().replace(Regex("[\\s\\-._]"), "")
    if (normQuery.isNotEmpty()) {
        val indexMap = mutableListOf<Int>()
        val normTextBuilder = StringBuilder()
        text.forEachIndexed { idx, ch ->
            if (!ch.isWhitespace() && ch != '-' && ch != '.' && ch != '_') {
                normTextBuilder.append(ch.lowercaseChar())
                indexMap.add(idx)
            }
        }
        val normIdx = normTextBuilder.toString().indexOf(normQuery)
        if (normIdx >= 0 && normIdx + normQuery.length - 1 < indexMap.size) {
            val startOrig = indexMap[normIdx]
            val endOrig = indexMap[normIdx + normQuery.length - 1] + 1
            return buildAnnotatedString {
                append(text.substring(0, startOrig))
                withStyle(SpanStyle(background = highlightBg, color = highlightFg, fontWeight = FontWeight.Bold)) {
                    append(text.substring(startOrig, endOrig))
                }
                append(text.substring(endOrig))
            }
        }
    }

    return AnnotatedString(text)
}

@Composable
fun EmptyStateView(
    title: String,
    description: String,
    icon: ImageVector = Icons.Outlined.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
