import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers
@preconcurrency import MandalaCore

/// Background pictures, as Android's `BackgroundImages`: a picked photo is copied into the app's folder
/// (at most 2048 px a side, JPEG) and referenced by a `file:` URL, as the macOS app stores its image path.
/// The folder's absolute path changes between installs, so a stored URL is resolved by its file name.
/// Each favourite and history entry keeps its own picture; `removeUnused` deletes the ones nothing refers to.
enum BackgroundPictures {
    private static let maxSide = 2048
    private static let quality = 0.92

    static let folder: URL = {
        let url = AppFiles.folder.appendingPathComponent("backgrounds", isDirectory: true)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }()

    enum Failure: Error { case unreadable, notStored }

    /// Copies the picture in `data` and returns its `file:` URL. A new name per pick so the settings change
    /// and the preview is drawn. Older pictures stay: favourites and the history may still show them
    /// (REV-6 finding 17); `removeUnused` clears them at the next start.
    static func store(_ data: Data) throws -> String {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                  kCGImageSourceCreateThumbnailFromImageAlways: true,
                  kCGImageSourceCreateThumbnailWithTransform: true,
                  kCGImageSourceThumbnailMaxPixelSize: maxSide,
              ] as CFDictionary)
        else { throw Failure.unreadable }
        let out = NSMutableData()
        guard let dest = CGImageDestinationCreateWithData(out, UTType.jpeg.identifier as CFString, 1, nil) else { throw Failure.notStored }
        CGImageDestinationAddImage(dest, image, [kCGImageDestinationLossyCompressionQuality: quality] as CFDictionary)
        guard CGImageDestinationFinalize(dest) else { throw Failure.notStored }
        let file = folder.appendingPathComponent("background-\(Int(Date().timeIntervalSince1970 * 1000)).jpg")
        try (out as Data).write(to: file, options: .atomic)
        return file.absoluteString
    }

    /// Deletes the pictures that neither the current settings, the favourites nor the history refer to any more
    /// (the rule is core's shared `BackgroundCleanup`). Called once at the start, off the main thread; a picture
    /// picked meanwhile is newer than the start and stays. A stored file that exists but cannot be read (data
    /// protection, a read error) stops the clean-up for this start; nothing is deleted then.
    static func removeUnused() {
        let startedAt = Int64(Date().timeIntervalSince1970 * 1000)
        let manager = FileManager.default
        guard let names = try? manager.contentsOfDirectory(atPath: folder.path), !names.isEmpty else { return }
        var unreadable = false
        // Nil for a missing file; an existing file that cannot be read marks the run as unreadable.
        func text(_ url: URL) -> String? {
            guard manager.fileExists(atPath: url.path) else { return nil }
            do {
                return try String(contentsOf: url, encoding: .utf8)
            } catch {
                unreadable = true
                return nil
            }
        }
        let settings = text(AppFiles.settings), favorites = text(AppFiles.favorites), history = text(HistoryStore.file)
        let unused = IosEditing.shared.unusedBackgroundPictures(
            files: names, settings: settings, favorites: favorites, history: history,
            startedAtMillis: startedAt, unreadable: unreadable)
        for name in unused { try? manager.removeItem(at: folder.appendingPathComponent(name)) }
    }

    /// The file a settings URL points to in this install, found by name; nil when it is not there.
    static func file(forURL url: String) -> URL? {
        let name = URL(string: url)?.lastPathComponent ?? (url as NSString).lastPathComponent
        guard !name.isEmpty else { return nil }
        let file = folder.appendingPathComponent(name)
        return FileManager.default.fileExists(atPath: file.path) ? file : nil
    }
}
