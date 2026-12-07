import OrbinKit
import SwiftUI

/// Settings > Your Sites: add an image board by its address, pick its engine when asked, and remove
/// sites. Draws the shared `NativeSitesController` state, so it behaves as the Android page does.
struct NativeSitesSettingsPage: View {
    @State private var state = NativeSitesState(
        sites: [],
        removedHosts: [],
        adding: false,
        choices: [],
        message: nil
    )
    @State private var address = ""
    @FocusState private var addressFocused: Bool

    private let controller = NativeSitesController.shared

    var body: some View {
        Form {
            Section {
                TextField("example.org", text: $address)
                    .textContentType(.URL)
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .submitLabel(.go)
                    .focused($addressFocused)
                    .disabled(state.adding)
                    .onSubmit(add)
                    .onChange(of: address) { _ in controller.clearMessage() }
                    .accessibilityLabel("Site address")
                Button(action: add) {
                    HStack {
                        Text(state.adding ? "Looking at the site…" : "Add Site")
                        if state.adding {
                            Spacer()
                            ProgressView()
                        }
                    }
                }
                .disabled(state.adding || address.trimmingCharacters(in: .whitespaces).isEmpty)
            } header: {
                Text("Add a Site")
            } footer: {
                Text(
                    "Orbin looks at the site to find out how to read it. " +
                        "The sites you add stay on this device and aren't included in backups or iCloud."
                )
            }

            if let message = state.message {
                Section {
                    Text(message)
                        .accessibilityAddTraits(.updatesFrequently)
                }
            }

            if !state.choices.isEmpty {
                Section("Which kind of board is it?") {
                    ForEach(state.choices, id: \.id) { choice in
                        Button(choice.label) { controller.pick(engineId: choice.id) }
                    }
                    Button("Cancel", role: .cancel) { controller.cancelChoice() }
                }
            }

            Section("Added Sites") {
                if state.sites.isEmpty {
                    Text("No sites added yet.").foregroundStyle(.secondary)
                }
                ForEach(state.sites, id: \.id) { site in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(site.host)
                        Text(site.detail)
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                    .swipeActions {
                        Button("Remove", role: .destructive) { controller.remove(id: site.id) }
                    }
                    .accessibilityAction(named: "Remove \(site.host)") { controller.remove(id: site.id) }
                }
            }

            if !state.removedHosts.isEmpty {
                Section {
                    ForEach(state.removedHosts, id: \.self) { host in
                        HStack {
                            Text(host)
                            Spacer()
                            Button("Add Again") { controller.add(input: host) }
                                .disabled(state.adding)
                        }
                    }
                } header: {
                    Text("Removed Sites")
                } footer: {
                    Text("Your saved threads from these sites are kept. Add a site again to open them.")
                }
            }
        }
        .navigationTitle("Your Sites")
        .onAppear {
            controller.observe { updated in
                DispatchQueue.main.async { state = updated }
            }
        }
    }

    private func add() {
        let input = address.trimmingCharacters(in: .whitespaces)
        guard !input.isEmpty, !state.adding else { return }
        addressFocused = false
        controller.add(input: input)
    }
}
