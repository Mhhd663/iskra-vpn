package com.iskra.earn

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Gold = Color(0xFFFFB21E)
private val Green = Color(0xFF16C98A)
private val Red = Color(0xFFFF4D5E)

@Composable
fun EarnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold, onPrimary = Color(0xFF1B1300),
            background = Color(0xFF070B14), onBackground = Color(0xFFF4F7FF),
            surface = Color(0xFF111A2E), onSurface = Color(0xFFF4F7FF),
            surfaceVariant = Color(0xFF17223A), onSurfaceVariant = Color(0xFF8D9BB8),
            secondary = Green, error = Red,
        ),
        content = content,
    )
}

@Composable
fun Root(act: Activity) {
    var user by remember { mutableStateOf(Repo.auth.currentUser) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { user = it.currentUser }
        Repo.auth.addAuthStateListener(l)
        onDispose { Repo.auth.removeAuthStateListener(l) }
    }
    Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
        val u = user
        if (u == null) AuthScreen() else MainScreen(act, u.uid)
    }
}

@Composable
fun AuthScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var reg by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("⚡", fontSize = 56.sp)
        Text(stringResource(R.string.app_name), fontSize = 28.sp, fontWeight = FontWeight.Black, color = Gold)
        Spacer(Modifier.height(24.dp))
        if (reg) {
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        OutlinedTextField(email, { email = it }, label = { Text(stringResource(R.string.email)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            pass, { pass = it }, label = { Text(stringResource(R.string.password)) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !busy && email.isNotBlank() && pass.length >= 6 && (!reg || name.isNotBlank()),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        if (reg) Repo.register(name, email, pass) else Repo.login(email, pass)
                    } catch (e: Exception) {
                        Toast.makeText(ctx, ctx.getString(R.string.error, e.message ?: ""), Toast.LENGTH_LONG).show()
                    } finally {
                        busy = false
                    }
                }
            },
        ) { Text(stringResource(if (reg) R.string.register else R.string.login)) }
        TextButton(onClick = { reg = !reg }) { Text(stringResource(if (reg) R.string.to_login else R.string.to_register)) }
    }
}

private fun cfgOf(d: DocumentSnapshot): Cfg {
    if (!d.exists()) return Cfg()
    fun l(k: String) = d.getLong(k) ?: 0L
    val methods = (d.getString("methods") ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
    return Cfg(
        l("checkinReward"), l("adReward"), l("adsPerDay"), l("wheelMax"), l("minWithdraw"),
        d.getLong("pointsPerDollar") ?: 1000L, methods, true,
    )
}

@Composable
fun MainScreen(act: Activity, uid: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var me by remember { mutableStateOf<Me?>(null) }
    var cfg by remember { mutableStateOf(Cfg()) }
    var tasks by remember { mutableStateOf(listOf<TaskItem>()) }
    var todayTypes by remember { mutableStateOf(listOf<String>()) }
    var doneTasks by remember { mutableStateOf(setOf<String>()) }
    var wds by remember { mutableStateOf(listOf<WdItem>()) }
    var tab by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val day = Repo.today()

    DisposableEffect(uid) {
        val db = Repo.db
        val regs = listOf(
            db.collection("users").document(uid).addSnapshotListener { s, _ ->
                if (s != null && s.exists()) me = Me(s.getString("name") ?: "", s.getLong("points") ?: 0L, s.getBoolean("banned") ?: false)
            },
            db.collection("config").document("app").addSnapshotListener { s, _ -> if (s != null) cfg = cfgOf(s) },
            db.collection("tasks").whereEqualTo("active", true).addSnapshotListener { s, _ ->
                if (s != null) tasks = s.documents.map {
                    TaskItem(it.id, it.getString("title") ?: "", it.getString("desc") ?: "", it.getString("url") ?: "", it.getLong("reward") ?: 0L)
                }
            },
            db.collection("claims").whereEqualTo("uid", uid).whereEqualTo("day", day).addSnapshotListener { s, _ ->
                if (s != null) todayTypes = s.documents.map { it.getString("type") ?: "" }
            },
            db.collection("claims").whereEqualTo("uid", uid).whereEqualTo("type", "task").addSnapshotListener { s, _ ->
                if (s != null) doneTasks = s.documents.mapNotNull { it.getString("taskId") }.toSet()
            },
            db.collection("withdrawals").whereEqualTo("uid", uid).addSnapshotListener { s, _ ->
                if (s != null) wds = s.documents.map {
                    WdItem(
                        it.id, it.getLong("points") ?: 0L, it.getString("method") ?: "", it.getString("status") ?: "pending",
                        it.getString("note") ?: "", it.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                    )
                }.sortedByDescending { it.at }
            },
        )
        onDispose { regs.forEach { it.remove() } }
    }

    fun toast(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_LONG).show()

    fun doClaim(type: String, key: String, pts: Long, extra: Map<String, Any> = emptyMap()) {
        if (!cfg.ready) { toast(ctx.getString(R.string.not_ready)); return }
        scope.launch {
            busy = true
            try {
                Repo.claim(uid, type, key, pts, extra)
                toast(ctx.getString(R.string.got_points, pts.toInt()))
            } catch (e: Exception) {
                toast(ctx.getString(R.string.error, e.message ?: ""))
            } finally {
                busy = false
            }
        }
    }

    val m = me
    if (m != null && m.banned) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.banned), color = Red, fontSize = 18.sp)
            TextButton(onClick = { Repo.auth.signOut() }) { Text(stringResource(R.string.logout)) }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.hello, m?.name ?: ""), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${m?.points ?: 0}", fontSize = 36.sp, fontWeight = FontWeight.Black, color = Gold)
                    Spacer(Modifier.padding(4.dp))
                    Text(stringResource(R.string.points), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = { Repo.auth.signOut() }) { Text(stringResource(R.string.logout)) }
        }
        Column(Modifier.weight(1f)) {
            when (tab) {
                0 -> HomeTab(act, cfg, todayTypes, busy, ::doClaim, ::toast, day)
                1 -> TasksTab(tasks, doneTasks, busy) { t -> doClaim("task", "task_${t.id}", t.reward, mapOf("taskId" to t.id)) }
                else -> WithdrawTab(uid, m, cfg, wds, ::toast)
            }
        }
        NavigationBar {
            NavigationBarItem(tab == 0, { tab = 0 }, { Text("🎁") }, label = { Text(stringResource(R.string.tab_home)) })
            NavigationBarItem(tab == 1, { tab = 1 }, { Text("✅") }, label = { Text(stringResource(R.string.tab_tasks)) })
            NavigationBarItem(tab == 2, { tab = 2 }, { Text("💸") }, label = { Text(stringResource(R.string.tab_withdraw)) })
        }
    }
}

@Composable
private fun BigCard(emoji: String, title: String, sub: String, button: String, enabled: Boolean, onClick: () -> Unit, emojiMod: Modifier = Modifier) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 34.sp, modifier = emojiMod)
            Spacer(Modifier.padding(6.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Black, fontSize = 16.sp)
                Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.5.sp)
            }
            Button(onClick = onClick, enabled = enabled) { Text(button) }
        }
    }
}

@Composable
private fun HomeTab(
    act: Activity, cfg: Cfg, todayTypes: List<String>, busy: Boolean,
    claim: (String, String, Long, Map<String, Any>) -> Unit, toast: (String) -> Unit, day: Long,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rot = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    val checked = todayTypes.contains("checkin")
    val wheeled = todayTypes.contains("wheel")
    val adsDone = todayTypes.count { it == "ad" }
    val adsMax = cfg.adsPerDay.toInt()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            BigCard(
                "📅", stringResource(R.string.checkin_title), stringResource(R.string.checkin_sub, cfg.checkinReward.toInt()),
                stringResource(if (checked) R.string.done_today else R.string.claim), !checked && !busy && cfg.ready,
                { claim("checkin", "checkin_$day", cfg.checkinReward, emptyMap()) },
            )
        }
        item {
            BigCard(
                "🎡", stringResource(R.string.wheel_title), stringResource(R.string.wheel_sub, cfg.wheelMax.toInt()),
                stringResource(if (wheeled) R.string.done_today else R.string.spin), !wheeled && !busy && !spinning && cfg.ready && cfg.wheelMax >= 1,
                {
                    scope.launch {
                        spinning = true
                        val prize = (1..cfg.wheelMax.toInt()).random().toLong()
                        rot.animateTo(rot.value + 1080f, tween(1800))
                        spinning = false
                        claim("wheel", "wheel_$day", prize, emptyMap())
                    }
                },
                Modifier.rotate(rot.value),
            )
        }
        item {
            BigCard(
                "🎬", stringResource(R.string.ad_title), stringResource(R.string.ad_sub, cfg.adReward.toInt(), adsDone, adsMax),
                stringResource(R.string.watch), !busy && cfg.ready && adsDone < adsMax,
                {
                    val n = adsDone + 1
                    Ads.showRewarded(
                        act,
                        onReward = { claim("ad", "ad_${day}_$n", cfg.adReward, mapOf("n" to n.toLong())) },
                        onFail = { toast(ctx.getString(R.string.ad_failed)) },
                    )
                },
            )
        }
        if (!cfg.ready) item { Text(stringResource(R.string.not_ready), color = Red) }
    }
}

@Composable
private fun TasksTab(tasks: List<TaskItem>, done: Set<String>, busy: Boolean, claim: (TaskItem) -> Unit) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val opened = remember { mutableMapOf<String, Long>() }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    if (tasks.isEmpty()) {
        Text(stringResource(R.string.no_tasks), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(tasks, key = { it.id }) { t ->
            val isDone = t.id in done
            val openedAt = opened[t.id]
            val ready = openedAt != null && now - openedAt >= 15_000
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text(t.title, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    if (t.desc.isNotBlank()) Text(t.desc, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isDone) {
                            Text("✅ " + stringResource(R.string.done), color = Green, fontWeight = FontWeight.Bold)
                        } else {
                            Button(onClick = {
                                opened[t.id] = System.currentTimeMillis()
                                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(t.url))) } catch (_: Exception) {}
                            }) { Text(stringResource(R.string.open_task)) }
                            Button(onClick = { claim(t) }, enabled = ready && !busy) { Text(stringResource(R.string.claim_task, t.reward.toInt())) }
                        }
                    }
                    if (!isDone && !ready) Text(stringResource(R.string.wait_task), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun WithdrawTab(uid: String, me: Me?, cfg: Cfg, wds: List<WdItem>, toast: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var amount by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val pts = amount.toLongOrNull() ?: 0L
    val chosen = method.ifEmpty { cfg.methods.firstOrNull() ?: "" }
    val ok = cfg.ready && me != null && pts >= cfg.minWithdraw && pts > 0 && pts <= me.points && account.isNotBlank() && chosen.isNotEmpty() && !busy
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(stringResource(R.string.min_withdraw, cfg.minWithdraw.toInt()), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.worth, cfg.pointsPerDollar.toInt()), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
        item {
            Text(stringResource(R.string.method), fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cfg.methods.forEach { mth -> FilterChip(selected = chosen == mth, onClick = { method = mth }, label = { Text(mth) }) }
            }
        }
        item { OutlinedTextField(account, { account = it }, label = { Text(stringResource(R.string.account)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() }.take(9) }, label = { Text(stringResource(R.string.amount)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item {
            Button(
                enabled = ok, modifier = Modifier.fillMaxWidth(),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val u = Repo.auth.currentUser
                            Repo.requestWithdraw(uid, me?.name ?: "", u?.email ?: "", pts, chosen, account)
                            amount = ""
                            toast(ctx.getString(R.string.request_sent))
                        } catch (e: Exception) {
                            toast(ctx.getString(R.string.error, e.message ?: ""))
                        } finally { busy = false }
                    }
                },
            ) { Text(stringResource(R.string.send_request)) }
        }
        item { Text(stringResource(R.string.my_requests), fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 8.dp)) }
        if (wds.isEmpty()) item { Text(stringResource(R.string.no_requests), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(wds, key = { it.id }) { w ->
            val (label, col) = when (w.status) {
                "paid" -> stringResource(R.string.status_paid) to Green
                "rejected" -> stringResource(R.string.status_rejected) to Red
                else -> stringResource(R.string.status_pending) to Gold
            }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${w.points} ${stringResource(R.string.points)} · ${w.method}", fontWeight = FontWeight.Bold)
                    Text(label, color = col, fontWeight = FontWeight.Black)
                    if (w.note.isNotBlank()) Text(w.note, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }
    }
}
