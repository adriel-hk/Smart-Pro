package com.example.security

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.MessageDigest
import java.security.SecureRandom

/** Vue d'un compte client. Aucune donnée de vente ou de bénéfice n'est lue. */
data class ManagedAccount(
    val uid: String,
    val email: String,
    val storeName: String,
    val city: String,
    val phone: String,
    val lastSeenAt: Long,
    val plan: String,
    val licenseEnd: Long,
    val extraUntil: Long,
    val blocked: Boolean
)

/**
 * Super administrateur. L'adresse ci-dessous ne sert qu'à afficher l'écran : la vraie protection est dans
 * firestore.rules, qui exige la même adresse, vérifiée par Google.
 */
object SuperAdmin {
    const val EMAIL = "massockjunior7@gmail.com"
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val TIMEOUT_MS = 20_000L
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun isCurrentUser(): Boolean {
        val user = Firebase.auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(EMAIL, ignoreCase = true)
    }

    private fun db(context: Context) =
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))

    /** Fiche de contact du compte, visible par le super administrateur. Un échec est ignoré. */
    suspend fun publishPresence(context: Context, storeName: String = "", city: String = "", phone: String = "") {
        val user = Firebase.auth.currentUser ?: return
        val data = mutableMapOf<String, Any>(
            "uid" to user.uid,
            "email" to (user.email ?: "").take(120),
            "lastSeenAt" to FieldValue.serverTimestamp()
        )
        if (storeName.isNotBlank()) data["storeName"] = storeName.take(160)
        if (city.isNotBlank()) data["city"] = city.take(100)
        if (phone.isNotBlank()) data["phone"] = phone.take(64)
        runCatching {
            withTimeout(TIMEOUT_MS) { db(context).collection("accounts").document(user.uid).set(data, SetOptions.merge()).await() }
        }
    }

    suspend fun loadAccounts(context: Context): Result<List<ManagedAccount>> = runCatching {
        withTimeout(TIMEOUT_MS) {
            val db = db(context)
            val accounts = db.collection("accounts").get(Source.SERVER).await().documents
            val controls = db.collection("account_controls").get(Source.SERVER).await().documents.associateBy { it.id }
            val trials = db.collection("license_trials").get(Source.SERVER).await().documents.associateBy { it.id }
            val claims = db.collection("license_claims").get(Source.SERVER).await().documents.groupBy { it.getString("uid").orEmpty() }
            accounts.map { a ->
                var end = 0L
                var plan = ""
                claims[a.id].orEmpty()
                    .mapNotNull { d -> d.getTimestamp("activatedAt")?.toDate()?.time?.let { it to (d.getString("plan") ?: "BOUTIQUE") } }
                    .sortedBy { it.first }
                    .forEach { (at, p) -> end = maxOf(end, at) + 30 * DAY_MS; plan = p }
                if (plan.isEmpty()) {
                    plan = "ESSAI"
                    end = trials[a.id]?.getTimestamp("startedAt")?.toDate()?.time?.plus(7 * DAY_MS) ?: 0L
                }
                val control = controls[a.id]
                val extra = control?.getLong("extraUntil") ?: 0L
                ManagedAccount(
                    uid = a.id,
                    email = a.getString("email").orEmpty(),
                    storeName = a.getString("storeName").orEmpty(),
                    city = a.getString("city").orEmpty(),
                    phone = a.getString("phone").orEmpty(),
                    lastSeenAt = a.getTimestamp("lastSeenAt")?.toDate()?.time ?: 0L,
                    plan = if (extra > end) "PROLONGÉ" else plan,
                    licenseEnd = maxOf(end, extra),
                    extraUntil = extra,
                    blocked = control?.getBoolean("blocked") ?: false
                )
            }.sortedByDescending { it.lastSeenAt }
        }
    }

    private suspend fun writeControl(context: Context, uid: String, data: Map<String, Any>) = runCatching {
        withTimeout(TIMEOUT_MS) { db(context).collection("account_controls").document(uid).set(data, SetOptions.merge()).await() }
        Unit
    }

    suspend fun setBlocked(context: Context, account: ManagedAccount, blocked: Boolean) =
        writeControl(context, account.uid, mapOf("blocked" to blocked))

    suspend fun extend(context: Context, account: ManagedAccount, days: Int) =
        writeControl(context, account.uid, mapOf("extraUntil" to maxOf(System.currentTimeMillis(), account.licenseEnd) + days * DAY_MS))

    /** Crée un code à usage unique. Seule son empreinte est enregistrée : notez le code affiché. */
    suspend fun createCode(context: Context, plan: String): Result<String> = runCatching {
        val random = SecureRandom()
        val part = { (1..4).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("") }
        val code = "SMART-$plan-${part()}-${part()}-${part()}"
        val hash = MessageDigest.getInstance("SHA-256").digest(code.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        withTimeout(TIMEOUT_MS) {
            db(context).collection("license_codes").document(hash)
                .set(mapOf("plan" to plan, "createdAt" to FieldValue.serverTimestamp())).await()
        }
        code
    }

    /** Un message vide retire l'annonce. */
    suspend fun publishAnnouncement(context: Context, message: String): Result<Unit> = runCatching {
        withTimeout(TIMEOUT_MS) {
            db(context).collection("announcements").document("current")
                .set(mapOf("message" to message.trim().take(500), "id" to System.currentTimeMillis())).await()
        }
        Unit
    }
}
