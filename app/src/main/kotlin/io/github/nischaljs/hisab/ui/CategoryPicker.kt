package io.github.nischaljs.hisab.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.Account

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPicker(categories: List<Account>, selected: Long?, onSelect: (Long) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val kind = categories.firstOrNull()?.kind
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { category ->
            FilterChip(selected = category.id == selected, onClick = { onSelect(category.id) }, label = { Text(category.name) })
        }
        if (kind != null) {
            AssistChip(
                onClick = { adding = true },
                label = { Text(stringResource(R.string.category_new)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
    }
    if (adding && kind != null) {
        NewCategoryDialog(kind, onDismiss = { adding = false }) { added ->
            adding = false
            onSelect(added.id)
        }
    }
}
