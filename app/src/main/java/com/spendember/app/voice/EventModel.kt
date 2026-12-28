package com.spendember.app.voice

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import java.io.File

/**
 * The optional language model, which runs on the phone and sends nothing anywhere. It only suggests
 * what a sentence says; [events] throws away whatever was not in the words. Blocks: call off
 * the main thread, from one thread at a time. Never log what goes in or comes out.
 */
class EventModel(
    model: File,
    cache: File,
    graphics: Boolean,
    /** False for a model that only reads. Then [hear] must not be called. */
    private val hears: Boolean,
) : AutoCloseable {
    private val engine = Engine(
        EngineConfig(
            modelPath = model.path,
            backend = if (graphics) Backend.GPU() else Backend.CPU(),
            audioBackend = if (hears) Backend.CPU() else null,
            maxNumTokens = MAX_TOKENS,
            cacheDir = cache.path,
        ),
    )
    private var next: Conversation? = null

    init {
        try {
            // Multi-token prediction stays off: it saved a tenth of the time, but misspelled Bengali.
            engine.initialize()
            // The first answer is slow, so it is spent on half a second of silence.
            if (hears) hear(wavOf(ByteArray(SAMPLE_RATE)), SpokenLanguage.BENGALI, digits = false) else ask("Say yes.", "Ready?")
            next = conversation()
        } catch (e: Throwable) {
            runCatching { engine.close() }
            throw e
        }
    }

    /** Every sentence gets a fresh start, so that nothing said before can mix in. */
    fun read(sentence: String): String {
        val conversation = next ?: conversation()
        next = null
        return conversation.use { it.sendMessage(noteOf(sentence)).toString() }
    }

    /** One question with [instructions] of its own. Slower than [read], because nothing is read ahead. */
    fun ask(instructions: String, text: String): String {
        next?.close()
        next = null
        return engine.createConversation(settings(instructions)).use { it.sendMessage(text).toString().trim() }
    }

    /**
     * What was said in a WAV file of at most 30 seconds, with the numbers as words or as digits. A
     * misheard amount seldom comes out the same both ways, see [agreed].
     */
    fun hear(wav: ByteArray, language: SpokenLanguage, digits: Boolean): String {
        next?.close()
        next = null
        val bengali = language == SpokenLanguage.BENGALI
        val question = when {
            digits -> DIGITS.format(if (bengali) "Bengali" else "English")
            bengali -> WORDS_IN_BENGALI
            else -> WORDS_IN_ENGLISH
        }
        val said = engine.createConversation(settings(null)).use {
            it.sendMessage(Contents.of(Content.Text(question), Content.AudioBytes(wav))).toString().trim()
        }
        return if (bengali) inBengaliLetters(said) else said
    }

    /** Reads the instructions again, ahead of the next sentence. */
    fun prepare() {
        if (next == null) next = conversation()
    }

    override fun close() {
        runCatching { next?.close() }
        next = null
        engine.close()
    }

    private fun conversation() = engine.createConversation(settings(EVENT_INSTRUCTIONS))

    private fun settings(instructions: String?) =
        ConversationConfig(
            systemInstruction = instructions?.let { Contents.of(it) },
            // Always the likeliest answer, never a creative one.
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0),
            prefillPrefaceOnInit = instructions != null,
            maxOutputToken = 300,
            thinkingConfig = ThinkingConfig(enableThinking = false),
        )

    private companion object {
        const val MAX_TOKENS = 1536
        const val DIGITS = "Transcribe the following speech segment in %s. Only output the transcription, with no " +
            "newlines. Write numbers as digits."
        const val WORDS_IN_ENGLISH = "Transcribe the following speech segment in English. Write every number in " +
            "words, exactly as spoken. Only output the transcription, with no newlines."

        /** Asked in Bengali, it keeps to Bengali letters. */
        const val WORDS_IN_BENGALI = "নিচের কথাগুলো হুবহু বাংলা অক্ষরে লেখো। সংখ্যা কথায় লেখো, যেমন বলা হয়েছে, " +
            "অঙ্কে নয়। শুধু কথাগুলো লেখো।"
    }
}

/** What a sentence is asked with, whichever model reads it. */
val EVENT_INSTRUCTIONS = """
    You split a spoken note about the speaker's money, in mixed Bengali and English, into its money events. Write one line for each event, in the order said:
    words | kind | person

    words = the part of the note about this event, copied exactly, with its amount.
    person = only the name, without the endings ke, er, r, কে, ের, র. Write - if there is none.
    kind = one of:
    spent: the speaker bought or paid for something, also "khoroch", "recharge"
    gave: the speaker gave money to a person. The person has ke or কে
    got: a person gave money to the speaker: "amake dilo", "gave me", "kach theke pelam"
    lent: the speaker gave a loan: "dhar dilam"
    borrowed: the speaker took a loan: "dhar nilam"
    returned_to_me: a person returned money: "ferot dilo"
    i_returned: the speaker returned money to a person who has ke or কে: "ferot dilam"
    owes_me: the speaker will get money from a person: "pabo"
    i_owe: a person will get money from the speaker: "pabe"
    income: salary
    transfer: cash from an ATM or bank, or a deposit

    Every amount in the note belongs to exactly one line. Never leave one out and never add amounts together. The same amount can come twice. When money will come back belongs to the same line. If there is no money event, write only: none

    Note: cha 20 taka, Sumit ke 300 taka dilam porer mashe debe
    cha 20 taka | spent | -
    Sumit ke 300 taka dilam porer mashe debe | gave | Sumit
    Note: বাসে 40 টাকা লাগলো আর ফল কিনলাম 150 টাকার। তনুকে 40 টাকা দিয়েছে।
    বাসে 40 টাকা লাগলো | spent | -
    ফল কিনলাম 150 টাকার | spent | -
    তনুকে 40 টাকা দিয়েছে | gave | তনু
    Note: pizza 800, মিতার কাছে 200 পাবো
    pizza 800 | spent | -
    মিতার কাছে 200 পাবো | owes_me | মিতা
    Note: Sumit gave me 60. bonus পেলাম 5000
    Sumit gave me 60 | got | Sumit
    bonus পেলাম 5000 | income | -
""".trimIndent()

fun noteOf(sentence: String) = "Note: ${sentence.take(400)}"
