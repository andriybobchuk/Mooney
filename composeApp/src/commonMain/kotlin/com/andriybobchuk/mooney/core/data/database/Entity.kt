package com.andriybobchuk.mooney.core.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val amount: Double,
    val currency: String,
    val emoji: String,
    val assetCategory: String = "BANK_ACCOUNT",
    val isPrimary: Boolean = false,
    val isLiability: Boolean = false,
    // Optional "what it's worth today" for illiquid holdings whose ledger
    // value is a cost basis (Real Estate, Vehicle). Null for everything else;
    // when present, the UI can show an unrealized gain/loss delta vs `amount`.
    val currentMarketValue: Double? = null,
    // User-facing toggle: opt an account out of the "Total Net Worth" number
    // without deleting it (e.g. an emergency stash you don't want padding
    // the daily total). Default true so existing accounts stay counted.
    val includeInNetWorth: Boolean = true,
    // Split of the legacy `isPrimary`: users wanted to pick different default
    // accounts for expenses vs income (e.g. debit card for spending, savings
    // for salary). The invariant "at most one account per role" is enforced
    // by the ViewModel — no DB check, keeps the flag simple.
    val isPrimaryForExpenses: Boolean = false,
    val isPrimaryForIncome: Boolean = false,
    // ISO-8601 instant of the last time the user ran the Reconcile wizard
    // against this account. Null = never reconciled. Powers the "Reconciled
    // X days ago" subtitle on the Balance tab and future "nudge to reconcile"
    // banners after N days of inactivity.
    val lastReconciledAt: String? = null,
    // Absolute path to a user-attached photo. Primarily for Vehicle +
    // Real Estate accounts where the image serves as a visual anchor on the
    // detail sheet (hero header). Null = no image. Stored under the app's
    // documents directory so it survives app upgrades. ImageStorage owns the
    // write/read/delete lifecycle; this entity just points at the file.
    val imagePath: String? = null,
    // Vehicle registration plate, split so the country can drive the plate
    // style independently of the text. Both null = no plate. Only Vehicle
    // accounts ever set these; the app never validates the format beyond
    // trimming + upper-casing because real plate formats vary too much.
    val plateCountry: String? = null,
    val plateText: String? = null
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: String,
    val emoji: String? = null,
    val parentId: String? = null,
    // Optional monthly budget for this category (base currency). When set,
    // the Add Transaction sheet warns if the running month total for the
    // category would push over the limit; Analytics renders a spent/limit
    // progress bar in the breakdown.
    val monthlyLimit: Double? = null
)

@Entity(tableName = "user_currencies")
data class UserCurrencyEntity(
    @PrimaryKey val code: String,
    val sortOrder: Int
)

@Entity
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val subcategoryId: String,
    val amount: Double,
    val accountId: Int,
    val date: String,
    // For cross-currency transfers: the destination account credit amount.
    // Null = legacy / same-currency transfer (use `amount` for both sides).
    val destinationAmount: Double? = null,
    // Optional free-text note. Surfaces in the Analytics breakdown drilldown
    // so users can answer "what was this $42 grocery run again?" months later.
    val description: String? = null,
    // True iff this transaction was created by an iOS Shortcut / App Intent
    // (Wallet card tap, Siri "add expense", URL scheme) rather than being
    // typed by the user. Drives the [AUTO] chip on the row + membership
    // in the Upkeep review queue. Flipped to false the moment the user
    // reviews it (confirms current category or picks a different one).
    val addedByAutomation: Boolean = false
)

@Entity(tableName = "category_usage")
data class CategoryUsageEntity(
    @PrimaryKey val categoryId: String, // The category/subcategory ID
    val usageCount: Int, // Number of times this category was used
    val lastUsedDate: String // ISO date string of last usage
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val emoji: String,
    val title: String,
    val description: String,
    val targetAmount: Double,
    val currency: String,
    val createdDate: String, // ISO date string
    val groupName: String = "General",
    val imagePath: String? = null,
    val trackingType: String = "NET_WORTH",  // "ACCOUNT", "NET_WORTH", "TOTAL_ASSETS"
    val accountId: Int? = null               // only used when trackingType = "ACCOUNT"
)

@Entity(tableName = "goal_groups")
data class GoalGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val emoji: String,
    val color: String,
    val createdDate: String // ISO date string
)

@Entity(tableName = "recurring_transactions")
data class RecurringTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val subcategoryId: String,
    val amount: Double,
    val accountId: Int,
    val dayOfMonth: Int, // 1-31
    val frequency: String, // "DAILY", "WEEKLY", "MONTHLY", "YEARLY"
    val weekDay: Int? = null, // 0-6 for weekly, null otherwise
    val monthOfYear: Int? = null, // 1-12 for yearly, null otherwise
    val isActive: Boolean = true,
    val createdDate: String, // ISO date string
    val lastProcessedDate: String? = null, // Track last time it was processed
    // Free-text note the user attached to the source transaction. Persisted
    // on the recurring template so every pending / materialized instance
    // inherits it — otherwise the user would have to re-type "Landlord —
    // June rent" on every generated tx. Nullable for pre-v21 rows.
    val description: String? = null
)

@Entity(tableName = "pending_transactions")
data class PendingTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val recurringTransactionId: Int,
    val subcategoryId: String,
    val amount: Double,
    val accountId: Int,
    val scheduledDate: String, // ISO date string - when it should be added
    val status: String = "PENDING", // "PENDING", "ACCEPTED", "REJECTED", "SKIPPED"
    val createdDate: String, // ISO date string - when the pending entry was created
    // Copied from the parent RecurringTransactionEntity at generation time,
    // then propagated to the real TransactionEntity when the user accepts
    // the pending row. Nullable for pre-v21 rows.
    val description: String? = null
)

@Entity(tableName = "historical_rates", primaryKeys = ["fromCurrency", "toCurrency", "date"])
data class HistoricalRateEntity(
    val fromCurrency: String,
    val toCurrency: String,
    val date: String,
    val rate: Double
)

@Entity(tableName = "rate_watch_alerts")
data class RateWatchAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fromCurrency: String,
    val toCurrency: String,
    val targetRate: Double,
    val direction: String,
    val isActive: Boolean = true,
    val createdDate: String
)

@Entity(tableName = "asset_categories")
data class AssetCategoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val emoji: String,
    val description: String = "",
    val color: Long = 0xFF3562F6,
    val sortOrder: Int = 0,
    val isLiability: Boolean = false
)

/**
 * Learned mapping from merchant name (as it appears in Apple Wallet) to the
 * category the user last confirmed for that merchant. Populated by the
 * Upkeep review flow — every time the user picks a category for a tx that
 * has a non-blank description, we upsert the pair here. Reads happen in
 * [TransactionIntentHandler] during auto-add: if we recognize the merchant,
 * suggest that category instead of the user's generic default.
 *
 * PK is the lowercased, trimmed merchant string so "Biedronka ", "biedronka",
 * and "BIEDRONKA" all map to the same bucket.
 */
@Entity(tableName = "merchant_category_history")
data class MerchantCategoryHistoryEntity(
    @PrimaryKey val merchantKey: String,
    val categoryId: String,
    val updatedAt: String
)

/**
 * Per-account monthly net-worth snapshot. ONE row per (accountId, date) —
 * date is the ISO LocalDate of a month-end (e.g. "2026-09-30"). The
 * catch-up job writes a batch of these on app open when a new month has
 * started since the last snapshot.
 *
 * We store BOTH the original account currency amount AND the already-
 * converted base-currency amount, plus which base currency was active at
 * snapshot time. This way:
 * - Display path doesn't need to re-run FX conversion for every snapshot.
 * - If the user later changes base currency, old snapshots stay honest
 *   ("your net worth was 50,000 PLN then, which is X EUR today" — we can
 *   either keep the historical PLN value OR convert via live FX, caller's
 *   choice).
 *
 * `isReconstructed = true` marks rows that were backward-calculated from
 * current balance − post-date transactions (approximation for history
 * before the feature shipped). `false` = snapshot captured live when the
 * month actually ended. The timeline UI can label these differently.
 */
@Entity(
    tableName = "net_worth_snapshots",
    indices = [
        androidx.room.Index(value = ["date"]),
        androidx.room.Index(value = ["accountId", "date"], unique = true)
    ]
)
data class NetWorthSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    /** ISO LocalDate of the month-end this snapshot represents. */
    val date: String,
    val accountId: Int,
    val originalCurrency: String,
    val originalAmount: Double,
    val baseCurrency: String,
    val baseAmount: Double,
    val isReconstructed: Boolean,
    /** ISO Instant when the snapshot row was actually written. */
    val createdAt: String
)
