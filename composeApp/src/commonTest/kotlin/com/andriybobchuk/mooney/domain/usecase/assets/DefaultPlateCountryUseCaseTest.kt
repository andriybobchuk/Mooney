package com.andriybobchuk.mooney.domain.usecase.assets

import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.usecase.assets.DefaultPlateCountryUseCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DefaultPlateCountryUseCaseTest {

    private val sut = DefaultPlateCountryUseCase()

    @Test
    fun `PLN defaults to Poland`() {
        assertEquals("PL", sut(Currency.PLN))
    }

    @Test
    fun `UAH defaults to Ukraine`() {
        assertEquals("UA", sut(Currency.UAH))
    }

    @Test
    fun `EUR defaults to Germany`() {
        assertEquals("DE", sut(Currency.EUR))
    }

    @Test
    fun `GBP defaults to GB`() {
        assertEquals("GB", sut(Currency.GBP))
    }

    @Test
    fun `every currency yields a two letter code`() {
        Currency.entries.forEach { currency ->
            val code = sut(currency)
            assertTrue(code.length == 2 && code.all { it in 'A'..'Z' }, "$currency -> $code")
        }
    }
}
