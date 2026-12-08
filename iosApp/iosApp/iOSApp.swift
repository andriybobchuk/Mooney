import SwiftUI
import FirebaseCore
import UserNotifications
import ComposeApp

class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {

    // Per-screen orientation lock. The default is .portrait so every
    // existing screen behaves exactly as before. The AnalyticsTimeline
    // screen temporarily flips this to .landscape via a Kotlin→Swift
    // NSNotification (name = "MooneyLockOrientation"), then restores
    // it to .portrait when the user leaves the screen.
    static var orientationLock: UIInterfaceOrientationMask = .portrait

    func application(
        _ application: UIApplication,
        supportedInterfaceOrientationsFor window: UIWindow?
    ) -> UIInterfaceOrientationMask {
        return AppDelegate.orientationLock
    }

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        // Kotlin side posts "MooneyLockOrientation" with an NSNumber bool
        // whenever LockLandscape(enabled=…) enters / leaves composition.
        // Driven by [AnalyticsTimelineScreen]; see LockOrientation.ios.kt.
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(onLockOrientation(_:)),
            name: Notification.Name("MooneyLockOrientation"),
            object: nil
        )
        FirebaseApp.configure()
        Analytics.shared.setBridge(bridge: FirebaseAnalyticsBridge())
        RemoteConfig.shared.setBridge(bridge: RemoteConfigBridge())
        // Ads — currently a no-op bridge. When the Google Mobile Ads SwiftPM
        // dependency is added (see AdMobBridge.swift header), this single
        // setBridge call is all that activates the SDK from app launch.
        Ads.shared.setBridge(bridge: AdMobBridge())
        Ads.shared.initialize()
        // Billing — wire the Swift StoreKit 2 bridge into the Koin-managed
        // IosBillingManager so purchase() uses native async/await instead of
        // the Kotlin-side SKPaymentQueue path. Eliminates the stuck-spinner
        // failure mode we hit on iPad. iOS 15+ required for StoreKit 2.
        if #available(iOS 15.0, *) {
            IosBillingBridgeKt.setIosBillingBridge(bridge: IosBillingBridgeImpl())
        }
        // Screenshot bulk-import (Phase 3) — bridge presents SwiftUI
        // PhotosPicker + Apple Vision OCR; Kotlin runs the amount/merchant
        // regex + dedup pipeline on the results. iOS 16+ required for
        // PhotosPicker (iOS 14+ UIImagePickerController fallback not worth
        // the complexity — our min target is already iOS 16).
        if #available(iOS 16.0, *) {
            ScreenshotOcrBridgeKt.setScreenshotOcrBridge(bridge: ScreenshotOcrBridgeImpl())
        }
        // Account photo hero (Vehicle / Real Estate) — uses the same
        // SwiftUI PhotosPicker as the OCR bridge but with
        // selectionLimit=1 and persists a single JPEG to Documents.
        if #available(iOS 16.0, *) {
            AccountImagePickerKt.setAccountImagePickerBridge(bridge: AccountImagePickerBridgeImpl())
        }
        // Liquid Glass preview backed out — see earlier commits on this
        // branch for the bridge registration that used to live here.
        // Register as UNUserNotificationCenter delegate so we can fire
        // `notification_opened` when a user taps the reminder. Without
        // setting a delegate, UN silently drops the tap callback.
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    // Foreground presentation — show the reminder banner even when the app
    // is already open. Without this, iOS suppresses the notification until
    // background, which breaks parity with Android where the reminder is
    // always visible when it fires.
    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .sound])
    }

    // Fires when the user taps the notification (foreground OR background
    // tap — iOS routes both paths here). Delegates to the shared Kotlin
    // NotificationTelemetry so the Android + iOS attribution events land
    // in Firebase under the same name.
    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        NotificationTelemetry().markOpened()
        completionHandler()
    }

    @objc func onLockOrientation(_ notification: Notification) {
        let landscape = (notification.object as? NSNumber)?.boolValue ?? false
        AppDelegate.orientationLock = landscape ? .landscape : .portrait
        DispatchQueue.main.async {
            if #available(iOS 16.0, *) {
                // iOS 16+ API: ask the window scene to update its
                // geometry to match the newly-permitted orientations.
                let scenes = UIApplication.shared.connectedScenes
                guard let windowScene = scenes
                    .compactMap({ $0 as? UIWindowScene })
                    .first else { return }
                let orientations: UIInterfaceOrientationMask = landscape ? .landscape : .portrait
                windowScene.requestGeometryUpdate(.iOS(interfaceOrientations: orientations))
                windowScene.keyWindow?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
            } else {
                UIViewController.attemptRotationToDeviceOrientation()
            }
        }
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var delegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                // Deep-link fallback for pre-iOS-16 devices AND for Shortcut
                // authors who prefer a raw URL over the App Intent. Handles
                // mooney://add-tx?amount=12.5&type=expense&category=coffee&...
                // See AddMooneyTransactionIntent.swift for the parameter map.
                .onOpenURL { url in
                    handleMooneyURL(url)
                }
        }
    }

    private func handleMooneyURL(_ url: URL) {
        guard url.scheme == "mooney",
              let components = URLComponents(url: url, resolvingAgainstBaseURL: false),
              components.host == "add-tx" else { return }

        let items = components.queryItems ?? []
        func value(_ key: String) -> String? {
            items.first(where: { $0.name == key })?.value
        }

        guard let amountStr = value("amount"), let amount = Double(amountStr), amount > 0 else {
            return
        }
        let typeRaw = value("type")?.uppercased() ?? "EXPENSE"

        Task {
            let handler = TransactionIntentHandlerKt.resolveTransactionIntentHandler()
            _ = try? await handler.addTransaction(
                amount: amount,
                typeRaw: typeRaw,
                categoryId: value("category"),
                accountTitle: value("account"),
                description: value("note"),
                isoDate: value("date")
            )
        }
    }
}