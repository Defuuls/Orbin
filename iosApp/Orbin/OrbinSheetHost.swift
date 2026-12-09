import SwiftUI
import UIKit

/// Presents the shared catalog.
///
/// iPhone keeps the system sheet. iPad uses a full-screen cover in this same SwiftUI tree, so the
/// parent's color scheme, environment values, and environment objects reach the catalog. The cover
/// fills the window and cannot be swiped away. This file does not compare a width of its own.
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
            content.fullScreenCover(item: $item, content: sheet)
        } else {
            content.sheet(item: $item, content: sheet)
        }
    }
}
