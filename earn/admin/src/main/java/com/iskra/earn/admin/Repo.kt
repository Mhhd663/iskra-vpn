package com.iskra.earn.admin

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

data class UserRow(val id: String, val name: String, val email: String, val points: Long, val banned: Boolean)
data class TaskRow(val id: String, val title: String, val desc: String, val url: String, val reward: Long, val active: Boolean)
data class WdRow(val id: String, val uid: String, val name: String, val email: String, val points: Long, val method: String, val account: String, val status: String, val note: String)

object Repo {
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    // Signs in and checks that the account is listed in the "admins" collection.
    suspend fun login(email: String, pass: String): Boolean {
        val r = auth.signInWithEmailAndPassword(email.trim(), pass).await()
        val uid = r.user!!.uid
        val ok = try { db.collection("admins").document(uid).get().await().exists() } catch (_: Exception) { false }
        if (!ok) auth.signOut()
        return ok
    }

    suspend fun usersCount(): Long = db.collection("users").count().get(AggregateSource.SERVER).await().count

    suspend fun adjustPoints(uid: String, delta: Long) {
        db.collection("users").document(uid).update("points", FieldValue.increment(delta)).await()
    }

    suspend fun setBanned(uid: String, banned: Boolean) {
        db.collection("users").document(uid).update("banned", banned).await()
    }

    suspend fun saveTask(id: String?, title: String, desc: String, url: String, reward: Long, active: Boolean) {
        val data = mapOf("title" to title, "desc" to desc, "url" to url, "reward" to reward, "active" to active)
        if (id == null) db.collection("tasks").add(data + ("createdAt" to FieldValue.serverTimestamp())).await()
        else db.collection("tasks").document(id).update(data).await()
    }

    suspend fun deleteTask(id: String) { db.collection("tasks").document(id).delete().await() }

    suspend fun markPaid(w: WdRow, note: String) {
        db.collection("withdrawals").document(w.id).update(mapOf("status" to "paid", "note" to note)).await()
    }

    suspend fun reject(w: WdRow, note: String) {
        db.runBatch { b ->
            b.update(db.collection("withdrawals").document(w.id), mapOf("status" to "rejected", "note" to note))
            b.update(db.collection("users").document(w.uid), "points", FieldValue.increment(w.points))
        }.await()
    }

    suspend fun saveConfig(data: Map<String, Any>) {
        db.collection("config").document("app").set(data).await()
    }
}
