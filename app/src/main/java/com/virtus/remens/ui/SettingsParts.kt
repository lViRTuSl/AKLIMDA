package com.virtus.remens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.virtus.remens.data.L.t

/*
 * Ayar sayfasının büyük parçaları. Hedef kullanıcı 65 yaş üstü: her düğme en az 56 dp, satırın tamamına dokunulabilir,
 * seçili olan hem renkle hem işaretle belli olur. LocalBig açıkken Section, SwitchRow, SingleChips, Stepper,
 * DateButton ve TimeButton da bu biçimde çizilir.
 */
val LocalBig = compositionLocalOf { false }

private val BtnShape = RoundedCornerShape(18.dp)

enum class Btn { MAIN, SOFT, DANGER }

/** Tam genişlikte büyük düğme. */
@Composable
fun BigBtn(text: String, kind: Btn = Btn.SOFT, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val colors = when (kind) {
        Btn.MAIN -> ButtonDefaults.buttonColors()
        Btn.SOFT -> ButtonDefaults.buttonColors(containerColor = cs.secondaryContainer, contentColor = cs.onSecondaryContainer)
        Btn.DANGER -> ButtonDefaults.buttonColors(containerColor = cs.errorContainer, contentColor = cs.onErrorContainer)
    }
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 58.dp), enabled = enabled, shape = BtnShape, colors = colors) {
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

/** Açık/kapalı satırı: satırın her yerine dokunulabilir. */
@Composable
fun BigSwitch(label: String, checked: Boolean, sub: String = "", onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(BtnShape).toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Alt alta büyük seçenekler: (değer, başlık, açıklama). */
@Composable
fun <T> BigChoices(options: List<Triple<T, String, String>>, value: T, onChange: (T) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label, sub) ->
            val sel = v == value
            Row(
                Modifier.fillMaxWidth().clip(BtnShape).background(if (sel) cs.primaryContainer else cs.surfaceContainerHigh)
                    .then(if (sel) Modifier.border(2.dp, cs.primary, BtnShape) else Modifier)
                    .selectable(sel, role = Role.RadioButton) { onChange(v) }
                    .heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(if (sel) cs.primary else cs.surface).then(if (sel) Modifier else Modifier.border(2.dp, cs.outline, CircleShape)),
                    contentAlignment = Alignment.Center) { if (sel) Text("✓", color = cs.onPrimary, fontWeight = FontWeight.Bold) }
                Column(Modifier.padding(start = 12.dp)) {
                    val c = if (sel) cs.onPrimaryContainer else cs.onSurface
                    Text(label, style = MaterialTheme.typography.titleMedium, color = c)
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = if (sel) c else cs.onSurfaceVariant)
                }
            }
        }
    }
}

/** Kısa seçenekler (30 dk, 45 dk...) yan yana, eşit genişlikte. */
@Composable
fun <T> BigSegments(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) ->
            val sel = v == value
            Box(
                Modifier.weight(1f).heightIn(min = 56.dp).clip(BtnShape).background(if (sel) cs.primary else cs.surfaceContainerHigh)
                    .selectable(sel, role = Role.RadioButton) { onChange(v) }.padding(4.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = if (sel) cs.onPrimary else cs.onSurface) }
        }
    }
}

/** Sayı ayarı: üstte adı, altında büyük − ve + düğmeleri. */
@Composable
fun BigStepper(label: String, value: Int, range: IntRange, step: Int, suffix: String, onChange: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().clip(BtnShape).background(cs.surfaceContainerHigh).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun key(sign: String, desc: String, next: Int) = Button(
                onClick = { onChange(next) }, enabled = next != value, shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(64.dp, 52.dp).semantics { contentDescription = "$label: $desc" }
            ) { Text(sign, style = MaterialTheme.typography.headlineMedium) }
            key("−", t("Azalt"), (value - step).coerceIn(range))
            Text("$value$suffix", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            key("+", t("Artır"), (value + step).coerceIn(range))
        }
    }
}

/** Küçük gri açıklama. */
@Composable
fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Ayar sayfasındaki sekme. */
data class SetTab(val id: String, val icon: String, val label: String, val alert: Boolean = false)

/** Hep görünen büyük sekmeler: üst sıra hatırlatma konuları, alt sıra uygulama ayarları. Yatay ekranda tek sıra. */
@Composable
fun SettingsTabs(top: List<SetTab>, bottom: List<SetTab>, current: String, onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val low = LocalConfiguration.current.screenHeightDp < 500
    // Telefonun yazı boyutu çok büyükse sekme adı kutudan taşmasın
    val d = LocalDensity.current
    val labelSize = with(d) { (14f * minOf(d.fontScale, 1.15f)).dp.toSp() }
    val iconSize = with(d) { 24.dp.toSp() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (if (low) listOf(top + bottom) else listOf(top, bottom)).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tab ->
                    val sel = tab.id == current
                    Box(
                        Modifier.weight(1f).height(if (low) 58.dp else 70.dp).clip(BtnShape).background(if (sel) cs.primary else cs.surfaceContainerHigh)
                            .selectable(sel, role = Role.Tab) { onPick(tab.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(tab.icon, fontSize = iconSize, lineHeight = iconSize * 1.3f)
                            Text(tab.label, fontSize = labelSize, lineHeight = labelSize * 1.4f, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = if (sel) cs.onPrimary else cs.onSurface)
                        }
                        if (tab.alert) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(cs.error), contentAlignment = Alignment.Center) {
                            Text("!", fontSize = labelSize, fontWeight = FontWeight.Bold, color = cs.onError)
                        }
                    }
                }
            }
        }
    }
}
