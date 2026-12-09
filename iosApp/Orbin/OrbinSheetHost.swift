import OrbinKit
import SwiftUI
import UIKit

/// Presents the shared catalog.
///
/// iPhone keeps the system sheet. iPad uses a full-screen cover in this same SwiftUI tree, so the
/// parent's color scheme, environment values, and environment objects reach the catalog. The cover
/// is the window bounds: UIKit does not turn it into a form sheet. Whether that window is the
/// full-size sheet is [iosSheetUsesFullSize]. This file does not compare a width of its own.
extension View {
    func orbinScreenCover<Item: Identifiable, Sheet: View>(
        item: Binding<Item?>,
        @ViewBuilder content: @escaping (Item) -> Sheet
    ) -> some View {
        modifier(OrbinScreenCover(item: item, sheet: content))
    }
}

private struct OrbinScreenCover<Item: Identifiable, Sheet: View>: ViewModifier {
    @Binding var item: Item?
    let sheet: (Item) -> Sheet

    func body(content: Content) -> some View {
        if UIDevice.current.userInterfaceIdiom == .pad {
            content.fullScreenCover(item: $item) { value in
                OrbinCatalogCover(value: value, sheet: sheet)
            }
        } else {
            content.sheet(item: $item, content: sheet)
        }
    }
}

/// Reapplies the environment the reader is already in, then locks the cover to the window.
private struct OrbinCatalogCover<Item: Identifiable, Sheet: View>: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.verticalSizeClass) private var verticalSizeClass
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @Environment(\.locale) private var locale
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    let value: Item
    let sheet: (Item) -> Sheet

    var body: some View {
        sheet(value)
            .environment(\.colorScheme, colorScheme)
            .environment(\.horizontalSizeClass, horizontalSizeClass)
            .environment(\.verticalSizeClass, verticalSizeClass)
            .environment(\.scenePhase, scenePhase)
            .environment(\.layoutDirection, layoutDirection)
            .environment(\.dynamicTypeSize, dynamicTypeSize)
            .environment(\.locale, locale)
            .environment(\.accessibilityReduceMotion, reduceMotion)
            .background(OrbinWindowCoverLock())
    }
}

/// The presented cover's frame is the window. A full-size window cannot be swiped away.
private struct OrbinWindowCoverLock: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let controller = UIViewController()
        controller.view.backgroundColor = .clear
        controller.view.isUserInteractionEnabled = false
        return controller
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {
        guard let host = controller.parent else { return }
        let bounds = host.view.window?.bounds ?? host.view.bounds
        host.view.frame = host.view.window?.bounds ?? bounds
        host.isModalInPresentation = IosSheetPresentationKt.iosSheetUsesFullSize(
            widthDp: Double(bounds.width),
            heightDp: Double(bounds.height)
        )
    }
}
