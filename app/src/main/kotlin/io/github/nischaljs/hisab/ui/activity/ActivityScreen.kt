package io.github.nischaljs.hisab.ui.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.EntryLine
import io.github.nischaljs.hisab.ui.EmptyState
import io.github.nischaljs.hisab.ui.EntryRow
import io.github.nischaljs.hisab.ui.MonthSwitcher
import io.github.nischaljs.hisab.ui.calendarMonth
import io.github.nischaljs.hisab.ui.dayLabel
import io.github.nischaljs.hisab.ui.dayOf
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rupees

@Composable
fun ActivityScreen(contentPadding: PaddingValues, onOpenEntry: (Long) -> Unit, onOpenSummary: (monthsAgo: Int) -> Unit) {
    var monthsAgo by rememberSaveable { mutableStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    val month = calendarMonth(monthsAgo)
    val lines = rememberLedger(emptyList<EntryLine>(), month, search) { entries(month.period, search = search) }
    val spent = lines.filter { it.paisa < 0 && it.category != null }.sumOf { -it.paisa }
    val received = lines.filter { it.paisa > 0 }.sumOf { it.paisa }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            Text(stringResource(R.string.tab_activity), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
            MonthSwitcher(month, monthsAgo) { monthsAgo = it }
            SearchField(search) { search = it }
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.activity_totals, rupees(spent), rupees(received)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onOpenSummary(monthsAgo) }) { Text(stringResource(R.string.summary_title)) }
            }
        }
        if (lines.isEmpty()) {
            item { EmptyState(stringResource(R.string.activity_empty), stringResource(R.string.activity_empty_hint)) }
        }
        lines.groupBy { dayOf(it.occurredAt) }.forEach { (day, dayLines) ->
            item(key = "day-$day") {
                Text(
                    dayLabel(day),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
            }
            items(dayLines, key = { "entry-${it.entryId}" }) { line -> EntryRow(line) { onOpenEntry(line.entryId) } }
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(stringResource(R.string.activity_search), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
