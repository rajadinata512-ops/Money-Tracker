package com.example.moneytracker.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.domain.HistoryCategoryFilter
import com.example.moneytracker.ui.theme.AppColors

@Composable
internal fun HistoryCategoryBar(selected: String?, onOpen: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.SlateBlue),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (selected == null) "Cari berdasarkan kategori" else HistoryCategoryFilter.label(selected),
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
        }
        if (selected != null) {
            TextButton(onClick = onClear) { Text("Hapus filter kategori", color = AppColors.SlateBlue, fontSize = 12.sp) }
            Text("Total bulanan tetap mencakup semua kategori.", color = AppColors.DarkNavy.copy(alpha = 0.7f), fontSize = 11.sp)
        }
    }
}

@Composable
internal fun HistoryCategoryPicker(options: List<Pair<String, Int>>, selected: String?, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(options, query) {
        options.filter { HistoryCategoryFilter.key(HistoryCategoryFilter.label(it.first)).contains(HistoryCategoryFilter.key(query)) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.CardWhite,
        title = { Text("Pilih Kategori", color = AppColors.DarkNavy, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Cari kategori...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    shape = RoundedCornerShape(12.dp),
                )
                Text("Kategori dari transaksi akun ini (semua periode).", color = AppColors.DarkNavy.copy(alpha = 0.72f), fontSize = 12.sp)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                    item {
                        CategoryOption("Semua kategori", options.sumOf { it.second }, selected == null) { onSelect(null) }
                    }
                    items(filtered, key = { it.first }) { (category, count) ->
                        CategoryOption(HistoryCategoryFilter.label(category), count, selected == category) { onSelect(category) }
                    }
                    if (filtered.isEmpty()) {
                        item { Text(if (options.isEmpty()) "Belum ada kategori yang digunakan." else "Kategori tidak ditemukan.", modifier = Modifier.padding(10.dp), color = AppColors.DarkNavy, fontSize = 13.sp) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup", color = AppColors.SlateBlue) } },
    )
}

@Composable
private fun CategoryOption(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = AppColors.SlateBlue))
        Spacer(Modifier.width(10.dp))
        Text(label, modifier = Modifier.weight(1f), color = AppColors.DarkNavy, fontSize = 14.sp)
        Spacer(Modifier.width(8.dp))
        Text(count.toString(), color = AppColors.DarkNavy.copy(alpha = 0.7f), fontSize = 12.sp)
    }
}
