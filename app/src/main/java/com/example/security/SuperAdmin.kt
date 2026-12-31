package com.example.security

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    val blocked: Boolean,
    /** Formule payée (« BOUTIQUE » / « ENTREPRISE »), vide pour un compte jamais activé. */
    val paidPlan: String = "",
    val paidEnd: Long = 0L,
    val note: String = ""
)

data class ActivationCode(val hash: String, val plan: String, val note: String, val createdAt: Long, val usedBy: String)

data class AdminLog(val action: String, val at: Long)

data class AdminData(
    val accounts: List<ManagedAccount>,
    val codes: List<ActivationCode>,
    val logs: List<AdminLog>,
    val config: AppConfig,
    val announcement: String
)

/**
 * Super administrateur. L'adresse ci-dessous ne sert qu'à afficher l'écran : la vraie protection est dans
 * firestore.rules, qui exige la même adresse, vérifiée par Google.
 */
object SuperAdmin {
    const val EMAIL = "massockjunior7@gmail.com"
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val TIMEOUT_MS = 20_000L
    private const val LOAD_TIMEOUT_MS = 45_000L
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

    suspend fun load(context: Context): Result<AdminData> = runCatching {
        withTimeout(LOAD_TIMEOUT_MS) {
        coroutineScope {
            val db = db(context)
            suspend fun all(name: String) = db.collection(name).get(Source.SERVER).await().documents
            // Lectures en parallèle : sur un réseau lent, les enchaîner dépassait le délai.
            fun required(name: String) = async {
                try {
                    all(name)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw IllegalStateException("$name : ${e.message}", e)
                }
            }
            fun optional(name: String) = async { runCatching { all(name) }.getOrDefault(emptyList()) }
            val accountsJob = required("accounts")
            val controlsJob = required("account_controls")
            val trialsJob = required("license_trials")
            val claimsJob = required("license_claims")
            val configJob = async {
                runCatching { AppConfig.from(db.collection("app_config").document("current").get(Source.SERVER).await()) }
                    .getOrDefault(AppConfig())
            }
            val notesJob = optional("admin_notes")
            val codesJob = optional("license_codes")
            val logsJob = optional("admin_logs")
            val newsJob = async {
                runCatching { db.collection("announcements").document("current").get(Source.SERVER).await().getString("message").orEmpty() }
                    .getOrDefault("")
            }

            val accounts = accountsJob.await()
            val controls = controlsJob.await().associateBy { it.id }
            val trials = trialsJob.await().associateBy { it.id }
            val claimDocs = claimsJob.await()
            val claims = claimDocs.groupBy { it.getString("uid").orEmpty() }
            val config = configJob.await()
            val notes = notesJob.await().associate { it.id to it.getString("text").orEmpty() }
            val codeDocs = codesJob.await()
            val logDocs = logsJob.await()
            val news = newsJob.await()

            val managed = accounts.map { a ->
                var paidEnd = 0L
                var paidPlan = ""
                claims[a.id].orEmpty()
                    .mapNotNull { d -> d.getTimestamp("activatedAt")?.toDate()?.time?.let { it to (d.getString("plan") ?: "BOUTIQUE") } }
                    .sortedBy { it.first }
                    .forEach { (at, p) -> paidEnd = maxOf(paidEnd, at) + 30 * DAY_MS; paidPlan = p }
                val trialEnd = trials[a.id]?.getTimestamp("startedAt")?.toDate()?.time?.plus(config.trialDays * DAY_MS) ?: 0L
                val end = if (paidPlan.isEmpty()) trialEnd else paidEnd
                val control = controls[a.id]
                val extra = control?.getLong("extraUntil") ?: 0L
                ManagedAccount(
                    uid = a.id,
                    email = a.getString("email").orEmpty(),
                    storeName = a.getString("storeName").orEmpty(),
                    city = a.getString("city").orEmpty(),
                    phone = a.getString("phone").orEmpty(),
                    lastSeenAt = a.getTimestamp("lastSeenAt")?.toDate()?.time ?: 0L,
                    plan = if (extra > end) "PROLONGÉ" else paidPlan.ifEmpty { "ESSAI" },
                    licenseEnd = maxOf(end, extra),
                    extraUntil = extra,
                    blocked = control?.getBoolean("blocked") ?: false,
                    paidPlan = paidPlan,
                    paidEnd = paidEnd,
                    note = notes[a.id].orEmpty()
                )
            }.sortedByDescending { it.lastSeenAt }

            val owners = managed.associate { it.uid to it.storeName.ifBlank { it.email } }
            val usedBy = claimDocs.associate { it.id to (owners[it.getString("uid")] ?: "compte inconnu") }
            AdminData(
                accounts = managed,
                codes = codeDocs.map {
                    ActivationCode(
                        it.id, it.getString("plan").orEmpty(), it.getString("note").orEmpty(),
                        it.getTimestamp("createdAt")?.toDate()?.time ?: 0L, usedBy[it.id].orEmpty()
                    )
                }.sortedByDescending { it.createdAt },
                logs = logDocs.map { AdminLog(it.getString("action").orEmpty(), it.getTimestamp("at")?.toDate()?.time ?: 0L) }
                    .sortedByDescending { it.at }.take(30),
                config = config,
                announcement = news
            )
        }
        }
    }

    /** Journal des actions ; un échec n'annule pas l'action elle-même. */
    suspend fun log(context: Context, action: String) {
        runCatching {
            withTimeout(TIMEOUT_MS) {
                db(context).collection("admin_logs").add(mapOf("action" to action.take(200), "at" to FieldValue.serverTimestamp())).await()
            }
        }
    }

    suspend fun saveConfig(context: Context, config: AppConfig): Result<Unit> = runCatching {
        withTimeout(TIMEOUT_MS) { db(context).collection("app_config").document("current").set(config.toMap()).await() }
        config.save(context)
    }

    suspend fun saveNote(context: Context, account: ManagedAccount, text: String): Result<Unit> = runCatching {
        withTimeout(TIMEOUT_MS) {
            db(context).collection("admin_notes").document(account.uid).set(mapOf("text" to text.trim().take(500))).await()
        }
        Unit
    }

    /** Seul un code jamais utilisé peut être supprimé (imposé par les règles). */
    suspend fun deleteCode(context: Context, code: ActivationCode): Result<Unit> = runCatching {
        withTimeout(TIMEOUT_MS) { db(context).collection("license_codes").document(code.hash).delete().await() }
        Unit
    }

    private suspend fun writeControl(context: Context, uid: String, data: Map<String, Any>) = runCatching {
        withTimeout(TIMEOUT_MS) { db(context).collection("account_controls").document(uid).set(data, SetOptions.merge()).await() }
        Unit
    }

    suspend fun setBlocked(context: Context, account: ManagedAccount, blocked: Boolean) =
        writeControl(context, account.uid, mapOf("blocked" to blocked))

    suspend fun removeExtension(context: Context, account: ManagedAccount) =
        writeControl(context, account.uid, mapOf("extraUntil" to 0L))

    suspend fun extend(context: Context, account: ManagedAccount, days: Int) =
        writeControl(context, account.uid, mapOf("extraUntil" to maxOf(System.currentTimeMillis(), account.licenseEnd) + days * DAY_MS))

    /** Crée un code à usage unique. Seule son empreinte est enregistrée : notez le code affiché. */
    suspend fun createCode(context: Context, plan: String, note: String = ""): Result<String> = runCatching {
        val random = SecureRandom()
        val part = { (1..4).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("") }
        val code = "SMART-$plan-${part()}-${part()}-${part()}"
        val hash = MessageDigest.getInstance("SHA-256").digest(code.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        withTimeout(TIMEOUT_MS) {
            db(context).collection("license_codes").document(hash)
                .set(mapOf("plan" to plan, "note" to note.trim().take(80), "createdAt" to FieldValue.serverTimestamp())).await()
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
