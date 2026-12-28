package com.spendember.app.voice

// Who hears the user and who understands the sentence. These are two choices, so that for example Sarvam
// can hear while a model on the phone understands. Plain Kotlin only.

/** Who turns a recording into words. */
sealed interface Hearing {
    /** The phone's model if it can hear, otherwise Android. Never leaves the phone. */
    data object Automatic : Hearing

    /** The model on this phone. */
    data object PhoneModel : Hearing

    /** Android's own recogniser, on the phone. */
    data object Android : Hearing

    /** Every recording goes to this provider. */
    data class Online(val provider: Provider) : Hearing
}

/** Who sorts the sentences the rules are not sure about. */
sealed interface Understanding {
    data object Rules : Understanding
    data class OnPhone(val model: PhoneModel) : Understanding
    data class Online(val provider: Provider, val model: String) : Understanding
}

/** What is saved for a choice. Never change these words. */
val Hearing.saved: String
    get() = when (this) {
        Hearing.Automatic -> "automatic"
        Hearing.PhoneModel -> "phone"
        Hearing.Android -> "android"
        is Hearing.Online -> "online.${provider.name}"
    }

/** The saved choice. Anything unknown stays on the phone. */
fun hearingFrom(saved: String?): Hearing =
    (listOf(Hearing.PhoneModel, Hearing.Android) + Provider.entries.filter { it.hears }.map { Hearing.Online(it) })
        .firstOrNull { it.saved == saved } ?: Hearing.Automatic

/**
 * Who hears now, which is never [Hearing.Automatic]. [modelHears] when the model on this phone is ready and takes
 * recordings, [modelOn] when the user did not switch it off. A missing model is replaced by Android, never
 * by someone online.
 */
fun hearingNow(choice: Hearing, modelHears: Boolean, modelOn: Boolean): Hearing = when (choice) {
    Hearing.Automatic -> if (modelHears && modelOn) Hearing.PhoneModel else Hearing.Android
    Hearing.PhoneModel -> if (modelHears) Hearing.PhoneModel else Hearing.Android
    else -> choice
}

/**
 * The first choice, from what was set before there was one: "online voice" was Sarvam and came before
 * everything else, and a [provider] that hears got the recordings too.
 */
fun hearingBefore(onlineVoice: Boolean, sarvamKey: Boolean, provider: Provider?): Hearing = when {
    onlineVoice && sarvamKey -> Hearing.Online(Provider.SARVAM)
    provider != null && provider.hears -> Hearing.Online(provider)
    else -> Hearing.Automatic
}
