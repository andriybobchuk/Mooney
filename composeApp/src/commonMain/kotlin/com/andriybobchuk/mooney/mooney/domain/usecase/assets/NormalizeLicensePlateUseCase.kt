package com.andriybobchuk.mooney.mooney.domain.usecase.assets

import com.andriybobchuk.mooney.mooney.domain.LicensePlate

/**
 * Turns the raw "Add license plate" form input into a persisted [LicensePlate],
 * or null when the input doesn't amount to a plate.
 *
 * Deliberately lenient: plate formats differ per country (and per decade), so
 * the app never rejects a shape. It only trims, upper-cases, collapses runs
 * of whitespace, drops characters a plate can't carry and caps the length so
 * a stray paste can't blow up the renderer.
 */
class NormalizeLicensePlateUseCase {

    operator fun invoke(countryCode: String?, rawText: String?): LicensePlate? {
        val country = countryCode?.trim()?.uppercase()
            ?.takeIf { it.length == COUNTRY_CODE_LENGTH && it.all { c -> c in 'A'..'Z' } }
            ?: return null
        val text = rawText.orEmpty()
            .uppercase()
            .filter { it.isLetterOrDigit() || it == ' ' || it == '-' }
            .trim()
            .replace(WHITESPACE_RUN, " ")
            .take(MAX_TEXT_LENGTH)
            .trim()
        if (text.isEmpty()) return null
        return LicensePlate(countryCode = country, text = text)
    }

    companion object {
        const val MAX_TEXT_LENGTH = 10
        private const val COUNTRY_CODE_LENGTH = 2
        private val WHITESPACE_RUN = Regex("\\s+")
    }
}
