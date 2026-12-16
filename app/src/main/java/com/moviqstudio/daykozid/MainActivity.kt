package com.moviqstudio.daykozid

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

private val Green = Color(0xFF23865A)
private val DarkGreen = Color(0xFF155C3B)
private val PaleGreen = Color(0xFFEAF5EE)
private val Ink = Color(0xFF202923)
private val Muted = Color(0xFF78837C)

data class Plan(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val date: String,
    val time: String,
    val repeat: String = "Нет",
    val done: Boolean = false,
    val movedFrom: String = ""
)

class MainActivity : ComponentActivity() {
    private val requestPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { DayKozidApp() }
    }
}

private fun loadPlans(context: Context): MutableList<Plan> {
    val raw = context.getSharedPreferences("day_kozid", Context.MODE_PRIVATE).getString("plans", "[]") ?: "[]"
    val result = mutableListOf<Plan>()
    try {
        val array = JSONArray(raw)
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            result.add(Plan(
                id = o.optString("id", UUID.randomUUID().toString()),
                title = o.optString("title"),
                date = o.optString("date"),
                time = o.optString("time", "09:00"),
                repeat = o.optString("repeat", "Нет"),
                done = o.optBoolean("done", false),
                movedFrom = o.optString("movedFrom", "")
            ))
        }
    } catch (_: Exception) { }
    return result
}

private fun savePlans(context: Context, plans: List<Plan>) {
    val array = JSONArray()
    plans.forEach { p ->
        array.put(JSONObject().apply {
            put("id", p.id); put("title", p.title); put("date", p.date)
            put("time", p.time); put("repeat", p.repeat); put("done", p.done)
            put("movedFrom", p.movedFrom)
        })
    }
    context.getSharedPreferences("day_kozid", Context.MODE_PRIVATE).edit().putString("plans", array.toString()).apply()
}

private fun nextDate(date: LocalDate, repeat: String): LocalDate = when (repeat) {
    "Ежедневно" -> date.plusDays(1)
    "Через день" -> date.plusDays(2)
    "По будням" -> {
        var d = date.plusDays(1)
        while (d.dayOfWeek.value > 5) d = d.plusDays(1)
        d
    }
    "Еженедельно" -> date.plusWeeks(1)
    "Ежемесячно" -> date.plusMonths(1)
    else -> date
}

private fun scheduleReminder(context: Context, plan: Plan) {
    try {
        val parts = plan.time.split(":")
        val date = LocalDate.parse(plan.date)
        val time = LocalTime.of(parts[0].toInt(), parts[1].toInt())
        val trigger = date.atTime(time).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (trigger <= System.currentTimeMillis()) return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("title", plan.title)
            putExtra("id", plan.id.hashCode())
        }
        val pending = PendingIntent.getBroadcast(
            context, plan.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
    } catch (_: Exception) { }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayKozidApp() {
    val context = LocalContext.current
    val plans = remember { mutableStateListOf<Plan>().apply { addAll(loadPlans(context)) } }
    var showAdd by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf(LocalDate.now().toString()) }

    LaunchedEffect(Unit) {
        val today = LocalDate.now()
        val updated = plans.map { p ->
            if (!p.done && runCatching { LocalDate.parse(p.date).isBefore(today) }.getOrDefault(false)) {
                p.copy(date = today.toString(), movedFrom = p.date)
            } else p
        }
        plans.clear(); plans.addAll(updated); savePlans(context, plans)
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green, onPrimary = Color.White, secondary = DarkGreen,
            background = Color(0xFFF7FAF7), surface = Color.White,
            onBackground = Ink, onSurface = Ink
        )
    ) {
        Scaffold(
            containerColor = Color(0xFFF7FAF7),
            floatingActionButton = {
                FloatingActionButton(onClick = { showAdd = true }, containerColor = Green, contentColor = Color.White, shape = CircleShape) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить задачу")
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    NavigationBarItem(selected = !showStats, onClick = { showStats = false }, icon = { Icon(Icons.Default.EventAvailable, null) }, label = { Text("Планы") })
                    NavigationBarItem(selected = showStats, onClick = { showStats = true }, icon = { Icon(Icons.Default.Insights, null) }, label = { Text("Статистика") })
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("DAY KOZID", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text(if (showStats) "Твой прогресс" else "Мои планы", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    Box(Modifier.size(46.dp).background(PaleGreen, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                        Text("DK", color = Green, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (showStats) {
                    StatsScreen(plans)
                } else {
                    val today = LocalDate.now().toString()
                    val todays = plans.filter { it.date == today }.sortedBy { it.time }
                    val upcoming = plans.filter { it.date != today }.sortedWith(compareBy<Plan> { it.date }.thenBy { it.time })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), color = Muted, fontSize = 14.sp)
                            Text("${todays.count { it.done }} из ${todays.size} выполнено сегодня", color = DarkGreen, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = { selectedDay = today; showAdd = true }) { Text("＋ План") }
                    }
                    Spacer(Modifier.height(12.dp))
                    val totalToday = todays.size
                    val progress = if (totalToday == 0) 0f else todays.count { it.done }.toFloat() / totalToday
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(7.dp), color = Green, trackColor = PaleGreen)
                    Spacer(Modifier.height(20.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 90.dp)) {
                        item { SectionTitle("СЕГОДНЯ") }
                        if (todays.isEmpty()) item { EmptyCard("Пока нет планов на сегодня", "Нажми +, чтобы добавить первую задачу") }
                        items(todays, key = { it.id }) { plan ->
                            PlanCard(plan,
                                onDone = { togglePlan(context, plans, plan) },
                                onDelete = { plans.removeAll { it.id == plan.id }; savePlans(context, plans) })
                        }
                        if (upcoming.isNotEmpty()) {
                            item { Spacer(Modifier.height(8.dp)); SectionTitle("ДАЛЬШЕ") }
                            items(upcoming, key = { it.id }) { plan ->
                                PlanCard(plan,
                                    onDone = { togglePlan(context, plans, plan) },
                                    onDelete = { plans.removeAll { it.id == plan.id }; savePlans(context, plans) },
                                    showDate = true)
                            }
                        }
                    }
                }
            }
        }
        if (showAdd) {
            AddPlanDialog(
                initialDate = selectedDay,
                onDismiss = { showAdd = false },
                onSave = { title, date, time, repeat ->
                    val plan = Plan(title = title, date = date, time = time, repeat = repeat)
                    plans.add(plan); savePlans(context, plans); scheduleReminder(context, plan)
                    showAdd = false
                }
            )
        }
    }
}

private fun togglePlan(context: Context, plans: MutableList<Plan>, plan: Plan) {
    val index = plans.indexOfFirst { it.id == plan.id }
    if (index < 0) return
    if (!plan.done) {
        plans[index] = plan.copy(done = true)
        if (plan.repeat != "Нет") {
            val next = plan.copy(id = UUID.randomUUID().toString(), date = nextDate(LocalDate.parse(plan.date), plan.repeat).toString(), done = false, movedFrom = "")
            plans.add(next); scheduleReminder(context, next)
        }
    } else {
        plans[index] = plan.copy(done = false)
    }
    savePlans(context, plans)
}

@Composable
private fun SectionTitle(value: String) {
    Text(value, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
}

@Composable
private fun EmptyCard(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(18.dp)).padding(20.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun PlanCard(plan: Plan, onDone: () -> Unit, onDelete: () -> Unit, showDate: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(18.dp)).padding(horizontal = 13.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = plan.done, onCheckedChange = { onDone() }, colors = CheckboxDefaults.colors(checkedColor = Green))
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(plan.title, fontWeight = FontWeight.SemiBold, color = if (plan.done) Muted else Ink)
            Spacer(Modifier.height(3.dp))
            Text(
                (if (showDate) "${plan.date}  •  " else "") + plan.time + if (plan.repeat != "Нет") "  •  ${plan.repeat}" else "",
                color = Muted, fontSize = 12.sp
            )
            if (plan.movedFrom.isNotBlank()) Text("Перенесено с ${plan.movedFrom}", color = Green, fontSize = 11.sp)
        }
        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Muted) }
    }
}

@Composable
private fun StatsScreen(plans: List<Plan>) {
    val completed = plans.count { it.done }
    val total = plans.size
    val percent = if (total == 0) 0 else completed * 100 / total
    val today = LocalDate.now()
    val weekStart = today.minusDays(6)
    val week = plans.filter { runCatching { val d = LocalDate.parse(it.date); !d.isBefore(weekStart) && !d.isAfter(today) }.getOrDefault(false) }
    val weekDone = week.count { it.done }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Выполнено", completed.toString(), Modifier.weight(1f))
            StatTile("Всего задач", total.toString(), Modifier.weight(1f))
        }
        StatTile("Общий результат", "$percent%", Modifier.fillMaxWidth())
        Column(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(18.dp)).padding(18.dp)) {
            Text("Последние 7 дней", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text("$weekDone из ${week.size} задач выполнено", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(progress = { if (week.isEmpty()) 0f else weekDone.toFloat() / week.size }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Green, trackColor = PaleGreen)
        }
        Text("Данные хранятся на этом устройстве.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Color.White, RoundedCornerShape(18.dp)).padding(18.dp)) {
        Text(label, color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(7.dp))
        Text(value, color = Green, fontSize = 27.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPlanDialog(initialDate: String, onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(initialDate) }
    var time by remember { mutableStateOf("09:00") }
    var repeat by remember { mutableStateOf("Нет") }
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val options = listOf("Нет", "Ежедневно", "Через день", "По будням", "Еженедельно", "Ежемесячно")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый план", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Название задачи") }, singleLine = true)
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Дата (ГГГГ-ММ-ДД)") }, singleLine = true)
                OutlinedButton(onClick = {
                    val parts = time.split(":")
                    TimePickerDialog(context, { _, h, m -> time = "%02d:%02d".format(h, m) }, parts[0].toInt(), parts[1].toInt(), true).show()
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.NotificationsActive, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Время: $time")
                }
                ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = !menuOpen }) {
                    OutlinedTextField(value = repeat, onValueChange = {}, readOnly = true, label = { Text("Повтор") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuOpen) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                    ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        options.forEach { option ->
                            DropdownMenuItem(text = { Text(option) }, onClick = { repeat = option; menuOpen = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val validDate = runCatching { LocalDate.parse(date); true }.getOrDefault(false)
                if (title.isNotBlank() && validDate) onSave(title.trim(), date, time, repeat)
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
