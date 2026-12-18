package com.iskra.earn

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.TimeZone

data class Cfg(
    val checkinReward: Long = 0,
    val adReward: Long = 0,
    val adsPerDay: Long = 0,
    val wheelMax: Long = 0,
    val minWithdraw: Long = 0,
    val pointsPerDollar: Long = 1000,
    val methods: List<String> = emptyList(),
    val ready: Boolean = false,
)

data class TaskItem(val id: String, val title: String, val desc: String, val url: String, val reward: Long)
data class WdItem(val id: String, val points: Long, val method: String, val status: String, val note: String, val at: Long)
data class Me(val name: String, val points: Long, val banned: Boolean)

object Repo {
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    // Day number in UTC as yyyymmdd. Firestore rules use the same format with request.time.
    fun today(): Long {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        return c.get(Calendar.YEAR) * 10000L + (c.get(Calendar.MONTH) + 1) * 100L + c.get(Calendar.DAY_OF_MONTH)
    }

    suspend fun login(email: String, pass: String) {
        auth.signInWithEmailAndPassword(email.trim(), pass).await()
    }

    suspend fun register(name: String, email: String, pass: String) {
        val r = auth.createUserWithEmailAndPassword(email.trim(), pass).await()
        val uid = r.user!!.uid
        db.collection("users").document(uid).set(
            mapOf(
                "name" to name.trim().take(40),
                "email" to email.trim(),
                "points" to 0L,
                "banned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    // Records a claim and adds the points in ONE atomic batch. Firestore rules check both.
    suspend fun claim(uid: String, type: String, key: String, points: Long, extra: Map<String, Any> = emptyMap()) {
        val cid = "${uid}_$key"
        val claim = hashMapOf<String, Any>(
            "uid" to uid,
            "type" to type,
            "day" to today(),
            "points" to points,
            "at" to FieldValue.serverTimestamp(),
        )
        claim.putAll(extra)
        db.runBatch { b ->
            b.set(db.collection("claims").document(cid), claim)
            b.update(
                db.collection("users").document(uid),
                mapOf("points" to FieldValue.increment(points), "lastClaim" to cid)
            )
        }.await()
    }

    suspend fun requestWithdraw(uid: String, name: String, email: String, pts: Long, method: String, account: String) {
        val ref = db.collection("withdrawals").document()
        db.runBatch { b ->
            b.set(
                ref,
                mapOf(
                    "uid" to uid, "name" to name, "email" to email,
                    "points" to pts, "method" to method, "account" to account.trim(),
                    "status" to "pending", "note" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            b.update(
                db.collection("users").document(uid),
                mapOf("points" to FieldValue.increment(-pts), "lastWd" to ref.id)
            )
        }.await()
    }
}
