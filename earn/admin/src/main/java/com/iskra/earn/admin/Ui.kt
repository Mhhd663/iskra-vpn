package com.iskra.earn.admin

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Query
import kotlinx.coroutines.launch

private val Blue = Color(0xFF3D94FF)
private val Green = Color(0xFF16C98A)
private val Red = Color(0xFFFF4D5E)
private val Gold = Color(0xFFFFB21E)

@Composable
fun AdminTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue, onPrimary = Color.White,
            background = Color(0xFF070B14), onBackground = Color(0xFFF4F7FF),
            surface = Color(0xFF111A2E), onSurface = Color(0xFFF4F7FF),
            surfaceVariant = Color(0xFF17223A), onSurfaceVariant = Color(0xFF8D9BB8),
            error = Red,
        ),
        content = content,
    )
}

@Composable
private fun cardColors() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)

@Composable
fun Root() {
    var user by remember { mutableStateOf(Repo.auth.currentUser) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { user = it.currentUser }
        Repo.auth.addAuthStateListener(l)
        onDispose { Repo.auth.removeAuthStateListener(l) }
    }
    Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
        if (user == null) LoginScreen() else MainScreen()
    }
}

@Composable
fun LoginScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🛠", fontSize = 52.sp)
        Text(stringResource(R.string.app_name), fontSize = 26.sp, fontWeight = FontWeight.Black, color = Blue)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(email, { email = it }, label = { Text(stringResource(R.string.email)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(pass, { pass = it }, label = { Text(stringResource(R.string.password)) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !busy && email.isNotBlank() && pass.isNotEmpty(), modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        if (!Repo.login(email, pass)) Toast.makeText(ctx, ctx.getString(R.string.not_admin), Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        Toast.makeText(ctx, ctx.getString(R.string.error, e.message ?: ""), Toast.LENGTH_LONG).show()
                    } finally { busy = false }
                }
            },
        ) { Text(stringResource(R.string.login)) }
    }
}

@Composable
fun MainScreen() {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var users by remember { mutableStateOf(listOf<UserRow>()) }
    var tasks by remember { mutableStateOf(listOf<TaskRow>()) }
    var wds by remember { mutableStateOf(listOf<WdRow>()) }
    var cfg by remember { mutableStateOf<Map<String, Any>>(emptyMap()) }
    var usersTotal by remember { mutableStateOf("…") }

    DisposableEffect(Unit) {
        val db = Repo.db
        val err = { e: Exception? -> if (e != null) Toast.makeText(ctx, ctx.getString(R.string.error, e.message ?: ""), Toast.LENGTH_LONG).show() }
        val regs = listOf(
            db.collection("users").orderBy("createdAt", Query.Direction.DESCENDING).limit(300).addSnapshotListener { s, e ->
                err(e)
                if (s != null) users = s.documents.map {
                    UserRow(it.id, it.getString("name") ?: "", it.getString("email") ?: "", it.getLong("points") ?: 0L, it.getBoolean("banned") ?: false)
                }
            },
            db.collection("tasks").addSnapshotListener { s, e ->
                err(e)
                if (s != null) tasks = s.documents.map {
                    TaskRow(it.id, it.getString("title") ?: "", it.getString("desc") ?: "", it.getString("url") ?: "", it.getLong("reward") ?: 0L, it.getBoolean("active") ?: false)
                }
            },
            db.collection("withdrawals").orderBy("createdAt", Query.Direction.DESCENDING).limit(200).addSnapshotListener { s, e ->
                err(e)
                if (s != null) wds = s.documents.map {
                    WdRow(it.id, it.getString("uid") ?: "", it.getString("name") ?: "", it.getString("email") ?: "", it.getLong("points") ?: 0L,
                        it.getString("method") ?: "", it.getString("account") ?: "", it.getString("status") ?: "pending", it.getString("note") ?: "")
                }
            },
            db.collection("config").document("app").addSnapshotListener { s, _ -> if (s != null) cfg = s.data ?: emptyMap() },
        )
        onDispose { regs.forEach { it.remove() } }
    }
    LaunchedEffect(Unit) { usersTotal = try { Repo.usersCount().toString() } catch (_: Exception) { "?" } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), fontWeight = FontWeight.Black, color = Blue, modifier = Modifier.weight(1f))
            TextButton(onClick = { Repo.auth.signOut() }) { Text(stringResource(R.string.logout)) }
        }
        Column(Modifier.weight(1f)) {
            when (tab) {
                0 -> OverviewTab(usersTotal, wds)
                1 -> UsersTab(users)
                2 -> TasksTab(tasks)
                3 -> PayoutsTab(wds)
                else -> SettingsTab(cfg)
            }
        }
        NavigationBar {
            NavigationBarItem(tab == 0, { tab = 0 }, { Text("📊") }, label = { Text(stringResource(R.string.tab_overview), fontSize = 10.sp, maxLines = 1) })
            NavigationBarItem(tab == 1, { tab = 1 }, { Text("👥") }, label = { Text(stringResource(R.string.tab_users), fontSize = 10.sp, maxLines = 1) })
            NavigationBarItem(tab == 2, { tab = 2 }, { Text("✅") }, label = { Text(stringResource(R.string.tab_tasks), fontSize = 10.sp, maxLines = 1) })
            NavigationBarItem(tab == 3, { tab = 3 }, { Text("💸") }, label = { Text(stringResource(R.string.tab_payouts), fontSize = 10.sp, maxLines = 1) })
            NavigationBarItem(tab == 4, { tab = 4 }, { Text("⚙️") }, label = { Text(stringResource(R.string.tab_settings), fontSize = 10.sp, maxLines = 1) })
        }
    }
}

@Composable
private fun OverviewTab(usersTotal: String, wds: List<WdRow>) {
    val pending = wds.filter { it.status == "pending" }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth(), colors = cardColors()) { Text(stringResource(R.string.users_count, usersTotal), Modifier.padding(20.dp), fontSize = 20.sp, fontWeight = FontWeight.Black) }
        Card(Modifier.fillMaxWidth(), colors = cardColors()) { Text(stringResource(R.string.pending_count, pending.size), Modifier.padding(20.dp), fontSize = 20.sp, fontWeight = FontWeight.Black, color = Gold) }
        Card(Modifier.fillMaxWidth(), colors = cardColors()) { Text(stringResource(R.string.pending_points, pending.sumOf { it.points }.toInt()), Modifier.padding(20.dp), fontSize = 20.sp, fontWeight = FontWeight.Black) }
    }
}

@Composable
private fun UsersTab(users: List<UserRow>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf<UserRow?>(null) }
    var delta by remember { mutableStateOf("") }
    val shown = users.filter { q.isBlank() || it.name.contains(q, true) || it.email.contains(q, true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(q, { q = it }, label = { Text(stringResource(R.string.search)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { u ->
                Card(onClick = { sel = u; delta = "" }, modifier = Modifier.fillMaxWidth(), colors = cardColors()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.name, fontWeight = FontWeight.Bold)
                            Text(u.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${u.points} ${stringResource(R.string.points)}", color = if (u.banned) Red else Gold, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
    val u = sel
    if (u != null) {
        AlertDialog(
            onDismissRequest = { sel = null },
            title = { Text(u.name) },
            text = {
                Column {
                    Text(u.email, fontSize = 12.sp)
                    Text("${u.points} ${stringResource(R.string.points)}", fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(delta, { delta = it.filter { c -> c.isDigit() || c == '-' }.take(9) }, label = { Text(stringResource(R.string.adjust)) }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            try { Repo.setBanned(u.id, !u.banned); sel = null } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "", Toast.LENGTH_LONG).show() }
                        }
                    }) { Text(stringResource(if (u.banned) R.string.unban else R.string.ban)) }
                }
            },
            confirmButton = {
                TextButton(enabled = (delta.toLongOrNull() ?: 0L) != 0L, onClick = {
                    scope.launch {
                        try { Repo.adjustPoints(u.id, delta.toLong()); sel = null } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "", Toast.LENGTH_LONG).show() }
                    }
                }) { Text(stringResource(R.string.apply)) }
            },
            dismissButton = { TextButton(onClick = { sel = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}

@Composable
private fun TasksTab(tasks: List<TaskRow>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<TaskRow?>(null) }
    var adding by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("+ " + stringResource(R.string.add_task)) }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tasks, key = { it.id }) { t ->
                Card(onClick = { editing = t }, modifier = Modifier.fillMaxWidth(), colors = cardColors()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.title, fontWeight = FontWeight.Bold)
                            Text(t.url, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Text(stringResource(if (t.active) R.string.active else R.string.inactive), fontSize = 12.sp, color = if (t.active) Green else Red)
                        }
                        Text("+${t.reward}", color = Gold, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
    if (adding || editing != null) {
        val t = editing
        var title by remember(t) { mutableStateOf(t?.title ?: "") }
        var desc by remember(t) { mutableStateOf(t?.desc ?: "") }
        var url by remember(t) { mutableStateOf(t?.url ?: "") }
        var reward by remember(t) { mutableStateOf(t?.reward?.toString() ?: "") }
        var active by remember(t) { mutableStateOf(t?.active ?: true) }
        val close = { adding = false; editing = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.add_task)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.title)) }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text(stringResource(R.string.desc)) })
                    OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.url)) }, singleLine = true)
                    OutlinedTextField(reward, { reward = it.filter { c -> c.isDigit() }.take(7) }, label = { Text(stringResource(R.string.reward)) }, singleLine = true)
                    OutlinedButton(onClick = { active = !active }) { Text(stringResource(if (active) R.string.active else R.string.inactive)) }
                    if (t != null) TextButton(onClick = {
                        scope.launch { try { Repo.deleteTask(t.id); close() } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "", Toast.LENGTH_LONG).show() } }
                    }) { Text(stringResource(R.string.delete), color = Red) }
                }
            },
            confirmButton = {
                TextButton(enabled = title.isNotBlank() && url.startsWith("http") && (reward.toLongOrNull() ?: 0L) > 0, onClick = {
                    scope.launch {
                        try { Repo.saveTask(t?.id, title.trim(), desc.trim(), url.trim(), reward.toLong(), active); close() }
                        catch (e: Exception) { Toast.makeText(ctx, e.message ?: "", Toast.LENGTH_LONG).show() }
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PayoutsTab(wds: List<WdRow>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sorted = wds.sortedBy { if (it.status == "pending") 0 else 1 }
    var note by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(sorted, key = { it.id }) { w ->
            val (label, col) = when (w.status) {
                "paid" -> stringResource(R.string.status_paid) to Green
                "rejected" -> stringResource(R.string.status_rejected) to Red
                else -> stringResource(R.string.status_pending) to Gold
            }
            Card(Modifier.fillMaxWidth(), colors = cardColors()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${w.name} · ${w.email}", fontWeight = FontWeight.Bold)
                    Text("${w.points} ${stringResource(R.string.points)} · ${w.method}", color = Gold, fontWeight = FontWeight.Black)
                    Text(w.account, fontSize = 13.sp)
                    Text(label, color = col, fontWeight = FontWeight.Black)
                    if (w.status == "pending") {
                        OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            Button(onClick = {
                                scope.launch { try { Repo.markPaid(w, note); note = "" } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "", Toast.LENGTH_LONG).show() } }
                            }) { Text(stringResource(R.string.paid)) }
                            OutlinedButton(onClick = {
                                scope.launch { try { Repo.reject(w, note); note = "" } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "", Toast.LENGTH_LONG).show() } }
                            }) { Text(stringResource(R.string.reject), color = Red) }
                        }
                    } else if (w.note.isNotBlank()) Text(w.note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(cfg: Map<String, Any>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun v(k: String, d: String) = (cfg[k] ?: d).toString()
    var checkin by remember(cfg) { mutableStateOf(v("checkinReward", "10")) }
    var ad by remember(cfg) { mutableStateOf(v("adReward", "5")) }
    var ads by remember(cfg) { mutableStateOf(v("adsPerDay", "10")) }
    var wheel by remember(cfg) { mutableStateOf(v("wheelMax", "20")) }
    var minW by remember(cfg) { mutableStateOf(v("minWithdraw", "5000")) }
    var ppd by remember(cfg) { mutableStateOf(v("pointsPerDollar", "1000")) }
    var methods by remember(cfg) { mutableStateOf(v("methods", "PayPal, USDT")) }
    fun num(s: String) = s.filter { it.isDigit() }.take(9)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(stringResource(R.string.settings_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
        item { OutlinedTextField(checkin, { checkin = num(it) }, label = { Text(stringResource(R.string.checkin_reward)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(ad, { ad = num(it) }, label = { Text(stringResource(R.string.ad_reward)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(ads, { ads = num(it) }, label = { Text(stringResource(R.string.ads_per_day)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(wheel, { wheel = num(it) }, label = { Text(stringResource(R.string.wheel_max)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(minW, { minW = num(it) }, label = { Text(stringResource(R.string.min_withdraw)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(ppd, { ppd = num(it) }, label = { Text(stringResource(R.string.points_per_dollar)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(methods, { methods = it }, label = { Text(stringResource(R.string.methods)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item {
            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                scope.launch {
                    try {
                        Repo.saveConfig(
                            mapOf(
                                "checkinReward" to (checkin.toLongOrNull() ?: 0L), "adReward" to (ad.toLongOrNull() ?: 0L),
                                "adsPerDay" to (ads.toLongOrNull() ?: 0L), "wheelMax" to (wheel.toLongOrNull() ?: 0L),
                                "minWithdraw" to (minW.toLongOrNull() ?: 0L), "pointsPerDollar" to (ppd.toLongOrNull() ?: 1000L),
                                "methods" to methods.trim(),
                            )
                        )
                        Toast.makeText(ctx, ctx.getString(R.string.saved), Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) { Toast.makeText(ctx, ctx.getString(R.string.error, e.message ?: ""), Toast.LENGTH_LONG).show() }
                }
            }) { Text(stringResource(R.string.save)) }
        }
    }
}
