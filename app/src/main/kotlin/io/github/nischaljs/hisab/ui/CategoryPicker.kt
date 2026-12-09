package io.github.nischaljs.hisab.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.ledger.Account

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPicker(categories: List<Account>, selected: Long?, onSelect: (Long) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { category ->
            FilterChip(selected = category.id == selected, onClick = { onSelect(category.id) }, label = { Text(category.name) })
        }
    }
}
