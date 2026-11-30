import OrbinKit
import SwiftUI

/// Every shared Orbin setting (privacy, app lock, playback, history, theme and the rest) drawn as
/// native sections inside the native interface's Settings tab. Values are read and written through
/// `NativeSettingsController`, the same store the full Orbin settings use.
struct NativeSharedSettingsSections: View {
    @State private var sections: [NativeSettingSection] = []
    @Environment(\.openURL) private var openURL

    var body: some View {
        Group {
            ForEach(sections, id: \.title) { section in
                Section(section.title) {
                    ForEach(section.rows, id: \.id) { row in
                        rowView(row)
                    }
                }
            }
            Section {
                Button {
                    NativeSettingsController.shared.openFullSettings()
                } label: {
                    Label("More settings", systemImage: "ellipsis.circle")
                }
            } footer: {
                Text("Backup, iCloud sync, filters, feed columns, per-site playback and cache clearing open in the full Orbin settings. Turn the native iOS interface back on from Appearance there.")
            }
        }
        .onAppear {
            NativeSettingsController.shared.observe { updated in
                DispatchQueue.main.async { sections = updated }
            }
        }
        .onDisappear {
            NativeSettingsController.shared.stopObserving()
        }
    }

    @ViewBuilder
    private func rowView(_ row: NativeSettingRow) -> some View {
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
                if let url = row.url.flatMap(URL.init(string:)) {
                    openURL(url)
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
