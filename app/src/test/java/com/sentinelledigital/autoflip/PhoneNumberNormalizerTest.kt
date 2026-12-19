package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.PhoneNumberNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneNumberNormalizerTest {
    @Test
    fun `national numbers get the seller country code`() {
        assertEquals("32470123456", PhoneNumberNormalizer.toInternationalDigits("0470 12 34 56", "BE"))
        assertEquals("33612345678", PhoneNumberNormalizer.toInternationalDigits("06 12 34 56 78", "FR"))
        assertEquals("4917112345678", PhoneNumberNormalizer.toInternationalDigits("0171 1234 5678", "DE"))
        assertEquals("31612345678", PhoneNumberNormalizer.toInternationalDigits("06-12345678", "NL"))
    }

    @Test
    fun `countries without trunk prefix are handled`() {
        assertEquals("34612345678", PhoneNumberNormalizer.toInternationalDigits("612 345 678", "ES"))
        assertEquals("352621123456", PhoneNumberNormalizer.toInternationalDigits("621 123 456", "LU"))
    }

    @Test
    fun `international formats keep their country and drop a bracketed trunk zero`() {
        assertEquals("4917112345678", PhoneNumberNormalizer.toInternationalDigits("+49 (0) 171 1234 5678", "BE"))
        assertEquals("33612345678", PhoneNumberNormalizer.toInternationalDigits("0033 6 12 34 56 78", "DE"))
        assertEquals("+32470123456", PhoneNumberNormalizer.toE164("+32 470 12 34 56", "FR"))
        assertNull(PhoneNumberNormalizer.toInternationalDigits("12 34", "BE"))
    }

    @Test
    fun `trunk zero after a country code, bare German numbers and unknown origins`() {
        assertEquals("32470123456", PhoneNumberNormalizer.toInternationalDigits("+32 0470 12 34 56", "BE"))
        assertEquals("491711234567", PhoneNumberNormalizer.toInternationalDigits("0049 0171 1234567", "FR"))
        assertEquals("493411234567", PhoneNumberNormalizer.toInternationalDigits("341 1234567", "DE"))
        assertNull(PhoneNumberNormalizer.toInternationalDigits("079 123 45 67", "OTHER"))
        assertEquals("41791234567", PhoneNumberNormalizer.toInternationalDigits("+41 79 123 45 67", "OTHER"))
    }
}
