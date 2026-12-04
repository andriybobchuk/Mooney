import AppIntents
import ComposeApp
import Foundation
import UserNotifications

// MARK: - Intent parameters

@available(iOS 16.0, *)
enum MooneyTransactionType: String, AppEnum {
    case expense = "EXPENSE"
    case income = "INCOME"

    static var typeDisplayRepresentation = TypeDisplayRepresentation(name: "Transaction type")
    static var caseDisplayRepresentations: [MooneyTransactionType: DisplayRepresentation] = [
        .expense: DisplayRepresentation(title: "Expense"),
        .income: DisplayRepresentation(title: "Income")
    ]
}

// MARK: - Errors

@available(iOS 16.0, *)
enum MooneyIntentError: Swift.Error, CustomLocalizedStringResourceConvertible {
    case failed(message: String)

    var localizedStringResource: LocalizedStringResource {
        switch self {
        case .failed(let message):
            return LocalizedStringResource(stringLiteral: message)
        }
    }
}

// MARK: - Add Transaction intent

/// AppIntent that logs a new Mooney transaction without opening the app.
///
/// The killer use case: chain from the built-in **Wallet card payment**
/// automation trigger. Wallet exposes the payment Amount, Merchant, and Card
/// as magic variables — wire Amount → the intent's Amount, and Merchant →
/// the intent's Description, and every card payment auto-logs in Mooney with
/// a meaningful label ("Automatically added 64.14 zł for Biedronka").
///
/// `openAppWhenRun = false` so automation doesn't yank the user out of what
/// they're doing. After success we fire a local notification confirming the
/// entry — otherwise silent auto-logs feel invisible.
@available(iOS 16.0, *)
struct AddMooneyTransactionIntent: AppIntent {
    static var title: LocalizedStringResource = "Add Transaction"

    // Single-string literal (no + concatenation) so the compiler can bridge
    // it to LocalizedStringResource. Concatenated Strings don't auto-bridge.
    static var description = IntentDescription(
        "Log a new expense or income in Mooney without opening the app. Best paired with the Wallet card-payment automation trigger.",
        categoryName: "Money",
        searchKeywords: ["transaction", "expense", "income", "spending", "budget", "wallet"]
    )

    static var openAppWhenRun: Bool = false

    @Parameter(title: "Amount")
    var amount: Double

    @Parameter(title: "Type", default: .expense)
    var type: MooneyTransactionType

    @Parameter(
        title: "Description",
        description: "Merchant or note — wire Wallet's Merchant magic variable here for auto-labelled logs."
    )
    var descriptionText: String?

    @Parameter(
        title: "Category",
        description: "Category ID (e.g. groceries, salary). Defaults to your Mooney default."
    )
    var categoryId: String?

    @Parameter(
        title: "Account",
        description: "Account name (e.g. Bank, Cash). Defaults to your primary account."
    )
    var accountTitle: String?

    @Parameter(title: "Date")
    var date: Date?

    // Description is hoisted into the visible summary so users pairing this
    // with Wallet automations can wire the Merchant variable without having
    // to expand the "additional parameters" section.
    static var parameterSummary: some ParameterSummary {
        Summary("Add \(\.$type) of \(\.$amount) for \(\.$descriptionText) to Mooney") {
            \.$categoryId
            \.$accountTitle
            \.$date
        }
    }

    func perform() async throws -> some IntentResult & ProvidesDialog {
        let handler = TransactionIntentHandlerKt.resolveTransactionIntentHandler()

        // Zero-amount path. The Wallet "card tap" trigger fires at NFC
        // handshake time, BEFORE the bank has confirmed the final amount.
        // With a slow connection the amount lags by seconds; with the phone
        // offline (or the bank confirming 20-50 minutes later) it never
        // arrives at all, and Wallet does not fire the automation again when
        // it does. Dropping the event here therefore loses the payment for
        // good. Instead we store a zero-amount placeholder flagged auto-added
        // so it sits in the Upkeep review queue, where the user types the
        // amount from their bank app. The notification is only a nudge; the
        // row is the record.
        guard amount > 0 else {
            let merchantHint = descriptionText?.trimmingCharacters(in: .whitespaces) ?? ""
            let placeholder = try await handler.addMissingAmountTransaction(
                merchant: merchantHint.isEmpty ? nil : merchantHint,
                accountTitle: accountTitle,
                isoDate: isoDateString()
            )
            let label = merchantHint.isEmpty ? "a card payment" : merchantHint
            let subject = merchantHint.isEmpty ? "Card payment" : "Payment at \(merchantHint)"
            postAmountNeededNotification(label: label, placeholderSaved: placeholder.isSuccess)
            if placeholder.isSuccess {
                return .result(dialog: "\(subject) — Apple Wallet didn't report the amount. Open Mooney → Review to add it.")
            }
            return .result(dialog: "\(subject) — Apple Wallet didn't report the amount and Mooney couldn't save a placeholder: \(placeholder.message)")
        }

        let result = try await handler.addTransaction(
            amount: amount,
            typeRaw: type.rawValue,
            categoryId: categoryId,
            accountTitle: accountTitle,
            description: descriptionText,
            isoDate: isoDateString()
        )

        if result.isSuccess {
            postAutoLogNotification(amountFormatted: result.amountFormatted, label: result.label)
            return .result(dialog: IntentDialog(stringLiteral: result.message))
        } else {
            throw MooneyIntentError.failed(message: result.message)
        }
    }

    private func isoDateString() -> String? {
        date.map { pickedDate in
            let formatter = ISO8601DateFormatter()
            formatter.formatOptions = [.withFullDate]
            return formatter.string(from: pickedDate)
        }
    }

    /// Local push for the missing-amount case: Wallet fired the trigger
    /// without an amount. The placeholder row already exists in the Review
    /// queue; this just tells the user to go fill it in. Non-silent sound
    /// because this is action-required, not a passive confirmation.
    private func postAmountNeededNotification(label: String, placeholderSaved: Bool) {
        let content = UNMutableNotificationContent()
        content.title = "Mooney — amount needed"
        content.body = placeholderSaved
            ? "Apple Wallet didn't send the amount for \(label). Open Mooney → Review to add it."
            : "Apple Wallet didn't send the amount for \(label) and Mooney couldn't save it. Add it manually."
        content.sound = .default
        content.userInfo = ["pendingMerchant": label]
        let request = UNNotificationRequest(
            identifier: "mooney.amountneeded.\(UUID().uuidString)",
            content: content,
            trigger: nil
        )
        UNUserNotificationCenter.current().add(request) { _ in }
    }

    /// Local push confirming the auto-log — critical for background-run
    /// intents (Wallet automation) because otherwise the user has no signal
    /// that Mooney actually recorded the payment. Silently no-ops if the
    /// user hasn't granted notification permission; the intent still succeeds.
    private func postAutoLogNotification(amountFormatted: String, label: String) {
        let content = UNMutableNotificationContent()
        content.title = "Mooney"
        content.body = "Automatically added \(amountFormatted) for \(label)"
        content.sound = nil // Silent — Wallet already made the "cha-ching" sound
        let request = UNNotificationRequest(
            identifier: "mooney.autolog.\(UUID().uuidString)",
            content: content,
            trigger: nil // Fire immediately
        )
        UNUserNotificationCenter.current().add(request) { _ in
            // No-op — best-effort. If permission denied, notification is
            // dropped silently and the intent still returns success.
        }
    }
}
