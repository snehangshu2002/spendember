package com.spendember.app.voice

// The language models that can run on a phone, and which of them suit this one. Plain Kotlin only.
// Sizes and checksums belong to one fixed version of each file, so a changed file is refused.

data class PhoneModel(
    /** Never change it: it is saved as the user's choice. */
    val id: String,
    val name: String,
    val maker: String,
    /** The folder on huggingface.co, and the version of it. */
    val place: String,
    val version: String,
    val file: String,
    val bytes: Long,
    val sha256: String,
    /** What a phone must report as its whole memory. A phone sold with 8 GB reports about 7.5. */
    val memory: Long,
    /** Understands a recording itself. Others need the words. */
    val hears: Boolean,
    /** Uses the graphics chip where it can. The others are made for the processor. */
    val graphics: Boolean,
    val about: String,
) {
    val address: String get() = "https://huggingface.co/$place/resolve/$version/$file"
    val page: String get() = "huggingface.co/$place"
}

/** From small to large. All are free to use under Apache 2.0. */
val PHONE_MODELS = listOf(
    PhoneModel(
        "qwen-0.8b", "Qwen 3.5 0.8B", "Alibaba", "litert-community/Qwen3.5-0.8B",
        "c35e1d1b0a855f085b3ddd970061b0a409293c47", "Qwen3.5-0.8B_int8.litertlm", 964_657_152,
        "d6702088983b3a997db5299558a37d2fd924a94daf2b09bd42c4e618c6f694a4", 3_500_000_000,
        hears = false, graphics = false,
        "For phones with little memory. Quick, but it misunderstands more often, most of all in Bengali.",
    ),
    PhoneModel(
        "qwen-2b", "Qwen 3.5 2B", "Alibaba", "litert-community/Qwen3.5-2B",
        "fd68c5270d9757025b047568ccd08acfbb9b9b29", "Qwen3.5-2B_int8.litertlm", 2_119_843_840,
        "c2438cb9c050220e667366b4beeca4daac56e693b226420674f53fc40f007c49", 5_500_000_000,
        hears = false, graphics = false,
        "For phones with 6 GB of memory. Better with questions than the smallest one.",
    ),
    PhoneModel(
        "gemma-4-e2b", "Gemma 4 E2B", "Google", "litert-community/gemma-4-E2B-it-litert-lm",
        "c6a1202a829ddd234650c1adaebfa7215c935c8b", "gemma-4-E2B-it.litertlm", 2_481_831_936,
        "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415", 7_000_000_000,
        hears = true, graphics = true,
        "Hears Bengali and English by itself. This app was built and tested with it.",
    ),
    PhoneModel(
        "qwen-4b", "Qwen 3.5 4B", "Alibaba", "litert-community/Qwen3.5-4B",
        "598393e9548d831df216fe6b528be305769f1119", "Qwen3.5-4B_mixed_int4.litertlm", 2_754_166_784,
        "878e5d1926ecc4930e24c62de43a7038edeeb0c57446231086b139892984a5fd", 7_000_000_000,
        hears = false, graphics = false,
        "Understands harder sentences, but answers more slowly.",
    ),
    PhoneModel(
        "gemma-4-e4b", "Gemma 4 E4B", "Google", "litert-community/gemma-4-E4B-it-litert-lm",
        "b36a48015f01c40eb6f973fc4dd3b7e67d1f734e", "gemma-4-E4B-it.litertlm", 3_486_040_064,
        "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d", 10_000_000_000,
        hears = true, graphics = true,
        "The larger Gemma, for phones with 12 GB of memory. Hears by itself and takes about twice as long.",
    ),
)

/** The model the app was tested with, and what was used before there was a choice. */
const val TESTED_MODEL = "gemma-4-e2b"

/** Room to leave free, so that the phone keeps working. */
const val SPARE_BYTES = 500_000_000L

data class PhoneFacts(
    val name: String,
    val chip: String,
    val memory: Long,
    val freeStorage: Long,
    /** The models only run on 64-bit phones. */
    val is64Bit: Boolean,
)

enum class Fit { GOOD, NO_SPACE, NO_MEMORY }

fun fitOf(model: PhoneModel, phone: PhoneFacts): Fit = when {
    !phone.is64Bit || phone.memory < model.memory -> Fit.NO_MEMORY
    phone.freeStorage < model.bytes + SPARE_BYTES -> Fit.NO_SPACE
    else -> Fit.GOOD
}

/** The tested model if it fits, otherwise the largest one that does. Null means: use an online one. */
fun suggestedModel(phone: PhoneFacts): PhoneModel? {
    val fitting = PHONE_MODELS.filter { fitOf(it, phone) == Fit.GOOD }
    return fitting.firstOrNull { it.id == TESTED_MODEL } ?: fitting.maxByOrNull { it.bytes }
}

/** "2.5 GB", the way shops and phone settings count. */
fun gigabytes(bytes: Long): String = "%.1f GB".format(java.util.Locale.ENGLISH, bytes / 1e9)
