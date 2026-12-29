package com.spendember.app.ui

import com.spendember.app.ui.voice.SAVED_KEYS
import com.spendember.app.ui.voice.VoiceActivity
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceKeysTest {
    /**
     * Extras and saved values share one store. When both used "words", saving the first of several payments
     * read that payment again and lost the others.
     */
    @Test
    fun extrasAndSavedValuesHaveDifferentNames() {
        val all = VoiceActivity.EXTRAS + SAVED_KEYS
        assertEquals(all.distinct(), all)
    }
}
