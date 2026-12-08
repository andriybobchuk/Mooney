package com.andriybobchuk.mooney.mooney.domain.usecase.assets

import com.andriybobchuk.mooney.mooney.domain.Currency

/**
 * Picks the country whose plate style the "Add license plate" form should
 * start on, from the user's base currency. It's only a starting point — the
 * user can switch country in the form — so a rough mapping is fine. Currencies
 * shared by several countries (EUR) default to the largest plate market.
 */
class DefaultPlateCountryUseCase {

    operator fun invoke(baseCurrency: Currency): String = when (baseCurrency) {
        Currency.PLN -> "PL"
        Currency.UAH -> "UA"
        Currency.EUR -> "DE"
        Currency.GBP -> "GB"
        Currency.USD -> "US"
        Currency.CZK -> "CZ"
        Currency.CHF -> "CH"
        Currency.SEK -> "SE"
        Currency.NOK -> "NO"
        Currency.DKK -> "DK"
        Currency.CAD -> "CA"
        Currency.AUD -> "AU"
        Currency.JPY,
        Currency.TRY,
        Currency.BRL,
        Currency.RUB,
        Currency.AED -> "US"
    }
}
