package com.andriybobchuk.mooney.domain.usecase.assets

import com.andriybobchuk.mooney.mooney.domain.LicensePlate
import com.andriybobchuk.mooney.mooney.domain.usecase.assets.NormalizeLicensePlateUseCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NormalizeLicensePlateUseCaseTest {

    private val sut = NormalizeLicensePlateUseCase()

    @Test
    fun `upper-cases and trims plate text`() {
        assertEquals(LicensePlate("PL", "LU 83363"), sut("pl", "  lu 83363 "))
    }

    @Test
    fun `collapses runs of whitespace`() {
        assertEquals(LicensePlate("DE", "B MW 1234"), sut("DE", "B   MW \t 1234"))
    }

    @Test
    fun `drops characters a plate cannot carry`() {
        assertEquals(LicensePlate("US", "ABC-123"), sut("US", "A.B,C-1_2!3"))
    }

    @Test
    fun `caps text at max length`() {
        val result = sut("PL", "ABCDEFGHIJKLMNOP")
        assertEquals(NormalizeLicensePlateUseCase.MAX_TEXT_LENGTH, result?.text?.length)
    }

    @Test
    fun `blank text returns null`() {
        assertNull(sut("PL", "   "))
    }

    @Test
    fun `null text returns null`() {
        assertNull(sut("PL", null))
    }

    @Test
    fun `text made only of stripped characters returns null`() {
        assertNull(sut("PL", "..."))
    }

    @Test
    fun `missing country returns null`() {
        assertNull(sut(null, "LU 83363"))
    }

    @Test
    fun `country code must be two letters`() {
        assertNull(sut("POL", "LU 83363"))
        assertNull(sut("P1", "LU 83363"))
    }

    @Test
    fun `country code is upper-cased`() {
        assertEquals("UA", sut("ua", "AA 1234 BB")?.countryCode)
    }
}
