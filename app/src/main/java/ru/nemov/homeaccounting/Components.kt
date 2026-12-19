package ru.nemov.homeaccounting

import android.app.Application
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource as s
import androidx.compose.ui.text.font.FontWeight.Companion.SemiBold
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import ru.nemov.homeaccounting.data.*
import java.time.*
import java.time.format.DateTimeFormatter

internal val green = Color(0xFF00675D)
internal val mint = Color(0xFFD2F3E8)
internal val ink = Color(0xFF142D30)
internal val muted = Color(0xFF506669)
internal val red = Color(0xFFA12F26)
internal val line = Color(0xFFD6E1DE)
internal val paper = Color(0xFFF4F7F6)
internal val panelShape = RoundedCornerShape(20.dp)
internal val fieldShape = RoundedCornerShape(12.dp)

@Composable
internal fun money(value: Long): String {
    val digits = value.input().split(',')
    val whole = digits[0].removePrefix("-").reversed().chunked(3).joinToString(" ").reversed()
    val decimal = digits.getOrNull(1)?.padEnd(2, '0')?.let { ",$it" }.orEmpty()
    return s(R.string.rub, (if (value < 0) "−" else "") + whole + decimal)
}

internal fun monthName(value: String) = YearMonth.parse(value)
    .format(DateTimeFormatter.ofPattern("LLLL yyyy", russian)).replaceFirstChar { it.uppercase() }

@Composable
internal fun Glyph(id: Int, label: String? = null, color: Color = ink) =
    Icon(painterResource(id), label, tint = color)

@Composable
internal fun Panel(click: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val base = Modifier.fillMaxWidth().clip(panelShape).background(Color.White)
    Column((if (click != null) base.clickable(onClick = click) else base).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
internal fun Hero(title: String, value: Long, subtitle: String, icon: Int? = null) {
    Box(Modifier.fillMaxWidth().clip(panelShape).background(Color(0xFF064F4E))) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width - 32.dp.toPx(), 20.dp.toPx())
            for (r in listOf(96, 114)) drawCircle(Color.White.copy(alpha = .045f),
                r.dp.toPx(), center, style = Stroke(18.dp.toPx()))
        }
        Column(Modifier.padding(20.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp)
            Text(money(value), Modifier.padding(top = 6.dp, bottom = 16.dp),
                color = Color.White, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(subtitle, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, lineHeight = 19.sp)
                if (icon != null) Glyph(icon, color = Color.White)
            }
        }
    }
}

@Composable
internal fun Heading(text: String, color: Color = ink) =
    Text(text, fontSize = 18.sp, fontWeight = SemiBold, color = color)

@Composable
internal fun Caption(text: String) = Text(text, fontSize = 14.sp, lineHeight = 18.sp, color = muted)

@Composable
internal fun Tile(icon: Int, name: String, detail: String, value: String? = null,
                  positive: Boolean = false, click: () -> Unit) {
    Panel(click) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val warm = icon == R.drawable.ic_bus || icon == R.drawable.ic_cash
            Box(Modifier.size(40.dp).background(if (warm) Color(0xFFFFDFCC) else mint, fieldShape),
                contentAlignment = Alignment.Center) {
                Glyph(icon, color = if (warm) Color(0xFF9A461D) else green)
            }
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = SemiBold)
                Caption(detail)
            }
            if (value == null) Glyph(R.drawable.ic_next)
            else Text(value, Modifier.widthIn(max = 145.dp), color = if (positive) green else ink,
                fontSize = 15.sp, fontWeight = SemiBold)
        }
    }
}

@Composable
internal fun Detail(label: Int, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(.45f)) { Caption(s(label)) }
        Text(value, Modifier.weight(.55f), textAlign = androidx.compose.ui.text.style.TextAlign.End,
            fontWeight = SemiBold, fontSize = 15.sp)
    }
}

@Composable
internal fun Action(text: String, bg: Color = green, enabled: Boolean = true, click: () -> Unit) {
    Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg,
            contentColor = if (bg == green) Color.White else green),
        border = if (bg == Color.White) BorderStroke(1.dp, line) else null) {
        Text(text, fontSize = 16.sp, fontWeight = SemiBold)
    }
}

@Composable
internal fun Field(label: Int, value: String, error: Int = 0, hint: Int = 0,
                   keyboard: KeyboardType = KeyboardType.Text, change: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Caption(s(label))
        OutlinedTextField(value, change, Modifier.fillMaxWidth(), shape = fieldShape,
            singleLine = true, isError = error != 0,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            placeholder = { if (hint != 0) Text(s(hint)) },
            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White, unfocusedBorderColor = Color(0xFF829895)))
        if (error != 0) Text(s(error), color = red, fontSize = 14.sp)
    }
}

@Composable
internal fun <T> Pick(label: Int, value: T, options: Map<T, String>, error: Int = 0, change: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Caption(s(label))
        Box {
            Row(Modifier.fillMaxWidth().clip(fieldShape).background(Color.White)
                .border(1.dp, if (error != 0) red else Color(0xFF829895), fieldShape)
                .clickable { open = true }.heightIn(min = 50.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(options[value] ?: s(R.string.choose), Modifier.weight(1f))
                Text("⌄")
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (key, text) ->
                    DropdownMenuItem(text = { Text(text) }, onClick = { open = false; change(key) })
                }
            }
        }
        if (error != 0) Text(s(error), color = red, fontSize = 14.sp)
    }
}

@Composable
internal fun Period(month: String, label: Int = R.string.period, change: (String) -> Unit) {
    val current = YearMonth.parse(month)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Caption(s(label))
        Row(Modifier.fillMaxWidth().background(Color.White, fieldShape).border(1.dp, muted, fieldShape),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ change(current.minusMonths(1).toString()) }, enabled = month != "0001-01") {
                Glyph(R.drawable.ic_back, s(R.string.prev_month))
            }
            Text(monthName(month))
            IconButton({ change(current.plusMonths(1).toString()) }, enabled = month != "9999-12") {
                Glyph(R.drawable.ic_next, s(R.string.next_month))
            }
        }
    }
}

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}
