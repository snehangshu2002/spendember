package com.spendember.app.voice

// Who hears the user and who understands the sentence. These are two choices, so that for example Sarvam
// can hear while Claude understands. Plain Kotlin only.

/** Who turns a recording into words. */
sealed interface Hearing {
    /** Android's own recogniser, on the phone. */
    data object Android : Hearing

    /** TinyASR, a model the user downloaded, on the phone. */
    data object Model : Hearing

    /** Every recording goes to this provider. */
    data class Online(val provider: Provider) : Hearing
}

/** Who sorts the sentences the rules are not sure about. */
sealed interface Understanding {
    data object Rules : Understanding
    data class Online(val provider: Provider, val model: String) : Understanding
}

/** What is saved for a choice. Never change these words. */
val Hearing.saved: String
    get() = when (this) {
        Hearing.Android -> "android"
        Hearing.Model -> "tinyasr"
        is Hearing.Online -> "online.${provider.name}"
    }

/** The saved choice. Anything unknown stays on the phone, also "automatic" and "phone" from older versions. */
fun hearingFrom(saved: String?): Hearing =
    (Provider.entries.filter { it.hears }.map { Hearing.Online(it) } + Hearing.Model).firstOrNull { it.saved == saved } ?: Hearing.Android

/**
 * The first choice, from what was set before there was one: "online voice" was Sarvam and came before
 * everything else, and a [provider] that hears got the recordings too.
 */
fun hearingBefore(onlineVoice: Boolean, sarvamKey: Boolean, provider: Provider?): Hearing = when {
    onlineVoice && sarvamKey -> Hearing.Online(Provider.SARVAM)
    provider != null && provider.hears -> Hearing.Online(provider)
    else -> Hearing.Android
}
