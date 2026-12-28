package com.spendember.app.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PayeesTest {
    @Test
    fun caseAndSpacingDoNotMatter() {
        assertEquals("corner tea stall", normalisePayee("  Corner   TEA Stall "))
        assertNull(normalisePayee("   "))
        assertNull(normalisePayee(null))
    }

    @Test
    fun upiStringsKeepOnlyTheName() {
        assertEquals("amit das", normalisePayee("UPI/123456789012/Amit Das/oksbi"))
        assertEquals("amit das", normalisePayee("UPI/DR/412345678901/Amit Das/SBIN/amit@oksbi"))
        assertEquals("amit das", normalisePayee("UPI/P2M/999999999999/Amit Das"))
    }

    @Test
    fun referenceNumbersAreDropped() {
        assertEquals("pos grocery mart", normalisePayee("POS 123456789012 Grocery Mart"))
        // Short numbers may be part of the name.
        assertEquals("shop 24", normalisePayee("Shop 24"))
    }

    @Test
    fun unsureTextIsKept() {
        // No reference number, so this may not be the layout it looks like.
        assertEquals("upi/amit/oksbi", normalisePayee("UPI/Amit/oksbi"))
        assertEquals("upi/123456789012/x1/bank", normalisePayee("UPI/123456789012/x1/bank"))
        assertEquals("123456789012", normalisePayee("123456789012"))
        assertEquals("neft-abc0001-rahul", normalisePayee("NEFT-ABC0001-Rahul"))
    }
}
