package io.github.nischaljs.hisab.ui.activity

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.EntryLine
import io.github.nischaljs.hisab.ui.EmptyState
import io.github.nischaljs.hisab.ui.EntryRow
import io.github.nischaljs.hisab.ui.MonthSwitcher
import io.github.nischaljs.hisab.ui.dayLabel
import io.github.nischaljs.hisab.ui.dayOf
import io.github.nischaljs.hisab.ui.period
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rupees
import java.time.YearMonth

@Composable
fun ActivityScreen(contentPadding: PaddingValues, onOpenEntry: (Long) -> Unit) {
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var search by rememberSaveable { mutableStateOf("") }
    val lines = rememberLedger(emptyList<EntryLine>(), month, search) { entries(month.period(), search = search) }
    val spent = lines.filter { it.paisa < 0 && it.category != null }.sumOf { -it.paisa }
    val received = lines.filter { it.paisa > 0 }.sumOf { it.paisa }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            Text(stringResource(R.string.tab_activity), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
            MonthSwitcher(month) { month = it }
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(stringResource(R.string.activity_search)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.activity_totals, rupees(spent), rupees(received)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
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
