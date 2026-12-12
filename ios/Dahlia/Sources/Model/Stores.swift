import Foundation
@preconcurrency import MandalaCore

/// The app's own files in Application Support (PLAN-4 section 3.3), with Android's names and the macOS
/// app's formats (ADR-0003), so "Open file" and "Save settings" stay interchangeable later.
enum AppFiles {
    static let folder: URL = {
        let url = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }()

    static let settings = folder.appendingPathComponent("last-settings.json")
    static let favorites = folder.appendingPathComponent("favorites.json")
    static let palettes = folder.appendingPathComponent("palettes.json")
    static let myQuotes = folder.appendingPathComponent("my-quotes.json")

    /// The own palettes and quotes are written in order on this queue, never two at once.
    static let writes = DispatchQueue(label: "one.tearoom.mandala.files", qos: .utility)

    /// Writes to a temporary file and moves it over the old one, so a crash never leaves half a file.
    static func write(_ text: String, to url: URL) throws {
        try Data(text.utf8).write(to: url, options: .atomic)
    }
}

/// The last settings across restarts, as Android's `SettingsStore`.
enum SettingsStore {
    static func load() -> MandalaParameters? {
        guard let text = try? String(contentsOf: AppFiles.settings, encoding: .utf8) else { return nil }
        return IosBridge.shared.decodeOrNull(json: text)
    }

    static func save(_ params: MandalaParameters) {
        try? AppFiles.write(IosBridge.shared.encode(params: params), to: AppFiles.settings)
    }
}

/// The favourites in the macOS app's format, as Android's `FavoritesStore`: on the very first start
/// (no file yet) the starters are written, so they come only once and can be deleted like any other.
struct FavoritesStore {
    let url: URL
    let initial: [Favorite]
    let unreadable: Bool
    let seedFailed: Bool

    init(url: URL = AppFiles.favorites, starters: @autoclosure () -> [Favorite] = Starters.all) {
        self.url = url
        do {
            let text = try String(contentsOf: url, encoding: .utf8)
            let decoded = IosBridge.shared.decodeFavorites(json: text)
            initial = decoded ?? []
            unreadable = decoded == nil
            seedFailed = false
        } catch CocoaError.fileReadNoSuchFile {
            let list = starters()
            initial = list
            unreadable = false
            seedFailed = (try? AppFiles.write(IosBridge.shared.encodeFavorites(favorites: list), to: url)) == nil
        } catch {
            initial = []
            unreadable = true
            seedFailed = false
        }
    }

    func save(_ favorites: [Favorite]) throws {
        guard !unreadable else { throw CocoaError(.fileReadCorruptFile) }
        try AppFiles.write(IosBridge.shared.encodeFavorites(favorites: favorites), to: url)
    }
}

/// The user's own palettes in `palettes.json`, in the macOS app's format (ADR-0021), as Android's `MyPalettesStore`.
enum PalettesStore {
    static func load() -> [CustomPalette] {
        guard let text = try? String(contentsOf: AppFiles.palettes, encoding: .utf8) else { return [] }
        return IosEditing.shared.decodePalettes(json: text)
    }

    static func save(_ palettes: [CustomPalette]) {
        try? AppFiles.write(IosEditing.shared.encodePalettes(palettes: palettes), to: AppFiles.palettes)
    }
}

/// The user's own quotes in `my-quotes.json`, as Android's `MyQuotesStore`.
enum MyQuotesStore {
    static func load() -> [Quote] {
        guard let text = try? String(contentsOf: AppFiles.myQuotes, encoding: .utf8) else { return [] }
        return IosEditingParts.shared.decodeQuotes(json: text)
    }

    static func save(_ quotes: [Quote]) {
        try? AppFiles.write(IosEditingParts.shared.encodeQuotes(quotes: quotes), to: AppFiles.myQuotes)
    }
}

/// The quote languages switched on in the quote list, kept across starts; until the user chooses, the
/// device's preferred languages that have quotes, then English (ADR-0019, as Android's `QuoteLanguages`).
enum QuoteLanguagesStore {
    private static let key = "quoteLanguages"

    static func load() -> [String] {
        let saved = UserDefaults.standard.stringArray(forKey: key)
        let device = Locale.preferredLanguages.map { Locale(identifier: $0).language.languageCode?.identifier ?? $0 }
        return IosEditingParts.shared.quoteLanguages(saved: saved, preferred: device)
    }

    static func save(_ languages: [String]) {
        UserDefaults.standard.set(languages, forKey: key)
    }
}

/// The daily wallpaper's ticked favourites (ADR-0014), which the widgets' daily turn follows too (ADR-0020); nil for
/// all, as Android's `DailyWallpaper` choice. Read here since WP-10; the page that ticks them comes with WP-11.
enum DailyChoiceStore {
    private static let key = "dailyChosen"

    static func load() -> Set<String>? {
        UserDefaults.standard.stringArray(forKey: key).map(Set.init)
    }

    static func save(_ chosen: Set<String>?) {
        if let chosen { UserDefaults.standard.set(chosen.sorted(), forKey: key) } else { UserDefaults.standard.removeObject(forKey: key) }
    }
}

/// The 21 starter favourites shared with Android (`android/app/src/main/assets/starter-favorites.json`).
enum Starters {
    static let all: [Favorite] = {
        guard let url = Bundle.main.url(forResource: "starter-favorites", withExtension: "json"),
              let text = try? String(contentsOf: url, encoding: .utf8) else { return [] }
        return IosBridge.shared.decodeFavorites(json: text) ?? []
    }()

    /// The starter the app icon was made from; a fresh install opens on it.
    static var firstMandala: MandalaParameters? {
        all.first { $0.id == IosBridge.shared.FIRST_MANDALA_ID }?.parameters
    }
}
