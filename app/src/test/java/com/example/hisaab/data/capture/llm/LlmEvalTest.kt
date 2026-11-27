package com.example.hisaab.data.capture.llm

import com.example.hisaab.BuildConfig
import com.example.hisaab.data.capture.CaptureProcessor
import com.example.hisaab.data.capture.MessageKind
import com.example.hisaab.data.capture.MessageParser
import com.example.hisaab.data.capture.OwnAccounts
import com.example.hisaab.data.capture.ParsedMessage
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.categorize.RuleBasedCategorizer
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.ReviewReason
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.roundToLong

/**
 * Accuracy report for the Groq reader over `testing/llm-eval/samples.jsonl`. Calls the real Groq API with the
 * app's own masking, prompt, reply mapping and Review rules, and compares every field with the expected answer.
 * The on-phone parser is scored on the same samples for comparison. Skipped unless asked for:
 *
 *   ./gradlew testDebugUnitTest --tests '*LlmEvalTest*' -PllmEval=true
 *   ... -PllmModel=openai/gpt-oss-120b      (another model)
 *   ... -PllmOnly=hbl-,ubl-03               (only ids starting with these)
 *
 * Writes `testing/llm-eval/last-report.md`. Never fails the build: it measures, it does not gate.
 */
class LlmEvalTest {
    private val projectDir = File(System.getProperty("user.dir")).let { if (File(it, "testing").exists()) it else it.parentFile }
    private val categorizer = RuleBasedCategorizer { null }

    private class Sample(val id: String, val from: String, val sender: String, val text: String, val expect: JSONObject, val note: String?, val owner: String?)

    /** How many Groq-read messages waited in Review only to confirm a suggested category. */
    private var heldForCategory = 0

    private data class Field(val name: String, val ok: Boolean?, val wanted: String, val got: String)

    @Test fun groqReaderAccuracy() = runBlocking {
        assumeTrue("run with -PllmEval=true", System.getProperty("llmEval") == "true")
        val key = BuildConfig.GROQ_API_KEY
        assumeTrue("groq.apiKey is not set in local.properties", key.isNotBlank())
        val model = System.getProperty("llmModel")?.takeIf { it.isNotBlank() } ?: BuildConfig.GROQ_MODEL.ifBlank { GroqParser.DEFAULT_MODEL }
        val only = System.getProperty("llmOnly")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

        val samples = File(projectDir, "testing/llm-eval/samples.jsonl").readLines().filter { it.isNotBlank() && !it.startsWith("//") }.map {
            val o = JSONObject(it)
            Sample(o.getString("id"), o.optString("from", "sms"), o.optString("sender", ""), o.getString("text"), o.getJSONObject("expect"), o.optString("note").ifBlank { null }, o.optString("owner").ifBlank { null })
        }.filter { s -> only.isEmpty() || only.any { s.id.startsWith(it) } }

        val client = PacedClient(key)
        var owners = emptyList<String>()
        val parser = GroqParser(key, listOf(model), ownerNames = { owners }, post = client::post)
        val rows = mutableListOf<Pair<Sample, List<Field>>>()
        val baseline = mutableListOf<List<Field>>()
        val started = System.currentTimeMillis()

        samples.forEachIndexed { i, s ->
            // The same source the app would use: a listed bank, or an automatic one for any other SMS sender.
            val source = if (s.from == "app") SourceEntity("eval:${s.sender}", s.sender, SourceType.WALLET, s.sender)
            else SourceCatalog.bankForSender(s.sender)?.toEntity() ?: SourceCatalog.autoSmsSource(s.sender)
            client.lastError = null
            // A sample's "owner" is the name the user saved in Settings > Your name.
            owners = s.owner?.let(OwnAccounts::parse).orEmpty()
            val t0 = System.currentTimeMillis()
            val parsed = parser.parse(s.text, source)?.let { OwnAccounts.apply(it, owners) }
            val ms = System.currentTimeMillis() - t0
            val fields = score(s.expect, parsed, notSentReason = client.lastError)
            rows += s to fields
            baseline += score(s.expect, if (MessageParser.mentionsAmount(s.text)) OwnAccounts.apply(MessageParser.parse(s.text, s.sender), owners) else null, notSentReason = null)
            val bad = fields.filter { it.ok == false }.joinToString { it.name }
            println("[${i + 1}/${samples.size}] ${s.id} ${if (bad.isEmpty()) "ok" else "WRONG: $bad"} (${ms}ms)")
        }

        val report = buildReport(model, rows, baseline, (System.currentTimeMillis() - started) / 1000, client)
        // A run where Groq refused many requests (daily limit) measures the limit, not the reader: keep the last real report.
        val errors = rows.count { (_, f) -> f.any { it.name == "kind" && it.got.startsWith("error") } }
        if (errors * 10 > rows.size) {
            println("NOT SAVED: $errors of ${rows.size} requests failed (usually Groq's daily token limit). Try again later or with -PllmModel=openai/gpt-oss-120b.")
            return@runBlocking
        }
        File(projectDir, "testing/llm-eval/last-report.md").writeText(report)
        println(report.lineSequence().take(30).joinToString("\n"))
    }

    // ---- scoring -------------------------------------------------------------------------------------------

    private fun outcomeOf(p: ParsedMessage?): String = when (p?.kind) {
        null -> "not sent"
        MessageKind.OTP, MessageKind.PROMOTIONAL, MessageKind.NOT_A_PAYMENT -> "ignored"
        MessageKind.UNREADABLE -> "unreadable"
        MessageKind.TRANSACTION -> {
            if (reviewOf(p) == null) "saved" else "review"
        }
    }

    /** The Review reason the app would give, including "only the AI reader suggested this category". */
    private fun reviewOf(p: ParsedMessage): ReviewReason? {
        val known = p.merchant?.let { runBlocking { categorizer.categorize(it) } }
        return CaptureProcessor.reviewReason(p, finalCategory(p), CaptureProcessor.isGuess(p, known, p.direction ?: Direction.DEBIT))
    }

    private fun finalCategory(p: ParsedMessage): String? =
        CaptureProcessor.chooseCategory(p, p.merchant?.let { runBlocking { categorizer.categorize(it) } })

    private fun score(e: JSONObject, p: ParsedMessage?, notSentReason: String?): List<Field> {
        val fields = mutableListOf<Field>()
        val kind = e.getString("kind")
        val gotKind = when (p?.kind) {
            null -> if (notSentReason != null) "error: $notSentReason" else "not_sent"
            MessageKind.TRANSACTION -> "transaction"
            MessageKind.OTP, MessageKind.PROMOTIONAL, MessageKind.NOT_A_PAYMENT -> "ignored"
            MessageKind.UNREADABLE -> "unreadable"
        }
        fields += Field("kind", gotKind == kind, kind, gotKind + (p?.kind?.let { " ($it)" } ?: ""))
        if (e.has("outcome")) {
            val wanted = e.getJSONArray("outcome").strings()
            val got = outcomeOf(p)
            val reason = p?.takeIf { it.kind == MessageKind.TRANSACTION }?.let(::reviewOf)
            // Holding a read message only so the user can confirm a suggested category is intended, whatever the sample expects.
            val ok = got in wanted || (reason == ReviewReason.CATEGORY_GUESSED && "saved" in wanted)
            fields += Field("outcome", ok, wanted.joinToString("/"), got + (reason?.let { " ($it)" } ?: ""))
            if (reason == ReviewReason.CATEGORY_GUESSED) heldForCategory++
        }
        if (kind != "transaction" || p?.kind != MessageKind.TRANSACTION) return fields

        val wantAmount = (e.getDouble("amount") * 100).roundToLong()
        fields += Field("amount", p.amountMinor == wantAmount, rupees(wantAmount), p.amountMinor?.let(::rupees) ?: "none")
        e.optString("direction").takeIf { it == "debit" || it == "credit" }?.let { d ->
            val want = if (d == "debit") Direction.DEBIT else Direction.CREDIT
            fields += Field("direction", p.direction == want, d, p.direction?.name?.lowercase() ?: "none")
        }
        if (e.has("who")) {
            val want = if (e.isNull("who")) null else e.getString("who")
            fields += Field("who", sameName(want, p.merchant), want ?: "none", p.merchant ?: "none")
        }
        if (e.has("category")) {
            val wanted = e.getJSONArray("category").strings()
            val got = finalCategory(p)
            fields += Field("category", (got ?: "none") in wanted, wanted.joinToString("/"), (got ?: "none") + (p.category?.takeIf { it != got }?.let { " (LLM said $it)" } ?: ""))
        }
        fields += Field("cash", p.isCashWithdrawal == e.optBoolean("cash", false), e.optBoolean("cash", false).toString(), p.isCashWithdrawal.toString())
        fields += Field("own transfer", p.isTransferLike == e.optBoolean("own", false), e.optBoolean("own", false).toString(), p.isTransferLike.toString())
        return fields
    }

    private fun sameName(want: String?, got: String?): Boolean {
        if (want == null || got == null) return want == got
        fun norm(s: String) = " " + s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim() + " "
        val a = norm(want); val b = norm(got)
        return a.isNotBlank() && b.isNotBlank() && (a.contains(b) || b.contains(a))
    }

    private fun rupees(minor: Long) = "Rs " + (if (minor % 100 == 0L) "${minor / 100}" else "%.2f".format(minor / 100.0))

    private fun JSONArray.strings() = (0 until length()).map { getString(it) }

    // ---- report --------------------------------------------------------------------------------------------

    private fun buildReport(model: String, rows: List<Pair<Sample, List<Field>>>, baseline: List<List<Field>>, seconds: Long, client: PacedClient): String {
        val names = listOf("kind", "outcome", "amount", "direction", "who", "category", "cash", "own transfer")
        fun pct(list: List<List<Field>>, name: String): String {
            val scored = list.mapNotNull { f -> f.firstOrNull { it.name == name }?.ok }
            return if (scored.isEmpty()) "–" else "${scored.count { it }}/${scored.size} (${scored.count { it } * 100 / scored.size}%)"
        }
        val llm = rows.map { it.second }
        val allRight = llm.count { f -> f.none { it.ok == false } }
        val baseRight = baseline.count { f -> f.none { it.ok == false } }
        return buildString {
            appendLine("# Groq reader accuracy")
            appendLine()
            appendLine("- Run: ${SimpleDateFormat("yyyy-MM-dd HH:mm").format(Date())} · model `$model` · ${rows.size} samples · ${seconds}s · ${client.requests} requests, ${client.retries} rate-limit waits")
            appendLine("- **Every field right: $allRight/${rows.size} (${allRight * 100 / maxOf(1, rows.size)}%)** with Groq, $baseRight/${rows.size} (${baseRight * 100 / maxOf(1, rows.size)}%) with the on-phone parser alone")
            appendLine()
            appendLine("| Field | Groq | On-phone parser |")
            appendLine("|---|---|---|")
            names.forEach { appendLine("| $it | ${pct(llm, it)} | ${pct(baseline, it)} |") }
            appendLine()
            appendLine("`outcome` is what the app would do: saved, held in Review, or ignored. Samples in `testing/llm-eval/samples.jsonl`.")
            appendLine("$heldForCategory transaction(s) waited in Review only to confirm a suggested category; that counts as right where \"saved\" was expected.")
            appendLine()
            val wrong = rows.filter { (_, f) -> f.any { it.ok == false } }
            appendLine("## Wrong (${wrong.size})")
            wrong.forEach { (s, f) ->
                appendLine()
                appendLine("**${s.id}** · ${s.sender}${s.note?.let { " · $it" } ?: ""}")
                appendLine("> ${s.text}")
                f.filter { it.ok == false }.forEach { appendLine("- ${it.name}: wanted **${it.wanted}**, got **${it.got}**") }
            }
        }
    }

    // ---- HTTP with Groq's free-tier limits ---------------------------------------------------------------------

    /** Posts to Groq, waits out 429s, and slows down when the per-minute token budget runs low. */
    private class PacedClient(private val key: String) {
        var requests = 0
        var retries = 0
        var lastError: String? = null

        fun post(body: String): String? {
            repeat(6) {
                requests++
                val c = URL("https://api.groq.com/openai/v1/chat/completions").openConnection() as HttpURLConnection
                try {
                    c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 10_000; c.readTimeout = 60_000
                    c.setRequestProperty("Authorization", "Bearer $key")
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toByteArray()) }
                    val code = c.responseCode
                    if (code == 429) {
                        retries++
                        val wait = c.getHeaderField("retry-after")?.toDoubleOrNull() ?: 10.0
                        // A long wait means a daily limit was hit: stop instead of hanging the run for hours.
                        if (wait > 90) { lastError = "rate-limited for ${wait.toLong()}s (daily limit?)"; return null }
                        Thread.sleep((wait * 1000).toLong() + 500)
                        return@repeat
                    }
                    if (code !in 200..299) {
                        lastError = "HTTP $code ${c.errorStream?.bufferedReader()?.readText()?.take(200)}"
                        return null
                    }
                    val text = c.inputStream.bufferedReader().use { it.readText() }
                    val remaining = c.getHeaderField("x-ratelimit-remaining-tokens")?.toIntOrNull() ?: Int.MAX_VALUE
                    if (remaining < 2_500) Thread.sleep(duration(c.getHeaderField("x-ratelimit-reset-tokens")) + 250)
                    return text
                } catch (e: Exception) {
                    lastError = e.javaClass.simpleName
                    return null
                } finally {
                    c.disconnect()
                }
            }
            lastError = "still rate-limited after retries"
            return null
        }

        /** "577ms", "7.66s", "1m2.5s" -> milliseconds. */
        private fun duration(s: String?): Long {
            if (s.isNullOrBlank()) return 5_000
            var ms = 0.0
            Regex("""([\d.]+)(ms|m|s|h)""").findAll(s).forEach { m ->
                val v = m.groupValues[1].toDouble()
                ms += when (m.groupValues[2]) { "ms" -> v; "s" -> v * 1000; "m" -> v * 60_000; else -> v * 3_600_000 }
            }
            return ms.toLong()
        }
    }
}
