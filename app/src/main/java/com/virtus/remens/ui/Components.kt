package com.virtus.remens.ui

import com.virtus.remens.data.L.t
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val TR: Locale get() = com.virtus.remens.data.L.locale
fun LocalDate.long(): String = format(DateTimeFormatter.ofPattern(if (com.virtus.remens.data.L.en) "EEEE, MMMM d, yyyy" else "d MMMM yyyy, EEEE", TR))
fun LocalDate.short(): String = format(DateTimeFormatter.ofPattern(if (com.virtus.remens.data.L.en) "MMM d" else "d MMM", TR))
fun String.toDate(): LocalDate? = try { LocalDate.parse(this) } catch (e: Exception) { null }

/** Açılır grup içindeyken bölümler kart yerine sade başlıklı blok olarak çizilir. */
val LocalNested = androidx.compose.runtime.compositionLocalOf { false }

@Composable
fun Section(title: String, modifier: Modifier = Modifier, accent: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    if (LocalNested.current) {
        Column(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
        return
    }
    if (LocalBig.current) {
        Card(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                content()
            }
        }
        return
    }
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = accent?.copy(alpha = 0.12f) ?: MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
fun BackBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Geri")) } },
        actions = { actions() }
    )
}

@Composable
fun MultiChips(options: List<String>, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    if (LocalBig.current) {
        Column { options.forEach { o -> BigSwitch(t(o), o in selected) { on -> onChange(if (on) selected + o else selected - o) } } }
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            FilterChip(selected = o in selected, onClick = { onChange(if (o in selected) selected - o else selected + o) }, label = { Text(com.virtus.remens.data.L.t(o)) })
        }
    }
}

@Composable
fun <T> SingleChips(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit) {
    if (LocalBig.current) {
        if (options.size <= 4 && options.all { it.second.length <= 7 }) BigSegments(options, value, onChange)
        else BigChoices(options.map { Triple(it.first, it.second, "") }, value, onChange)
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (v, label) ->
            FilterChip(selected = v == value, onClick = { onChange(v) }, label = { Text(com.virtus.remens.data.L.t(label)) })
        }
    }
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, step: Int = 1, suffix: String = "", onChange: (Int) -> Unit) {
    if (LocalBig.current) { BigStepper(label, value, range, step, suffix, onChange); return }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        IconButton(onClick = { onChange((value - step).coerceIn(range)) }) { Icon(Icons.Default.Remove, t("Azalt")) }
        Text("${value}${suffix}", style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange((value + step).coerceIn(range)) }) { Icon(Icons.Default.Add, t("Artır")) }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, sub: String = "", onChange: (Boolean) -> Unit) {
    if (LocalBig.current) { BigSwitch(label, checked, sub, onChange); return }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun NumField(label: String, value: String, modifier: Modifier = Modifier, decimal: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { s -> onChange(s.replace(',', '.').filter { it.isDigit() || (decimal && it == '.') }) },
        label = { Text(label) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number)
    )
}

@Composable
fun TextF(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = singleLine, modifier = modifier)
}

@Composable
fun DateButton(label: String, date: LocalDate?, max: LocalDate? = null, onPick: (LocalDate) -> Unit) {
    val ctx = LocalContext.current
    PickButton("${label}: ${date?.short() ?: t("seç")}", "📅") {
        val d = date ?: LocalDate.now()
        val dlg = DatePickerDialog(ctx, { _, y, m, day -> onPick(LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth)
        max?.let { dlg.datePicker.maxDate = it.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + 86_399_000 }
        dlg.show()
    }
}

@Composable
fun TimeButton(label: String, time: String, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    PickButton(if (label.isEmpty()) time else "${label}: ${time}", "🕒") {
        val t = try { LocalTime.parse(time) } catch (e: Exception) { LocalTime.of(9, 0) }
        TimePickerDialog(ctx, { _, h, m -> onPick("%02d:%02d".format(h, m)) }, t.hour, t.minute, true).show()
    }
}

/** Tarih/saat seçtiren düğme: ayar sayfasında büyük, öteki ekranlarda eskisi gibi. */
@Composable
private fun PickButton(text: String, icon: String, onClick: () -> Unit) {
    if (LocalBig.current) BigBtn("$icon $text", onClick = onClick) else OutlinedButton(onClick = onClick) { Text(text) }
}

@Composable
fun AlertCard(level: Int, title: String, text: String) {
    val c = when (level) { 3 -> Pal.red; 2 -> Pal.warn; else -> Pal.follicular }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = c.copy(alpha = 0.13f))
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = c)
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun Kv(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(v, fontWeight = FontWeight.Medium)
    }
}

val DISCLAIMER: String get() = t("AKLIMDA tıbbi tanı ve tedavi aracı değildir, doğum kontrol yöntemi olarak kullanılamaz. Tahminler kişisel kayıtlarına dayanır. Sağlık kararların için hekimine veya eczacına danış.")
