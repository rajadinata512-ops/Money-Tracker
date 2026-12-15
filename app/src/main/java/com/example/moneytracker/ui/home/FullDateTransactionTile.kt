package com.example.moneytracker.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.utils.RupiahFormatter
import java.time.ZoneId

/**
 * Riwayat satu kartu: hari lengkap & jam satu kali, termasuk Catatan dan
 * pending writes. Menjaga gesture edit/hapus dan tanpa menambah scroll lain.
 * Tidak menyentuh model, cache, urutan, ataupun Firestore.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FullDateTransactionTile(
    transaction: TransactionModel,
    zoneId: ZoneId,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadius.Card)
    val interactions = remember { MutableInteractionSource() }
    var isFocused by remember { mutableStateOf(false) }
    val color = if (transaction.isIncome) AppColors.Income else AppColors.Expense
    Row(
        modifier = modifier.fillMaxWidth()
            .clip(shape)
            // Tetap putih saat scroll; jangan biarkan default ripple menyapu permukaan kartu.
            .background(AppColors.CardWhite)
            .border(
                1.dp,
                if (isFocused) AppColors.SlateBlue else AppColors.GreyishBlue.copy(alpha = 0.3f),
                shape,
            )
            .onFocusChanged { isFocused = it.isFocused }
            // Gesture dan semantics tetap tersedia. Aksesibilitas fokus memakai border SlateBlue.
            .combinedClickable(
                interactionSource = interactions,
                indication = null,
                role = Role.Button,
                onClickLabel = "Edit transaksi",
                onLongClickLabel = "Hapus transaksi",
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).background(color.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (transaction.isIncome) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                contentDescription = transaction.type.label,
                tint = color,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = transaction.title,
            modifier = Modifier.weight(1f),
            color = AppColors.DarkNavy,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            softWrap = true,
        )

        Spacer(Modifier.width(8.dp))
        Text(
            (if (transaction.isIncome) "+" else "-") + RupiahFormatter.format(transaction.amount),
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            softWrap = true,
        )
    }
}
