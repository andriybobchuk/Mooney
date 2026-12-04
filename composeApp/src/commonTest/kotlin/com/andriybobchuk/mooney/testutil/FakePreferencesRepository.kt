package com.andriybobchuk.mooney.testutil

import com.andriybobchuk.mooney.core.presentation.theme.AppTheme
import com.andriybobchuk.mooney.mooney.domain.settings.ExchangeRateSource
import com.andriybobchuk.mooney.mooney.domain.settings.PreferencesRepository
import com.andriybobchuk.mooney.mooney.domain.settings.ThemeMode
import com.andriybobchuk.mooney.mooney.domain.settings.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakePreferencesRepository(
    initial: UserPreferences = UserPreferences()
) : PreferencesRepository {
    private val prefs = MutableStateFlow(initial)

    override fun getUserPreferences(): Flow<UserPreferences> = prefs

    override suspend fun updatePinnedCategories(categoryIds: List<String>) {
        prefs.value = prefs.value.copy(pinnedCategories = categoryIds)
    }

    override suspend fun updateDefaultCurrency(currency: String) {
        prefs.value = prefs.value.copy(defaultCurrency = currency)
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        prefs.value = prefs.value.copy(themeMode = themeMode)
    }

    override suspend fun updateAppTheme(appTheme: AppTheme) {
        prefs.value = prefs.value.copy(appTheme = appTheme)
    }

    override suspend fun updateNotificationsEnabled(enabled: Boolean) {
        prefs.value = prefs.value.copy(notificationsEnabled = enabled)
    }

    override suspend fun updateAppLanguage(language: String) {
        prefs.value = prefs.value.copy(appLanguage = language)
    }

    override suspend fun updateDefaultExpenseCategory(categoryId: String) {
        prefs.value = prefs.value.copy(defaultExpenseCategory = categoryId)
    }

    override suspend fun updateDefaultIncomeCategory(categoryId: String) {
        prefs.value = prefs.value.copy(defaultIncomeCategory = categoryId)
    }

    override suspend fun updateExcludeTaxesFromTotals(enabled: Boolean) {
        prefs.value = prefs.value.copy(excludeTaxesFromTotals = enabled)
    }

    override suspend fun updateExchangeRateSource(source: ExchangeRateSource) {
        prefs.value = prefs.value.copy(exchangeRateSource = source)
    }

    override suspend fun markOnboardingCompleted() {
        prefs.value = prefs.value.copy(onboardingCompleted = true)
    }

    override suspend fun clearPreferences() {
        prefs.value = UserPreferences()
    }

    override suspend fun getCurrentPreferences(): UserPreferences = prefs.value
}
