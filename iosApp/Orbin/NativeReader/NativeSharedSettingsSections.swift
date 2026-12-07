import OrbinKit
import SwiftUI

/// Renders shared `NativeSettingRow` items inside Apollo-style Settings sub-pages, reading and
/// writing through `NativeSettingsController` so every setting stays in sync with Kotlin storage.
struct NativeSharedSettingsRowsView: View {
    let sections: [NativeSettingSection]
    let titles: Set<String>

    var body: some View {
        ForEach(sections.filter { titles.contains($0.title) }, id: \.title) { section in
            Section(section.title) {
                ForEach(section.rows, id: \.id) { row in
                    NativeSharedRowView(row: row)
                }
            }
        }
    }
}

/// Renders a single `NativeSettingRow` (toggle, picker, action, or info row).
struct NativeSharedRowView: View {
    let row: NativeSettingRow

    var body: some View {
        switch row.kind {
        case "toggle":
            Toggle(isOn: Binding(
                get: { row.isOn },
                set: { _ in NativeSettingsController.shared.toggle(id: row.id) }
            )) {
                rowLabel(row)
            }
        case "choice":
            Picker(selection: Binding(
                get: { Int(row.selected) },
                set: { NativeSettingsController.shared.select(id: row.id, index: Int32($0)) }
            )) {
                ForEach(Array(row.options.enumerated()), id: \.offset) { index, option in
                    Text(option).tag(index)
                }
            } label: {
                rowLabel(row)
            }
        case "action":
            Button(role: row.destructive ? .destructive : nil) {
                if let url = row.url {
                    NativeUiLinks.shared.open(url: url)
                } else {
                    NativeSettingsController.shared.toggle(id: row.id)
                }
            } label: {
                HStack {
                    rowLabel(row)
                    Spacer()
                    Text(row.value).foregroundStyle(.secondary)
                }
            }
        default:
            HStack {
                rowLabel(row)
                Spacer()
                Text(row.value).foregroundStyle(.secondary)
            }
            .contentShape(Rectangle())
            // The redesign spike (Phase 0): seven taps on the version row. Never merged.
            .onTapGesture(count: 7) {
                if row.id == "version" { nativePresentSpike() }
            }
        }
    }

    private func rowLabel(_ row: NativeSettingRow) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(row.label)
            if let hint = row.hint, !hint.isEmpty {
                Text(hint)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
    }
}
