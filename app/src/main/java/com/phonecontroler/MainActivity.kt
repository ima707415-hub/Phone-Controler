package com.phonecontroler

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import rikka.shizuku.Shizuku

private val Bg = Color(0xFF10131B)
private val Panel = Color(0xFF1B2130)
private val Accent = Color(0xFF718BFF)
private const val SHIZUKU_PERMISSION_REQUEST = 1001

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Panel)) { PhoneApp() } }
    }
}

@Composable
private fun PhoneApp() {
    val context = LocalContext.current
    var page by remember { mutableStateOf(0) }
    val titles = listOf("Обзор", "Память", "Приложения", "Устройство")
    Scaffold(containerColor = Bg, bottomBar = {
        NavigationBar(containerColor = Panel) {
            val icons = listOf(Icons.Default.Home, Icons.Default.Memory, Icons.Default.Apps, Icons.Default.Info)
            titles.forEachIndexed { i, title -> NavigationBarItem(selected = page == i, onClick = { page = i }, icon = { Icon(icons[i], null) }, label = { Text(title) }) }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(18.dp))
            Text("PHONE CONTROLER", style = MaterialTheme.typography.labelLarge, color = Accent, fontWeight = FontWeight.Bold)
            Text(titles[page], style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            when (page) {
                0 -> Overview(context)
                1 -> MemoryPage(context)
                2 -> AppsPage(context)
                else -> DevicePage(context)
            }
        }
    }
}

@Composable
private fun Tile(title: String, value: String, detail: String = "") {
    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = Accent, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (detail.isNotBlank()) Text(detail, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ShizukuPanel() {
    var binder by remember { mutableStateOf(runCatching { Shizuku.pingBinder() }.getOrDefault(false)) }
    var granted by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Проверка Shizuku…") }

    val binderReceived = remember {
        Shizuku.OnBinderReceivedListener {
            binder = true
            granted = runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
            message = if (granted) "Разрешение уже выдано" else "Shizuku запущен. Запроси разрешение."
        }
    }
    val binderDead = remember {
        Shizuku.OnBinderDeadListener {
            binder = false
            granted = false
            message = "Соединение с Shizuku потеряно"
        }
    }
    val permissionResult = remember {
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_REQUEST) {
                granted = grantResult == PackageManager.PERMISSION_GRANTED
                message = if (granted) "Разрешение Shizuku выдано" else "Разрешение не выдано"
            }
        }
    }

    DisposableEffect(Unit) {
        Shizuku.addBinderReceivedListener(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        binder = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (binder) {
            granted = runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
            message = if (granted) "Разрешение уже выдано" else "Shizuku запущен. Запроси разрешение."
        } else {
            message = "Сначала запусти Shizuku"
        }
        onDispose {
            Shizuku.removeBinderReceivedListener(binderReceived)
            Shizuku.removeBinderDeadListener(binderDead)
            Shizuku.removeRequestPermissionResultListener(permissionResult)
        }
    }

    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Shizuku", color = Accent, style = MaterialTheme.typography.labelLarge)
            Text(
                when {
                    !binder -> "Не подключён"
                    granted -> "Подключён · разрешение выдано"
                    else -> "Работает · нужно разрешение"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(message, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (binder && !granted) {
                        runCatching { Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST) }
                            .onFailure { message = "Не удалось запросить разрешение: ${it.message ?: "ошибка"}" }
                    }
                },
                enabled = binder && !granted,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (granted) "Разрешение получено" else "Запросить разрешение Shizuku")
            }
        }
    }
}

@Composable
private fun Overview(context: Context) {
    val battery = context.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    val am = context.getSystemService(ActivityManager::class.java)
    val mi = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
    val stat = StatFs(Environment.getDataDirectory().path)
    val total = stat.totalBytes / 1024 / 1024 / 1024
    val free = stat.availableBytes / 1024 / 1024 / 1024
    LazyColumn {
        item { Tile("Устройство", Build.MODEL, "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}") }
        item { Tile("Батарея", if (battery >= 0) "$battery%" else "Нет данных") }
        item { Tile("Оперативная память", "${(mi.totalMem-mi.availMem)/1024/1024} / ${mi.totalMem/1024/1024} МБ", "Свободно ${mi.availMem/1024/1024} МБ") }
        item { Tile("Хранилище", "${total-free} / $total ГБ", "Свободно $free ГБ") }
        item { itemShizukuPanel() }
    }
}

@Composable
private fun itemShizukuPanel() {
    ShizukuPanel()
}

@Composable
private fun MemoryPage(context: Context) {
    val am = context.getSystemService(ActivityManager::class.java)
    val mi = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
    val used = (mi.totalMem-mi.availMem).coerceAtLeast(0)
    Column {
        Tile("Используется RAM", "${used/1024/1024} МБ")
        Tile("Всего RAM", "${mi.totalMem/1024/1024} МБ")
        Tile("Доступно", "${mi.availMem/1024/1024} МБ")
        LinearProgressIndicator(progress = { if (mi.totalMem > 0) used.toFloat()/mi.totalMem else 0f }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Text("Показатели Android. Приложение не завершает процессы и не очищает память принудительно.", color = Color.LightGray)
    }
}

private data class AppEntry(val label: String, val packageName: String, val system: Boolean)

@Composable
private fun AppsPage(context: Context) {
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    val pm = context.packageManager
    val apps = remember {
        pm.getInstalledApplications(0).map {
            AppEntry(pm.getApplicationLabel(it).toString(), it.packageName,
                (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0)
        }.sortedBy { it.label.lowercase() }
    }
    Column {
        OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Поиск приложений") }, singleLine = true)
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Checkbox(showSystem, { showSystem = it })
            Text("Показывать системные")
        }
        LazyColumn {
            items(apps.filter { (showSystem || !it.system) && (it.label.contains(query, true) || it.packageName.contains(query, true)) }) { app ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(app.label, fontWeight = FontWeight.SemiBold)
                        Text(app.packageName, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        Text(if (app.system) "Системное приложение" else "Пользовательское приложение", color = Accent, style = MaterialTheme.typography.labelSmall)
                        Row {
                            TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))) }) { Text("Информация") }
                            if (!app.system && app.packageName != context.packageName) TextButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
                            }) { Text("Удалить") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DevicePage(context: Context) {
    val stat = StatFs(Environment.getDataDirectory().path)
    LazyColumn {
        item { Tile("Модель", Build.MODEL) }
        item { Tile("Производитель", Build.MANUFACTURER) }
        item { Tile("Устройство", Build.DEVICE) }
        item { Tile("Версия Android", Build.VERSION.RELEASE, "SDK ${Build.VERSION.SDK_INT}") }
        item { Tile("Сборка", Build.DISPLAY) }
        item { Tile("Архитектура", Build.SUPPORTED_ABIS.joinToString()) }
        item { Tile("Хранилище", "${stat.totalBytes/1024/1024/1024} ГБ всего", "${stat.availableBytes/1024/1024/1024} ГБ доступно") }
    }
}
