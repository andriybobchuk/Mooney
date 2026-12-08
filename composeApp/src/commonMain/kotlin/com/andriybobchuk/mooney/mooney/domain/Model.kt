package com.andriybobchuk.mooney.mooney.domain

import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

data class Category(
    val id: String,
    val title: String,
    val type: CategoryType,
    val emoji: String? = null,
    val parent: Category? = null,
    /** Optional monthly budget in base currency. Null = no budget set. */
    val monthlyLimit: Double? = null
) {
    // Category Type
    fun isTypeCategory(): Boolean = parent == null

    // General Category
    fun isGeneralCategory(): Boolean = parent?.isTypeCategory() ?: false

    // Sub Category
    fun isSubCategory(): Boolean = parent?.isGeneralCategory() ?: false

    fun getRoot(): Category = parent?.getRoot() ?: this

    fun resolveEmoji(): String = emoji ?: parent?.emoji ?: parent?.parent?.emoji ?: ""
}

enum class CategoryType {
    EXPENSE,
    INCOME,
    TRANSFER
}

data class Transaction(
    val id: Int,
    val subcategory: Category,
    val amount: Double,
    val account: Account,
    val date: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
    /**
     * For cross-currency transfers only: the amount actually credited to the
     * destination account, in the destination account's currency. Computed at
     * transfer time using the live exchange rate, then frozen on the
     * transaction so future edits/reversals stay consistent even after rates
     * change. Null for non-transfers and for same-currency transfers (where
     * [amount] applies to both sides).
     */
    val destinationAmount: Double? = null,
    /**
     * Optional free-text note the user adds while entering a transaction.
     * Surfaces in the Analytics breakdown drilldown ("$42 grocery — pizza
     * + wine for Andriy's bday") so the user can reconstruct context
     * months later. Never displayed in the main Transactions list to keep
     * that view tight.
     */
    val description: String? = null,
    /**
     * True iff this row was created by an iOS Shortcut / App Intent (Wallet
     * card tap, Siri "add expense", URL scheme) rather than typed by the
     * user. Drives the [AUTO] chip on the Transactions row and membership
     * in the Upkeep review queue. Set back to false the moment the user
     * reviews it (confirms current category or picks a different one).
     */
    val addedByAutomation: Boolean = false
) {
    /**
     * True for a placeholder row the Wallet automation stored when Apple
     * Wallet reported the card tap without an amount (phone offline or the
     * bank confirmed late). Manually entered rows can never have a zero
     * amount, so the pair (auto-added, zero) is unambiguous. The Upkeep
     * review card asks for the amount before such a row can be confirmed.
     */
    val isAmountMissing: Boolean get() = addedByAutomation && amount == 0.0
}

data class Account(
    val id: Int,
    val title: String,
    val amount: Double,
    val currency: Currency,
    val emoji: String,
    val assetCategory: AssetCategory = AssetCategory.BANK_ACCOUNT,
    val assetCategoryId: String = assetCategory.name,
    val isPrimary: Boolean = false,
    val isLiability: Boolean = false,
    // Optional user-set "worth today" for cost-basis assets (Vehicle / Real
    // Estate). Null for everything else. When present, UI shows unrealized
    // gain/loss = currentMarketValue - amount.
    val currentMarketValue: Double? = null,
    // Opt-out flag: false = still visible in the list but excluded from the
    // Total Net Worth summary. Default true keeps the pre-existing behavior.
    val includeInNetWorth: Boolean = true,
    // Role-split of `isPrimary`. Users wanted separate defaults for spending
    // vs receiving so the Add Transaction sheet can preselect the right
    // account per type without hunting. VM enforces "at most one per role".
    val isPrimaryForExpenses: Boolean = false,
    val isPrimaryForIncome: Boolean = false,
    /** Instant of the last time the user ran the Reconcile wizard for this
     *  account. Null = never reconciled. Powers the "Reconciled X ago"
     *  subtitle on the Balance tab. */
    val lastReconciledAt: kotlinx.datetime.Instant? = null,
    /** Absolute path to a user-attached photo (Vehicle / Real Estate hero
     *  header). Null = no image. Managed by ImageStorage. */
    val imagePath: String? = null,
    /** Optional registration plate for Vehicle accounts. Rendered locally as
     *  a country-styled plate on the detail sheet and list row. Null for
     *  every non-vehicle account and for vehicles without a plate. */
    val licensePlate: LicensePlate? = null
)

/**
 * A vehicle registration plate. [countryCode] is an ISO 3166-1 alpha-2 code
 * ("PL", "DE", ...) that picks the visual style; [text] is the plate string
 * exactly as the user wants it shown, already upper-cased and trimmed.
 */
data class LicensePlate(
    val countryCode: String,
    val text: String
)

data class UserCurrency(
    val code: String,
    val sortOrder: Int
)

enum class Currency(val symbol: String) {
    PLN("zł"),
    USD("$"),
    EUR("€"),
    UAH("₴"),
    GBP("£"),
    CHF("Fr"),
    CZK("Kč"),
    SEK("kr"),
    NOK("kr"),
    DKK("kr"),
    JPY("¥"),
    CAD("C$"),
    AUD("A$"),
    TRY("₺"),
    BRL("R$"),
    RUB("₽"),
    AED("د.إ"),
}

data class ExchangeRates(
    val rates: Map<Currency, Double>
) {
    @Suppress("ReturnCount")
    fun convert(amount: Double, from: Currency, to: Currency): Double {
        if (from == to) return amount
        val fromRate = rates[from] ?: return amount
        val toRate = rates[to] ?: return amount
        if (fromRate == 0.0) return amount
        return amount / fromRate * toRate
    }
}

data class HistoricalRate(
    val date: LocalDate,
    val rate: Double
)

enum class GoalTrackingType {
    ACCOUNT,
    NET_WORTH,
    TOTAL_ASSETS
}

data class Goal(
    val id: Int,
    val emoji: String,
    val title: String,
    val description: String,
    val targetAmount: Double,
    val currency: Currency,
    val createdDate: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
    val groupName: String = "General",
    val imagePath: String? = null,
    val trackingType: GoalTrackingType = GoalTrackingType.NET_WORTH,
    val accountId: Int? = null
)

data class GoalGroup(
    val id: Int,
    val name: String,
    val emoji: String,
    val color: String,
    val createdDate: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
)

enum class RecurringFrequency {
    DAILY, WEEKLY, MONTHLY, YEARLY
}

data class RecurringSchedule(
    val frequency: RecurringFrequency,
    val dayOfMonth: Int = 1,
    val weekDay: Int? = null,
    val monthOfYear: Int? = null
) {
    fun toDisplayString(): String {
        return when (frequency) {
            RecurringFrequency.DAILY -> "Every day"
            RecurringFrequency.WEEKLY -> {
                val dayName = weekDay?.let { dayOfWeekName(it) } ?: "Monday"
                "Weekly on $dayName"
            }
            RecurringFrequency.MONTHLY -> "Monthly on the ${ordinal(dayOfMonth)}"
            RecurringFrequency.YEARLY -> {
                val monthName = monthOfYear?.let { monthName(it) } ?: "January"
                "Yearly on $monthName ${ordinal(dayOfMonth)}"
            }
        }
    }
}

data class RecurringTransaction(
    val id: Int,
    val title: String,
    val subcategory: Category?,
    val amount: Double,
    val account: Account?,
    val schedule: RecurringSchedule,
    val isActive: Boolean = true,
    /**
     * Free-text note inherited from the source transaction. Carried on the
     * template so every materialized instance (Pending → real Transaction)
     * shows the same context — e.g. "Landlord — May rent" rendered on
     * every monthly regeneration instead of a bare "Rent" row.
     */
    val description: String? = null
)

private fun ordinal(day: Int): String {
    val suffix = when {
        day in 11..13 -> "th"
        day % 10 == 1 -> "st"
        day % 10 == 2 -> "nd"
        day % 10 == 3 -> "rd"
        else -> "th"
    }
    return "$day$suffix"
}

private fun dayOfWeekName(day: Int): String = when (day) {
    0 -> "Monday"
    1 -> "Tuesday"
    2 -> "Wednesday"
    3 -> "Thursday"
    4 -> "Friday"
    5 -> "Saturday"
    6 -> "Sunday"
    else -> "Monday"
}

private fun monthName(month: Int): String = when (month) {
    1 -> "January"; 2 -> "February"; 3 -> "March"; 4 -> "April"
    5 -> "May"; 6 -> "June"; 7 -> "July"; 8 -> "August"
    9 -> "September"; 10 -> "October"; 11 -> "November"; 12 -> "December"
    else -> "January"
}