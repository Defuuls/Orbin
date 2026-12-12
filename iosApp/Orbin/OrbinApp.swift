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
        installEncryptedDns()
        OrbinCloudSync.shared.install()
        OrbinMediaConverter.shared.install()
        ShortcutInstallKt.installIosShortcutCommandHost(host: ShortcutCommandInstaller())
    }

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        // registerBackgroundRefresh can itself initialize AppGraph, so it runs after launch
        // once encrypted DNS is already installed.
        BackgroundRefreshKt.registerBackgroundRefresh()
        return true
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
    /// Applies the lock cover to the reader's root: no taps and hidden from VoiceOver while covered.
    private var applyCover: ((Bool) -> Void)?
    /// The Compose root while it is on screen; it holds the existing reader's host.
    private var composeRoot: IosRoot?
    /// This scene's window. A second scene has its own id and its own record.
    private var windowId = ""

    func scene(
        _ scene: UIScene,
        willConnectTo session: UISceneSession,
        options connectionOptions: UIScene.ConnectionOptions
    ) {
        guard let windowScene = scene as? UIWindowScene else { return }
        windowId = session.persistentIdentifier
        let bounds = windowScene.coordinateSpace.bounds
        IosWindowsKt.attachIosWindow(
            id: windowId,
            widthDp: Double(bounds.width),
            heightDp: Double(bounds.height)
        )
        if let item = connectionOptions.shortcutItem {
            _ = QuickActions.shared.perform(type: item.type)
        }
        let window = UIWindow(windowScene: windowScene)
        window.rootViewController = makeRoot(in: windowScene)
        self.window = window
        window.makeKeyAndVisible()
    }

    func sceneDidDisconnect(_ scene: UIScene) {
        IosWindowsKt.detachIosWindow(id: windowId)
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        didUpdate previousCoordinateSpace: UICoordinateSpace,
        interfaceOrientation previousInterfaceOrientation: UIInterfaceOrientation,
        traitCollection previousTraitCollection: UITraitCollection
    ) {
        let bounds = windowScene.coordinateSpace.bounds
        IosWindowsKt.resizeIosWindow(
            id: windowId,
            widthDp: Double(bounds.width),
            heightDp: Double(bounds.height)
        )
    }

    /// The shared first run replaces the reader only when the onboarding flag is on and this
    /// install has not finished setup. #999 left iOS without the Compose first run. Existing
    /// readers, who already follow a board, stay on the native reader.
    private func makeRoot(in scene: UIWindowScene) -> UIViewController {
        let root = nativeRoot(in: scene)
        if FirstRunHostKt.redesignOnboardingEnabled() {
            FirstRunHostKt.iosReaderNeedsFirstRun { [weak self] needs in
                guard needs.boolValue, let self, let window = self.window, let active = window.windowScene else {
                    return
                }
                window.rootViewController = self.firstRunRoot(in: active)
            }
        }
        return root
    }

    private func firstRunRoot(in scene: UIWindowScene) -> UIViewController {
        let lock = lockModel ?? AppLockModel()
        lockModel = lock
        let controller = FirstRunHostKt.firstRunViewController { [weak self] in
            guard let self, let window = self.window, let active = window.windowScene else { return }
            window.rootViewController = self.nativeRoot(in: active)
        }
        installLockWindow(in: scene, lock: lock, applyCover: nil)
        return controller
    }

    private func nativeRoot(in scene: UIWindowScene) -> UIViewController {
        if DevicePerfLaunch.requested() {
            return UIHostingController(rootView: DevicePerfRoot())
        }
        let lock = lockModel ?? AppLockModel()
        lockModel = lock
        let perfBuild = Bundle.main.url(forResource: "DevicePerfClips", withExtension: nil) != nil
        if IosRootKt.composeRootEnabled(perfBuild: perfBuild) {
            // Present the reader's sheets beside the Compose view. A sheet presented by the
            // Compose controller itself is omitted from its accessibility elements.
            return ComposePresentationHost(content: composeRootController(in: scene, lock: lock))
        }
        let rootHost = UIHostingController(rootView: LockedNativeRoot(isCovered: lock.covered))
        installLockWindow(in: scene, lock: lock) { covered in
            rootHost.rootView = LockedNativeRoot(isCovered: covered)
        }
        return rootHost
    }

    /// The Compose root, hosting the existing reader for every tab
    /// whose flag is still off. The lock window stays above it as it does above the native root.
    private func composeRootController(in scene: UIWindowScene, lock: AppLockModel) -> UIViewController {
        composeRoot?.dispose()
        let existing = ExistingReaderTabs()
        let root = IosRoot(
            existing: existing,
            onFirstFrame: { ShellSignpost.drawn(root: "compose") },
            onDrawTimedOut: { [weak self] in
                self?.fallBackToExistingRoot()
            },
            windowId: windowId
        )
        existing.root = root
        composeRoot = root
        let controller = root.controller()
        let cover: (Bool) -> Void = { [weak controller] covered in
            ComposeRootCover.apply(covered: covered, to: controller?.view)
        }
        cover(lock.covered)
        installLockWindow(in: scene, lock: lock, applyCover: cover)
        return controller
    }

    /// The Compose root did not draw in time. This launch shows the existing reader instead, with
    /// the lock cover still above it. The window root stays a `ComposePresentationHost`, so a sheet
    /// that is already up keeps that presentation context. The next launch tries the Compose root again.
    private func fallBackToExistingRoot() {
        guard composeRoot != nil, let window = window, let scene = window.windowScene else { return }
        composeRoot?.dispose()
        composeRoot = nil
        let lock = lockModel ?? AppLockModel()
        lockModel = lock
        let reader = UIHostingController(rootView: LockedNativeRoot(isCovered: lock.covered))
        installLockWindow(in: scene, lock: lock) { [weak reader] covered in
            reader?.rootView = LockedNativeRoot(isCovered: covered)
            ComposeRootCover.apply(covered: covered, to: reader?.view)
        }
        if let host = window.rootViewController as? ComposePresentationHost {
            host.fallBackToExistingReader(reader)
        } else {
            window.rootViewController = ComposePresentationHost(content: reader)
        }
        ComposeRootCover.apply(covered: lock.covered, to: reader.view)
    }

    /// The lock cover lives in its own window above the reader's. Drawn inside the reader's root,
    /// it would sit under whatever the native reader presents over itself (the media viewer,
    /// sheets), leaving those visible while locked and in the app switcher.
    private func installLockWindow(
        in scene: UIWindowScene,
        lock: AppLockModel,
        applyCover: ((Bool) -> Void)?
    ) {
        if let applyCover {
            self.applyCover = applyCover
        }
        guard lockWindow == nil else { return }
        let cover = UIWindow(windowScene: scene)
        cover.windowLevel = OrbinWindowLevels.lockCover
        let host = UIHostingController(rootView: AppLockCover(lock: lock))
        host.view.accessibilityViewIsModal = true
        cover.rootViewController = host
        // Shown without becoming key, so presentation still finds the reader's window.
        cover.isHidden = !lock.covered
        lockWindow = cover
        lockObservation = lock.$locked
            .combineLatest(lock.$obscured)
            .map { !($0 || $1) }
            .removeDuplicates()
            .sink { [weak self] isHidden in
                self?.lockWindow?.isHidden = isHidden
                self?.applyCover?(!isHidden)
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
    let isCovered: Bool

    var body: some View {
        NativeRootView()
        .onAppear { ShellSignpost.drawn(root: "native") }
        .accessibilityHidden(isCovered)
        .allowsHitTesting(!isCovered)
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

    private var cancelObserver: (() -> Void)?

    init() {
        cancelObserver = MainViewControllerKt.observeAppLock { [weak self] state in
            let locked = state.locked
            let obscured = state.obscured
            let unlocking = state.unlocking
            let message = state.message
            let apply = {
                guard let self else { return }
                self.locked = locked
                self.obscured = obscured
                self.unlocking = unlocking
                self.message = message
            }
            if Thread.isMainThread {
                apply()
            } else {
                DispatchQueue.main.async(execute: apply)
            }
        }
    }

    deinit {
        cancelObserver?()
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
