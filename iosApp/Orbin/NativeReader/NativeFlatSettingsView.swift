import OrbinKit
import SwiftUI
import UIKit

/// Inset-grouped 12-section Orbin Flat Settings with top `.searchable` + synonyms,
/// `"Advanced"` disclosure, per-section `"Reset this section"`, and no Android-only volume-key row.
struct NativeFlatSettingsView: View {
    let revision: Int
    @Binding var commentTheme: NativeCommentTheme
    @Binding var compactMode: Bool
    @Binding var flatSettings: NativeFlatSettings
    let onOpenOnboarding: () -> Void

    @Environment(\.orbinPalette) private var palette
    @AppStorage("orbin.native.largeCards") private var largeCards: Bool = false
    @AppStorage("orbin.native.textSize") private var textSize: String = "Normal"
    @AppStorage("orbin.native.appIcon") private var appIcon: String = "Default"
    @AppStorage("orbin.native.feedDisplayMode") private var displayModeRaw: String = ""
    @State private var sharedSections: [NativeSettingSection] = []
    @State private var query: String = ""
    @State private var advancedExpanded: Bool = false

    private let gestures = NativeGestureController.shared

    private func matches(_ keywords: String) -> Bool {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return true }
        return keywords.localizedCaseInsensitiveContains(q)
    }

    var body: some View {
        List {
            if matches("general launch board home all swipe back navigation") {
                generalSection
            }
            if matches("appearance theme dark light system amoled sunset sunrise accent rounded corners dim brightness night") {
                appearanceSection
            }
            if matches("feed cards snap fling speed image share sticky threads layout compact grid") {
                feedSection
            }
            if matches("threads replies comment rainbow ocean forest monochrome collapse depth") {
                threadsSection
            }
            if matches("media playback video autoplay mute sound loop nsfw blur violent spoiler") {
                mediaSection
            }
            if matches("gestures swipe post reply short long right left back") {
                gesturesSection
            }
            if matches("accessibility text size font dynamic type reduce motion animation") {
                accessibilitySection
            }
            if matches("saved watched archive history retention downloads photos private") {
                savedSection
            }
            if matches("privacy security lock biometric faceid touchid screen dns doh cloudflare strict") {
                privacySection
            }
            if matches("data storage backup export import cloud clear cache") {
                dataStorageSection
            }
            if matches("developer advanced diagnostics overlay debug") {
                developerSection
            }
            if matches("about version privacy policy contact onboarding") {
                aboutSection
            }
        }
        .listStyle(.insetGrouped)
        .scrollContentBackground(.hidden)
        .background(palette.background)
        .searchable(text: $query, prompt: "Search settings\u{2026}")
        .navigationTitle("Settings")
        .onAppear {
            NativeSettingsController.shared.observe { updated in
                DispatchQueue.main.async { sharedSections = updated }
            }
        }
    }

    // MARK: - 1. General
    private var generalSection: some View {
        Section {
            Picker(selection: Binding(
                get: { NativeJumpController.shared.launchBoardValue() },
                set: { value in
                    if let entry = launchChoices.first(where: {
                        NativeJumpBarKt.nativeLaunchValue(entry: $0) == value
                    }) {
                        NativeJumpController.shared.setLaunchEntry(entry: entry)
                    }
                }
            )) {
                ForEach(launchChoices, id: \.id) { entry in
                    Text(entry.title).tag(NativeJumpBarKt.nativeLaunchValue(entry: entry))
                }
            } label: {
                Text("Open on Launch")
            }

            NavigationLink {
                appIconPicker
            } label: {
                HStack {
                    Text("App Icon")
                    Spacer()
                    Text(appIcon).foregroundStyle(palette.textSecondary)
                }
            }

            resetButton("threads")
        } header: {
            Text("General")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 2. Appearance
    private var appearanceSection: some View {
        Section {
            Picker("Theme", selection: Binding(
                get: { flatSettings.themeMode },
                set: { NativeSettingsController.shared.setThemeMode(mode: $0) }
            )) {
                Text("System").tag("SYSTEM")
                Text("Light").tag("LIGHT")
                Text("Dark").tag("DARK")
            }

            Toggle("AMOLED Black", isOn: Binding(
                get: { flatSettings.amoled },
                set: { NativeSettingsController.shared.setAmoled(enabled: $0) }
            ))

            Toggle("Sunset / Sunrise Theme", isOn: Binding(
                get: { flatSettings.sunsetSunriseTheme },
                set: { NativeSettingsController.shared.setSunsetSunriseTheme(enabled: $0) }
            ))

            Picker("Accent Strength", selection: Binding(
                get: { flatSettings.accentStrength },
                set: { NativeSettingsController.shared.setAccentStrength(strength: $0) }
            )) {
                Text("Standard").tag("STANDARD")
                Text("Strong").tag("STRONG")
            }

            Toggle("Rounded Corners", isOn: Binding(
                get: { flatSettings.roundedCorners },
                set: { NativeSettingsController.shared.setRoundedCorners(enabled: $0) }
            ))

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text("Dim Overlay")
                    Spacer()
                    Text("\(Int(flatSettings.dimOverlayLevel * 100))%")
                        .foregroundStyle(palette.textSecondary)
                        .monospacedDigit()
                }
                Slider(
                    value: Binding(
                        get: { Double(flatSettings.dimOverlayLevel) },
                        set: { NativeSettingsController.shared.setDimOverlayLevel(level: Float($0)) }
                    ),
                    in: 0...0.6,
                    step: 0.05
                )
                .tint(palette.accentFill)
            }

            resetButton("appearance")
        } header: {
            Text("Appearance")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 3. Feed & Cards
    private var feedSection: some View {
        Section {
            Picker("Feed Layout", selection: Binding<NativeFeedDisplayMode>(
                get: {
                    if let mode = NativeFeedDisplayMode(rawValue: displayModeRaw) { return mode }
                    if compactMode { return .detail }
                    if largeCards { return .fullCard }
                    return .card
                },
                set: { mode in
                    displayModeRaw = mode.rawValue
                    compactMode = (mode == .detail)
                    largeCards = (mode == .fullCard)
                }
            )) {
                ForEach(NativeFeedDisplayMode.allCases, id: \.self) { mode in
                    Label(mode.rawValue, systemImage: mode.iconName).tag(mode)
                }
            }

            Toggle("Snap to Cards", isOn: Binding(
                get: { flatSettings.snapToCards },
                set: { NativeSettingsController.shared.setSnapToCards(enabled: $0) }
            ))

            Toggle("Fling Skips Cards", isOn: Binding(
                get: { flatSettings.flingSkipsCards },
                set: { NativeSettingsController.shared.setFlingSkipsCards(enabled: $0) }
            ))

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text("Card Image Share")
                    Spacer()
                    Text("\(flatSettings.cardImageSharePercent)%")
                        .foregroundStyle(palette.textSecondary)
                        .monospacedDigit()
                }
                Slider(
                    value: Binding(
                        get: { Double(flatSettings.cardImageSharePercent) },
                        set: { NativeSettingsController.shared.setCardImageSharePercent(percent: Int32($0)) }
                    ),
                    in: 30...80,
                    step: 5
                )
                .tint(palette.accentFill)
            }

            Picker("Sticky Threads", selection: Binding(
                get: { flatSettings.stickyThreadsMode },
                set: { NativeSettingsController.shared.setStickyThreadsMode(mode: $0) }
            )) {
                Text("Show").tag("SHOW")
                Text("Collapse").tag("COLLAPSE")
                Text("Hide").tag("HIDE")
            }

            resetButton("feed")
        } header: {
            Text("Feed & Cards")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 4. Threads & Replies
    private var threadsSection: some View {
        Section {
            Picker("Comment Theme", selection: $commentTheme) {
                Text("Rainbow").tag(NativeCommentTheme.rainbow)
                Text("Ocean").tag(NativeCommentTheme.ocean)
                Text("Forest").tag(NativeCommentTheme.forest)
                Text("Monochrome").tag(NativeCommentTheme.monochrome)
            }

            Stepper(
                "Auto-collapse Depth: \(flatSettings.autoCollapseDepth == 0 ? "Off" : "\(flatSettings.autoCollapseDepth)")",
                value: Binding(
                    get: { Int(flatSettings.autoCollapseDepth) },
                    set: { NativeSettingsController.shared.setAutoCollapseDepth(depth: Int32($0)) }
                ),
                in: 0...10
            )

            resetButton("threads")
        } header: {
            Text("Threads & Replies")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 5. Media & Playback
    private var mediaSection: some View {
        Section {
            Toggle("Autoplay Videos", isOn: Binding(
                get: { flatSettings.autoplay },
                set: {
                    NativeSettingsController.shared.setPlaybackDefaults(
                        autoplay: $0,
                        startMuted: flatSettings.startMuted,
                        loopVideos: flatSettings.loopVideos
                    )
                }
            ))

            Toggle("Start Videos Muted", isOn: Binding(
                get: { flatSettings.startMuted },
                set: {
                    NativeSettingsController.shared.setPlaybackDefaults(
                        autoplay: flatSettings.autoplay,
                        startMuted: $0,
                        loopVideos: flatSettings.loopVideos
                    )
                }
            ))

            Toggle("Loop Videos", isOn: Binding(
                get: { flatSettings.loopVideos },
                set: {
                    NativeSettingsController.shared.setPlaybackDefaults(
                        autoplay: flatSettings.autoplay,
                        startMuted: flatSettings.startMuted,
                        loopVideos: $0
                    )
                }
            ))

            Picker("NSFW Media", selection: Binding(
                get: { flatSettings.nsfwMode },
                set: { NativeSettingsController.shared.setNsfwMode(mode: $0) }
            )) {
                Text("Show").tag("SHOW")
                Text("Blur").tag("BLUR")
                Text("Hide").tag("HIDE")
            }

            resetButton("media")
        } header: {
            Text("Media & Playback")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 6. Gestures
    private var gesturesSection: some View {
        Section {
            NavigationLink {
                Form {
                    swipeSection("Post Swipes", isReply: false)
                    swipeSection("Reply Swipes", isReply: true)
                    Section("Back Gesture") {
                        Toggle("Swipe Anywhere to Go Back", isOn: Binding(
                            get: { gestures.isSwipeAnywhereToGoBack() },
                            set: { gestures.setSwipeAnywhereToGoBack(enabled: $0) }
                        ))
                    }
                }
                .navigationTitle("Gestures")
                .id(revision)
            } label: {
                Text("Post & Reply Swipes")
            }

            Toggle("Swipe Anywhere to Go Back", isOn: Binding(
                get: { gestures.isSwipeAnywhereToGoBack() },
                set: { gestures.setSwipeAnywhereToGoBack(enabled: $0) }
            ))

            resetButton("gestures")
        } header: {
            Text("Gestures")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 7. Accessibility
    private var accessibilitySection: some View {
        Section {
            Picker("Text Size", selection: $textSize) {
                Text("Small").tag("Small")
                Text("Normal").tag("Normal")
                Text("Large").tag("Large")
                Text("Extra Large").tag("Extra Large")
            }

            Picker("Reduce Motion", selection: Binding(
                get: { Int(flatSettings.reduceMotionMode) },
                set: { NativeSettingsController.shared.setReduceMotionMode(mode: Int32($0)) }
            )) {
                Text("Follow System").tag(-1)
                Text("Off").tag(0)
                Text("On").tag(1)
            }

            resetButton("accessibility")
        } header: {
            Text("Accessibility")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 8. Saved & History
    private var savedSection: some View {
        Section {
            Stepper(
                "Watched Archive: \(flatSettings.watchedArchiveDays)d",
                value: Binding(
                    get: { Int(flatSettings.watchedArchiveDays) },
                    set: { NativeSettingsController.shared.setWatchedArchiveDays(days: Int32($0)) }
                ),
                in: 1...90
            )
            Stepper(
                "History Retention: \(flatSettings.historyRetentionDays)d",
                value: Binding(
                    get: { Int(flatSettings.historyRetentionDays) },
                    set: { NativeSettingsController.shared.setHistoryRetentionDays(days: Int32($0)) }
                ),
                in: 1...365
            )
            resetButton("saved")
        } header: {
            Text("Saved & History")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 9. Privacy & Security
    private var privacySection: some View {
        Section {
            NativeSharedSettingsRowsView(sections: sharedSections, titles: ["Privacy and safety"])
            resetButton("privacy")
        } header: {
            Text("Privacy & Security")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 10. Data & Storage
    private var dataStorageSection: some View {
        Section {
            NativeSharedSettingsRowsView(sections: sharedSections, titles: ["Data and storage"])
        } header: {
            Text("Data & Storage")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 11. Developer (behind Advanced disclosure)
    private var developerSection: some View {
        Section {
            DisclosureGroup("Advanced", isExpanded: $advancedExpanded) {
                Toggle("Developer Overlay", isOn: Binding(
                    get: { flatSettings.developerOverlay },
                    set: { NativeSettingsController.shared.setDeveloperOverlay(enabled: $0) }
                ))
                resetButton("developer")
            }
        } header: {
            Text("Developer")
        }
        .listRowBackground(palette.card)
    }

    // MARK: - 12. About
    private var aboutSection: some View {
        Section {
            NativeSharedSettingsRowsView(sections: sharedSections, titles: ["About"])
            Button("Show Onboarding Again") {
                onOpenOnboarding()
            }
            .foregroundStyle(palette.accent)
        } header: {
            Text("About")
        }
        .listRowBackground(palette.card)
    }

    private func resetButton(_ sectionId: String) -> some View {
        Button("Reset this section", role: .destructive) {
            NativeSettingsController.shared.resetSection(sectionId: sectionId)
        }
    }

    private var appIconPicker: some View {
        List {
            ForEach(["Default", "Dark", "Minimal"], id: \.self) { icon in
                Button {
                    if UIApplication.shared.supportsAlternateIcons {
                        let name = icon == "Default" ? nil : icon
                        UIApplication.shared.setAlternateIconName(name) { error in
                            if error == nil {
                                DispatchQueue.main.async { appIcon = icon }
                            }
                        }
                    } else {
                        appIcon = icon
                    }
                } label: {
                    HStack {
                        Text(icon)
                        Spacer()
                        if appIcon == icon {
                            Image(systemName: "checkmark")
                                .foregroundStyle(palette.accent)
                        }
                    }
                }
                .foregroundStyle(palette.text)
            }
        }
        .listStyle(.insetGrouped)
        .navigationTitle("App Icon")
    }

    private var launchChoices: [NativeJumpEntry] {
        let entries = NativeJumpController.shared.jumpBarEntries(query: "")
        let current = NativeJumpController.shared.launchBoardValue()
        return entries.filter {
            $0.kind == "home" || $0.kind == "all" || $0.isFavorite ||
                NativeJumpBarKt.nativeLaunchValue(entry: $0) == current
        }
    }

    private func swipeSection(_ title: String, isReply: Bool) -> some View {
        Section(title) {
            slotPicker("Short Right", isReply: isReply, leading: true, long: false)
            slotPicker("Long Right", isReply: isReply, leading: true, long: true)
            slotPicker("Short Left", isReply: isReply, leading: false, long: false)
            slotPicker("Long Left", isReply: isReply, leading: false, long: true)
        }
    }

    private func slotPicker(_ title: String, isReply: Bool, leading: Bool, long: Bool) -> some View {
        let current = gestures.swipeSlot(isReply: isReply, leading: leading, long: long)
        return Picker(title, selection: Binding(
            get: { current.name },
            set: { gestures.setSwipeSlot(isReply: isReply, leading: leading, long: long, actionName: $0) }
        )) {
            ForEach(gestures.swipeChoices(isReply: isReply), id: \.name) { action in
                Text(action.label).tag(action.name)
            }
        }
    }
}

/// Per-board override sheet with `"Use global"` reset (`BoardOverrideSettings`).
struct NativeBoardOverrideSheet: View {
    let providerId: String
    let boardCode: String

    @Environment(\.dismiss) private var dismiss
    @Environment(\.orbinPalette) private var palette
    @State private var cardLayout: String = ""
    @State private var defaultSort: String = ""
    @State private var nsfwMode: String = ""
    @State private var cardAutoplay: String = ""
    @State private var autoCollapseDepth: Int = -1
    @State private var hasOverride: Bool = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Card Layout", selection: $cardLayout) {
                        Text("Global").tag("")
                        Text("Cards").tag("CARDS")
                        Text("Full-height").tag("FULL_HEIGHT_CARDS")
                        Text("Compact").tag("COMPACT")
                        Text("List").tag("LIST")
                    }
                    Picker("Default Sort", selection: $defaultSort) {
                        Text("Global").tag("")
                        Text("Bump").tag("BUMP_ORDER")
                        Text("Newest").tag("CREATION_DATE")
                        Text("Replies").tag("REPLY_COUNT")
                        Text("Images").tag("IMAGE_COUNT")
                    }
                    Picker("NSFW Media", selection: $nsfwMode) {
                        Text("Global").tag("")
                        Text("Show").tag("SHOW")
                        Text("Blur").tag("BLUR")
                        Text("Hide").tag("HIDE")
                    }
                    Picker("Card Autoplay", selection: $cardAutoplay) {
                        Text("Global").tag("")
                        Text("Never").tag("NEVER")
                        Text("Wi-Fi").tag("WIFI_ONLY")
                        Text("Always").tag("ALWAYS")
                    }
                    Stepper(
                        autoCollapseDepth < 0 ? "Auto-collapse: Global" : "Auto-collapse: \(autoCollapseDepth)",
                        value: $autoCollapseDepth,
                        in: -1...10
                    )
                } header: {
                    Text("/\(boardCode)/ Overrides")
                }

                if hasOverride {
                    Section {
                        Button("Use global", role: .destructive) {
                            NativeSettingsController.shared.useGlobalBoardSettings(
                                providerId: providerId,
                                boardCode: boardCode
                            )
                            dismiss()
                        }
                    }
                }
            }
            .navigationTitle("/\(boardCode)/")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        NativeSettingsController.shared.setBoardOverride(
                            providerId: providerId,
                            boardCode: boardCode,
                            cardLayout: cardLayout.isEmpty ? nil : cardLayout,
                            defaultSort: defaultSort.isEmpty ? nil : defaultSort,
                            nsfwMode: nsfwMode.isEmpty ? nil : nsfwMode,
                            cardAutoplay: cardAutoplay.isEmpty ? nil : cardAutoplay,
                            autoCollapseDepth: Int32(autoCollapseDepth)
                        )
                        dismiss()
                    }
                }
            }
            .onAppear {
                NativeSettingsController.shared.observeBoardOverride(
                    providerId: providerId,
                    boardCode: boardCode
                ) { override in
                    DispatchQueue.main.async {
                        hasOverride = (override != nil)
                        cardLayout = override?.cardLayout ?? ""
                        defaultSort = override?.defaultSort ?? ""
                        nsfwMode = override?.nsfwMode ?? ""
                        cardAutoplay = override?.cardAutoplay ?? ""
                        autoCollapseDepth = Int(override?.autoCollapseDepth ?? -1)
                    }
                }
            }
        }
    }
}

/// Flat 2-step Onboarding: Step 1 Pick boards, Step 2 Choose theme.
struct NativeOnboardingView: View {
    let boards: [NativeBoardItem]
    let onToggleFavorite: (NativeBoardItem) -> Void
    let onComplete: () -> Void

    @Environment(\.orbinPalette) private var palette
    @State private var step: Int = 0
    @State private var selectedTheme: String = "DARK"
    @State private var amoled: Bool = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                HStack(spacing: 8) {
                    Capsule()
                        .fill(palette.accentFill)
                        .frame(height: 4)
                    Capsule()
                        .fill(step == 1 ? palette.accentFill : palette.divider)
                        .frame(height: 4)
                }
                .padding(.horizontal, 20)
                .padding(.top, 12)

                if step == 0 {
                    stepOneBoards
                } else {
                    stepTwoTheme
                }
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(step == 0 ? "Pick Boards" : "Choose Theme")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Skip") {
                        NativeSettingsController.shared.setOnboardingCompleted(completed: true)
                        onComplete()
                    }
                    .foregroundStyle(palette.textSecondary)
                }
            }
        }
    }

    private var stepOneBoards: some View {
        VStack(spacing: 16) {
            Text("Follow a few boards to fill your Home feed.")
                .font(.subheadline)
                .foregroundStyle(palette.textSecondary)
                .padding(.top, 12)

            List(boards.prefix(30)) { board in
                Button {
                    onToggleFavorite(board)
                } label: {
                    HStack {
                        Text("/\(board.code)/")
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(palette.accent)
                        Text(board.title)
                            .foregroundStyle(palette.text)
                        Spacer()
                        Image(systemName: board.isFavorite ? "checkmark.circle.fill" : "circle")
                            .foregroundStyle(board.isFavorite ? palette.accentFill : palette.divider)
                    }
                }
                .listRowBackground(palette.card)
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)

            Button {
                step = 1
            } label: {
                Text("Next")
                    .font(.headline)
                    .foregroundStyle(palette.onAccent)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(palette.accentFill))
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
        }
    }

    private var stepTwoTheme: some View {
        VStack(spacing: 16) {
            Text("Choose your flat reading palette.")
                .font(.subheadline)
                .foregroundStyle(palette.textSecondary)
                .padding(.top, 12)

            VStack(spacing: 12) {
                themeCard(title: "Dark", subtitle: "Midnight Navy", mode: "DARK", amoled: false, preview: .dark)
                themeCard(title: "Light", subtitle: "Warm Cream", mode: "LIGHT", amoled: false, preview: .light)
                themeCard(title: "AMOLED", subtitle: "True Black", mode: "DARK", amoled: true, preview: .amoled)
                themeCard(title: "System", subtitle: "Match iOS", mode: "SYSTEM", amoled: false, preview: palette)
            }
            .padding(.horizontal, 20)

            Spacer()

            Button {
                NativeSettingsController.shared.setThemeMode(mode: selectedTheme)
                NativeSettingsController.shared.setAmoled(enabled: amoled)
                NativeSettingsController.shared.setOnboardingCompleted(completed: true)
                onComplete()
            } label: {
                Text("Start Reading")
                    .font(.headline)
                    .foregroundStyle(palette.onAccent)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(palette.accentFill))
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
        }
    }

    private func themeCard(
        title: String,
        subtitle: String,
        mode: String,
        amoled isAmoled: Bool,
        preview: OrbinFlatPalette
    ) -> some View {
        let selected = selectedTheme == mode && amoled == isAmoled
        return Button {
            selectedTheme = mode
            amoled = isAmoled
        } label: {
            HStack(spacing: 14) {
                RoundedRectangle(cornerRadius: 8, style: .continuous)
                    .fill(preview.background)
                    .frame(width: 44, height: 44)
                    .overlay(
                        RoundedRectangle(cornerRadius: 6, style: .continuous)
                            .fill(preview.card)
                            .padding(6)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .stroke(preview.divider, lineWidth: 1)
                    )
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.body.weight(.semibold))
                        .foregroundStyle(palette.text)
                    Text(subtitle)
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)
                }
                Spacer()
                if selected {
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundStyle(palette.accentFill)
                }
            }
            .padding(14)
            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(palette.card))
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(selected ? palette.accentFill : palette.divider, lineWidth: selected ? 2 : 1)
            )
        }
    }
}
