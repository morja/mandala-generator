import Foundation

/// A missing file starts an empty collection. A failed read must never authorize replacing the original.
struct FavoritesStore {
    let url: URL
    let initial: [Favorite]?

    init(url: URL) {
        self.url = url
        do {
            initial = try ParamsJSON.decodeFavorites(Data(contentsOf: url))
        } catch CocoaError.fileReadNoSuchFile {
            initial = []
        } catch {
            initial = nil
        }
    }

    func save(_ favorites: [Favorite]) throws {
        guard initial != nil else { throw CocoaError(.fileReadCorruptFile) }
        try ParamsJSON.encode(favorites).write(to: url, options: .atomic)
    }
}

enum AnimationFile {
    /// Keep the previous movie until the encoder has finished and closed its output.
    @MainActor
    static func write(to url: URL, encode: (URL) async throws -> Void) async throws {
        let temporary = url.deletingLastPathComponent()
            .appendingPathComponent(".\(UUID().uuidString).\(url.pathExtension)")
        defer { try? FileManager.default.removeItem(at: temporary) }
        try Task.checkCancellation()
        try await encode(temporary)
        try Task.checkCancellation()
        // The two paths are siblings, so rename commits the completed file in one operation.
        guard rename(temporary.path, url.path) == 0 else {
            throw POSIXError(POSIXErrorCode(rawValue: errno) ?? .EIO)
        }
    }
}
