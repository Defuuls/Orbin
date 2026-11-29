import SafariServices
import SwiftUI

/// Apollo-style in-app Safari viewer with automatic Reader mode when available.
struct ApolloSafariView: UIViewControllerRepresentable {
    let url: URL
    var entersReaderIfAvailable: Bool = true

    func makeUIViewController(context: Context) -> SFSafariViewController {
        let config = SFSafariViewController.Configuration()
        config.entersReaderIfAvailable = entersReaderIfAvailable
        let controller = SFSafariViewController(url: url, configuration: config)
        controller.preferredControlTintColor = UIColor.tintColor
        return controller
    }

    func updateUIViewController(_ uiViewController: SFSafariViewController, context: Context) {}
}
