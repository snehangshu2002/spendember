package com.spendember.app.ui.backup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.spendember.app.backup.PASSPHRASE_LENGTH
import com.spendember.app.backup.SpareCode
import com.spendember.app.backup.normalisedPassphrase
import com.spendember.app.backup.passphraseLength

enum class SetUpStep { PASSPHRASE, CODE, CONFIRM }

/**
 * What was typed while setting up or restoring. It lives through rotation, and only in memory: passphrases
 * and the spare code are never put into saved instance state.
 */
class BackupViewModel : ViewModel() {
    var step by mutableStateOf(SetUpStep.PASSPHRASE)
        private set
    var passphrase by mutableStateOf("")
    var again by mutableStateOf("")
    var typedGroup by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var code = SpareCode.create()
        private set
    val codeText: String get() = SpareCode.format(code)

    /** Set when the keys are saved. Kept here, because the screen may have been rebuilt meanwhile. */
    var finished by mutableStateOf(false)

    /** Passphrase or spare code, on the restore screen. */
    var secret by mutableStateOf("")
    var useCode by mutableStateOf(false)

    fun choosePassphrase() {
        error = when {
            passphraseLength(passphrase) < PASSPHRASE_LENGTH -> "Use at least $PASSPHRASE_LENGTH characters."
            normalisedPassphrase(passphrase) != normalisedPassphrase(again) -> "The two are not the same."
            else -> null
        }
        if (error == null) step = SetUpStep.CODE
    }

    fun codeWritten() {
        typedGroup = ""
        error = null
        step = SetUpStep.CONFIRM
    }

    fun showCodeAgain() {
        error = null
        step = SetUpStep.CODE
    }

    fun groupIsRight(): Boolean {
        val right = SpareCode.clean(typedGroup) == codeText.takeLast(4)
        error = if (right) null else "That is not the last group. Look at what you wrote."
        return right
    }

    /** Forgets everything that was typed, and makes a new code for next time. */
    fun forget() {
        step = SetUpStep.PASSPHRASE
        passphrase = ""
        again = ""
        typedGroup = ""
        secret = ""
        error = null
        code = SpareCode.create()
    }
}
