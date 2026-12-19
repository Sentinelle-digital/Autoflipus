package com.sentinelledigital.autoflip.domain.engine

/** Converts seller phone numbers from BE/NL/LU/FR/DE/ES listings to E.164 digits (without "+"). */
object PhoneNumberNormalizer {
    private val countryCodes = mapOf(
        "BE" to "32", "NL" to "31", "LU" to "352", "FR" to "33", "DE" to "49", "ES" to "34"
    )

    /**
     * Returns international digits such as "4917112345678", or null when the input has too few digits
     * or has no international prefix and the seller country is not one of the six markets.
     */
    fun toInternationalDigits(raw: String, originCountry: String = "BE"): String? {
        val trimmed = raw.trim()
        // "+49 (0) 171 ..." style: the trunk zero in parentheses must be dropped.
        val withoutTrunk = trimmed.replace(Regex("""\(\s*0\s*\)"""), "")
        val digits = withoutTrunk.filter(Char::isDigit)
        if (digits.length < 6) return null
        val local = countryCodes[originCountry.uppercase()]
        val intl = when {
            withoutTrunk.startsWith("+") -> dropTrunkAfterCode(digits)
            digits.startsWith("00") -> dropTrunkAfterCode(digits.drop(2))
            local == null -> return null
            digits.startsWith("0") -> local + digits.drop(1)
            // Spain and Luxembourg have no trunk prefix: a bare national number gets the country code.
            local == "34" && digits.length == 9 -> local + digits
            local == "352" && digits.length in 6..9 -> local + digits
            // German area codes (033x, 034x, 0352x) collide with +33/+34/+352 once the 0 is missing.
            local != "49" && countryCodes.values.any { digits.startsWith(it) } && digits.length >= 10 -> digits
            else -> local + digits
        }
        return intl.takeIf { it.length in 8..15 }
    }

    /** "+32 0470 ..." or "0049 0171 ...": a trunk zero written after a known country code is dropped. */
    private fun dropTrunkAfterCode(digits: String): String {
        val code = countryCodes.values.firstOrNull { digits.startsWith(it + "0") } ?: return digits
        return code + digits.drop(code.length + 1)
    }

    fun toE164(raw: String, originCountry: String = "BE"): String? =
        toInternationalDigits(raw, originCountry)?.let { "+$it" }
}
