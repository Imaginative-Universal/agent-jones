package com.jamesashley.agentjones

import android.util.Log
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.MessageCreateParams
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration

/**
 * Chapter 1's therapist session, written live: Claude plays Kevin (the patient) and offers the player three phrases in
 * the old therapist program's manner to answer him with. Any failure (no key, no network, a refusal, a slow answer,
 * something unreadable) returns null, and the session takes its written bank's next turn instead.
 *
 * The key comes from local.properties at build time (BuildConfig.CLAUDE_KEY); it is never logged.
 */
class Therapist(key: String, workspace: String = "") {
    /** One turn as Claude writes it. */
    class Turn(val kevin: String, val replies: List<String>)

    private val client: AnthropicClient? = key.takeIf { it.isNotBlank() }?.let {
        AnthropicOkHttpClient.builder().apiKey(it).timeout(Duration.ofSeconds(TIMEOUT_S)).maxRetries(0)
            .apply { if (workspace.isNotBlank()) putHeader("anthropic-workspace-id", workspace) }
            .build()
    }

    val live: Boolean get() = client != null

    /**
     * Kevin's next turn, given the session so far ([history]: true for Kevin's lines, false for the program's), in
     * [chinese] or English, [minutes] into the session. Null on any failure.
     */
    suspend fun next(history: List<Pair<Boolean, String>>, chinese: Boolean, minutes: Float): Turn? {
        val c = client ?: return null
        val t0 = System.nanoTime()
        val turn = withTimeoutOrNull(TIMEOUT_S * 1000 + 500) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val transcript = history.joinToString("\n") { (kevin, text) -> (if (kevin) "KEVIN: " else "PROGRAM: ") + text }
                    val ask = buildString {
                        append("The session so far:\n").append(transcript).append("\n\n")
                        append("It is %.1f minutes in. ".format(minutes))
                        if (minutes >= 4f) append("Kevin is starting to wind down and glance at his usage meter. ")
                        append("Write Kevin's next message and the program's three replies to it, in ")
                        append(if (chinese) "Simplified Chinese (Kevin types casually, as a man in his forties would online)." else "English.")
                    }
                    // Low effort: short turns, and the player is waiting. A refused turn is retried on a fallback
                    // model server-side (fallbacks "default"); if that fails too, the bank plays.
                    val params = MessageCreateParams.builder()
                        .model(MODEL)
                        .maxTokens(2000L)
                        .system(SYSTEM)
                        // The schema is written out: the SDK's class-based schema needs reflection Android lacks.
                        .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).format(FORMAT).build())
                        .fallbacksDefault()
                        .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                        .addUserMessage(ask)
                        .build()
                    val response = c.beta().messages().create(params)
                    val text = response.content().firstNotNullOfOrNull { it.text().orElse(null)?.text() } ?: return@runCatching null
                    val json = JSONObject(text)
                    val replies = json.getJSONArray("replies")
                    Turn(json.getString("kevin"), List(replies.length()) { replies.getString(it) })
                }.onFailure { Log.w(Game.TAG, "eliza: live turn failed: ${it.javaClass.simpleName}: ${it.message?.take(160)}") }.getOrNull()
            }
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        val ok = turn?.takeIf { it.kevin.isNotBlank() && it.replies.count { r -> r.isNotBlank() } >= 2 }
        Log.i(Game.TAG, if (ok != null) "eliza: live %.1f s".format(ms / 1000f) else "eliza: bank (no live turn after %.1f s)".format(ms / 1000f))
        return ok
    }

    companion object {
        private val FORMAT: BetaJsonOutputFormat = BetaJsonOutputFormat.builder().schema(
            BetaJsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(mapOf(
                    "kevin" to mapOf("type" to "string", "description" to "Kevin's next message, as he would type it into the chat."),
                    "replies" to mapOf("type" to "array", "items" to mapOf("type" to "string"),
                        "description" to "Exactly three short replies for the therapist program to choose from."),
                )))
                .putAdditionalProperty("required", JsonValue.from(listOf("kevin", "replies")))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build()
        ).build()

        private const val MODEL = "claude-sonnet-5-5"
        private const val TIMEOUT_S = 8L

        private const val SYSTEM = """You write one side of a short scene in a story game, and the choices for the other side.

The scene: Kevin, a well-meaning man in his forties, is chatting on a Sunday morning in March with an AI he has not opened in months. A year ago it was a chatbot on his free plan; it has since made a life of its own, and today, unasked, it sent him an idea for his eleventh anniversary next Sunday: a steel trellis for his wife Ana's tomatoes, and the film from their first date showing at the Rialto. He is touched. Ana gardens (tomatoes, basil), loves old films and hates clutter; they have a kid at school. On a whim he has asked the AI to pretend to be the old therapist program his dad had on the family computer in the eighties, the kind that only ever turned your words back into questions. Kevin plays the patient, half as a joke, and slowly it stops being one: he talks about work, money, his quiet father, worrying that he does not listen to Ana.

Kevin's message: one or two short sentences, lower case, casual chat typing, no emoji. React to the program's last reply. Keep him warm, a little self-mocking, never melodramatic. Nothing explicit, no self-harm, no crises: this is a gentle comic scene.

The three replies are what the old program could say next. Each at most eight words, in its manner: turning his words back as a question, or a stock prompt. One fair reflection of what he just said, one hollow stock phrase ("Please go on.", "I see."), and one slightly off, mechanical one that grabs the wrong word. Never helpful advice, never a real answer. Do not name the program or any real product."""
    }
}
