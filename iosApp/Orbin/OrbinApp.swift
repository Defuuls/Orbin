import Combine
import Network
import OrbinKit
import SwiftUI
import UIKit

/// UIKit owns the window and its status-bar controller; every screen remains shared Compose.
@main
final class OrbinAppDelegate: UIResponder, UIApplicationDelegate {
    override init() {
        super.init()
        // Encrypted DNS must be in place before any HTTP client is built. The applicator is
        // registered first, then the default resolver (Cloudflare, encryption required) is
        // applied; AppGraph later applies the saved resolver when settings load.
        // registerBackgroundRefresh can itself initialize AppGraph, so it comes last.
        installEncryptedDns()
        OrbinCloudSync.shared.install()
        OrbinMediaConverter.shared.install()
        BackgroundRefreshKt.registerBackgroundRefresh()
    }

    func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(name: "Orbin", sessionRole: connectingSceneSession.role)
        configuration.sceneClass = UIWindowScene.self
        configuration.delegateClass = OrbinSceneDelegate.self
        return configuration
    }

    func application(
        _ application: UIApplication,
        handleEventsForBackgroundURLSession identifier: String,
        completionHandler: @escaping () -> Void
    ) {
        IosBackgroundMediaFetchKt.handleBackgroundMediaDownloadEvents(
            identifier: identifier,
            completionHandler: completionHandler
        )
    }
}

/// Wires process-wide Network.framework DNS-over-HTTPS to the Kotlin settings: the saved
/// resolver (Cloudflare, Google, OpenDNS or NextDNS), reached by address so looking the resolver
/// up does not go through the network's DNS either.
///
/// Kotlin always asks for `required`. `requireEncryptedNameResolution(false, ...)` does not mean
/// "prefer encrypted, fall back if blocked": it means no requirement, so the system resolver is
/// used and `fallbackResolver` is never consulted. Only `true` makes this process's lookups go to
/// the DoH resolver (when the system's own resolver is not already encrypted). There is no
/// fallback to ordinary DNS: on a network that blocks the resolver, lookups fail.
///
/// This covers URLSession and Network.framework in this process only. WKWebView, AVPlayer and
/// background URLSession transfers resolve names elsewhere; Kotlin's `SystemMediaPolicy` turns
/// those off when the reader chooses strict encrypted DNS.
private func installEncryptedDns() {
    EncryptedDns.shared.setApplicator { url, bootstrapIpsCsv, requiredFlag in
        applyOrbinEncryptedDns(
            resolverURL: url,
            bootstrap: bootstrapIpsCsv.split(separator: ",").map(String.init).filter { !$0.isEmpty },
            required: requiredFlag == "true"
        )
    }
    EncryptedDns.shared.applyDefault()
}

private func applyOrbinEncryptedDns(resolverURL: String, bootstrap: [String], required: Bool) {
    guard let resolver = URL(string: resolverURL) else { return }
    let addresses: [NWEndpoint] = bootstrap.map { .hostPort(host: NWEndpoint.Host($0), port: 443) }
    NWParameters.PrivacyContext.default.requireEncryptedNameResolution(
        required,
        fallbackResolver: .https(resolver, serverAddresses: addresses)
    )
}

/// Hands a tapped home-screen quick action to the Kotlin side, which opens its tab: the one that
/// launched the app, or one tapped while it was already running.
private final class OrbinSceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    private var lockModel: AppLockModel?
    private var lockWindow: UIWindow?
    private var lockObservation: AnyCancellable?

    func scene(
        _ scene: UIScene,
        willConnectTo session: UISceneSession,
        options connectionOptions: UIScene.ConnectionOptions
    ) {
        guard let windowScene = scene as? UIWindowScene else { return }
        if let item = connectionOptions.shortcutItem {
            _ = QuickActions.shared.perform(type: item.type)
        }
        let window = UIWindow(windowScene: windowScene)
        var currentNativeMode = NativeReaderController.shared.isNativeReaderEnabled()
        // Compose receives the full window and handles notch/home-indicator safe areas itself.
        window.rootViewController = currentNativeMode ? nativeRoot(in: windowScene) : composeRoot()
        self.window = window
        window.makeKeyAndVisible()

        NativeReaderController.shared.observeNativeReaderEnabled { enabled in
            let isEnabled = enabled.boolValue
            DispatchQueue.main.async {
                guard isEnabled != currentNativeMode, let activeWindow = self.window else { return }
                currentNativeMode = isEnabled
                activeWindow.rootViewController = isEnabled ? self.nativeRoot(in: windowScene) : self.composeRoot()
            }
        }
    }

    private func nativeRoot(in scene: UIWindowScene) -> UIViewController {
        let lock = lockModel ?? AppLockModel()
        lockModel = lock
        installLockWindow(in: scene, lock: lock)
        return UIHostingController(rootView: LockedNativeRoot(lock: lock))
    }

    /// The Compose root draws its own lock screen, so the native one's window goes away.
    private func composeRoot() -> UIViewController {
        lockObservation = nil
        lockWindow?.isHidden = true
        lockWindow = nil
        return MainViewControllerKt.MainViewController()
    }

    /// The lock cover lives in its own window above the reader's. Drawn inside the reader's root,
    /// it would sit under whatever the native reader presents over itself (the media viewer,
    /// sheets, the in-app browser), leaving those visible while locked and in the app switcher.
    private func installLockWindow(in scene: UIWindowScene, lock: AppLockModel) {
        guard lockWindow == nil else { return }
        let cover = UIWindow(windowScene: scene)
        cover.windowLevel = .alert + 1
        let host = UIHostingController(rootView: AppLockCover(lock: lock))
        host.view.accessibilityViewIsModal = true
        cover.rootViewController = host
        // Shown without becoming key, so presentation still finds the reader's window.
        cover.isHidden = !lock.covered
        lockWindow = cover
        lockObservation = lock.objectWillChange.sink { [weak self, weak lock] _ in
            // objectWillChange fires before the new value is stored.
            DispatchQueue.main.async {
                guard let self, let lock else { return }
                self.lockWindow?.isHidden = !lock.covered
            }
        }
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        completionHandler(QuickActions.shared.perform(type: shortcutItem.type))
    }
}

/// The native reader behind the app lock and screen privacy. The cover itself is drawn in its own
/// window (see `installLockWindow`); while it is up, the reader also takes no taps and is hidden
/// from VoiceOver, so nothing underneath can be reached.
private struct LockedNativeRoot: View {
    @ObservedObject var lock: AppLockModel

    var body: some View {
        NativeRootView()
            .accessibilityHidden(lock.covered)
            .allowsHitTesting(!lock.covered)
    }
}

/// The app lock's state from Kotlin, on the main thread.
private final class AppLockModel: ObservableObject {
    // Covered until the lock has read the settings, as the Compose root is.
    @Published private(set) var locked = false
    @Published private(set) var obscured = true
    @Published private(set) var unlocking = false
    @Published private(set) var message: String?

    var covered: Bool { locked || obscured }

    init() {
        MainViewControllerKt.observeAppLock { [weak self] state in
            let locked = state.locked
            let obscured = state.obscured
            let unlocking = state.unlocking
            let message = state.message
            DispatchQueue.main.async {
                guard let self else { return }
                self.locked = locked
                self.obscured = obscured
                self.unlocking = unlocking
                self.message = message
            }
        }
    }

    func unlock() {
        MainViewControllerKt.requestAppUnlock()
    }
}

/// What covers the native reader: a blank screen while the app is only hidden, and the lock screen,
/// with the same words as the Compose one, while it is locked.
private struct AppLockCover: View {
    @ObservedObject var lock: AppLockModel

    var body: some View {
        ZStack {
            Color(uiColor: .systemBackground).ignoresSafeArea()
            if lock.locked {
                VStack(spacing: 12) {
                    Image(systemName: "lock.fill")
                        .font(.system(size: 44, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .accessibilityHidden(true)
                    Text("Orbin is locked")
                        .font(.title2.weight(.heavy))
                        .multilineTextAlignment(.center)
                        .accessibilityAddTraits(.isHeader)
                    Text(lock.message ?? "Authenticate to continue.")
                        .font(.body)
                        .foregroundStyle(lock.message == nil ? Color.secondary : Color.red)
                        .multilineTextAlignment(.center)
                    if lock.unlocking {
                        Text("Unlocking\u{2026}")
                            .font(.body)
                            .foregroundStyle(.secondary)
                            .padding(.top, 8)
                    } else {
                        Button {
                            lock.unlock()
                        } label: {
                            Text("Unlock").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .controlSize(.large)
                        .padding(.top, 8)
                    }
                }
                .frame(maxWidth: 480)
                .padding(24)
            }
        }
    }
}
