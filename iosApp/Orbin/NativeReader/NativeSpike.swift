import OrbinKit
import UIKit

/// Opens the redesign spike (Phase 0) full screen over whatever is showing. It lives on the
/// spike's draft branch only and is reached by tapping Settings' version row seven times.
func nativePresentSpike() {
    guard let presenter = nativeTopPresenter() else { return }
    weak var shown: UIViewController?
    let spike = SpikeViewControllerKt.SpikeViewController(onClose: { shown?.dismiss(animated: true) })
    shown = spike
    spike.modalPresentationStyle = .fullScreen
    presenter.present(spike, animated: true)
}
