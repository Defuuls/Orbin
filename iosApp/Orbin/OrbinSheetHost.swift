import OrbinKit
import SwiftUI
import UIKit

/// Presents a new screen.
///
/// iPhone keeps the system sheet. iPad asks [iosSheetStyle] and presents into the window,
/// so UIKit cannot turn the screen into a form sheet or a phone-width card. The points
/// passed across are the window bounds. This file does not compare a width of its own.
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
            content.background(
                OrbinPadSheetHost(item: item, onDismiss: { item = nil }, content: sheet)
            )
        } else {
            content.sheet(item: $item, content: sheet)
        }
    }
}

private struct OrbinPadSheetHost<Item: Identifiable, Sheet: View>: UIViewControllerRepresentable {
    let item: Item?
    let onDismiss: () -> Void
    let content: (Item) -> Sheet

    func makeUIViewController(context: Context) -> OrbinSheetPresenter {
        OrbinSheetPresenter()
    }

    func updateUIViewController(_ presenter: OrbinSheetPresenter, context: Context) {
        presenter.onDismiss = onDismiss
        if let item {
            let id = AnyHashable(item.id)
            if presenter.presentedId != id {
                let host = UIHostingController(rootView: AnyView(content(item)))
                host.view.backgroundColor = .clear
                presenter.present(host, id: id)
            }
        } else {
            presenter.dismissPresented()
        }
    }
}

/// Presents into the window. The frame is the window, in both sheet styles, so the shared
/// Compose sheet measures the real window and not a form-sheet card.
final class OrbinSheetPresenter: UIViewController, UIViewControllerTransitioningDelegate {
    var onDismiss: () -> Void = {}
    private(set) var presentedId: AnyHashable?
    private var pending: (id: AnyHashable, controller: UIViewController)?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.isUserInteractionEnabled = false
        view.backgroundColor = .clear
    }

    func present(_ controller: UIViewController, id: AnyHashable) {
        pending = (id, controller)
        presentPending()
    }

    func dismissPresented() {
        pending = nil
        presentedId = nil
        guard presentedViewController != nil else { return }
        dismiss(animated: true)
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        presentPending()
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        presentPending()
    }

    private func presentPending() {
        guard let pending, presentedViewController == nil, view.window != nil else { return }
        self.pending = nil
        presentedId = pending.id
        let controller = pending.controller
        controller.modalPresentationStyle = .custom
        controller.transitioningDelegate = self
        present(controller, animated: true)
    }

    func presentationController(
        forPresented presented: UIViewController,
        presenting: UIViewController?,
        source: UIViewController
    ) -> UIPresentationController {
        OrbinWindowPresentation(presentedViewController: presented, presenting: presenting)
    }

    func animationController(
        forPresented presented: UIViewController,
        presenting: UIViewController,
        source: UIViewController
    ) -> UIViewControllerAnimatedTransitioning? {
        OrbinCoverTransition(presenting: true)
    }

    func animationController(forDismissed dismissed: UIViewController) -> UIViewControllerAnimatedTransitioning? {
        OrbinCoverTransition(presenting: false)
    }

    func adaptivePresentationStyle(for controller: UIPresentationController) -> UIModalPresentationStyle {
        // `.none` keeps UIKit from adapting this cover into a form sheet.
        .none
    }

    func adaptivePresentationStyle(
        for controller: UIPresentationController,
        traitCollection: UITraitCollection
    ) -> UIModalPresentationStyle {
        .none
    }
}

/// Full-size covers the window. The phone style does too: a centered card would be a form
/// sheet. Compose draws the phone sheet inside this frame from the same decision.
final class OrbinWindowPresentation: UIPresentationController {
    override var frameOfPresentedViewInContainerView: CGRect {
        guard let container = containerView else { return .zero }
        let style = IosSheetPresentationKt.iosSheetStyle(
            widthPoints: Double(container.bounds.width),
            heightPoints: Double(container.bounds.height)
        )
        switch style {
        case .fullSize, .phone:
            return container.bounds
        default:
            return container.bounds
        }
    }

    override func containerViewWillLayoutSubviews() {
        super.containerViewWillLayoutSubviews()
        presentedView?.frame = frameOfPresentedViewInContainerView
        presentedViewController.isModalInPresentation = coversTheWindow
    }

    override func presentationTransitionWillBegin() {
        super.presentationTransitionWillBegin()
        presentedViewController.isModalInPresentation = coversTheWindow
    }

    private var coversTheWindow: Bool {
        guard let container = containerView else { return false }
        return IosSheetPresentationKt.iosSheetStyle(
            widthPoints: Double(container.bounds.width),
            heightPoints: Double(container.bounds.height)
        ) == .fullSize
    }
}

private final class OrbinCoverTransition: NSObject, UIViewControllerAnimatedTransitioning {
    let presenting: Bool

    init(presenting: Bool) {
        self.presenting = presenting
    }

    func transitionDuration(using transitionContext: UIViewControllerContextTransitioning?) -> TimeInterval {
        0.25
    }

    func animateTransition(using transitionContext: UIViewControllerContextTransitioning) {
        let duration = transitionDuration(using: transitionContext)
        if presenting {
            guard
                let to = transitionContext.view(forKey: .to),
                let toController = transitionContext.viewController(forKey: .to)
            else {
                transitionContext.completeTransition(false)
                return
            }
            let end = transitionContext.finalFrame(for: toController)
            to.frame = end.offsetBy(dx: 0, dy: end.height)
            transitionContext.containerView.addSubview(to)
            UIView.animate(withDuration: duration, delay: 0, options: .curveEaseOut) {
                to.frame = end
            } completion: { finished in
                transitionContext.completeTransition(finished)
            }
        } else {
            guard let from = transitionContext.view(forKey: .from) else {
                transitionContext.completeTransition(false)
                return
            }
            let end = from.frame.offsetBy(dx: 0, dy: from.bounds.height)
            UIView.animate(withDuration: duration, delay: 0, options: .curveEaseIn) {
                from.frame = end
            } completion: { finished in
                from.removeFromSuperview()
                transitionContext.completeTransition(finished)
            }
        }
    }
}
