import AVFoundation
import ImageIO
import XCTest
@testable import MandalaGenerator

final class ProtectedFilesTests: XCTestCase {
    private var directory: URL!

    override func setUpWithError() throws {
        directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try FileManager.default.removeItem(at: directory)
    }

    func testBrokenCollectionCannotBeReplaced() throws {
        let file = directory.appendingPathComponent("favorites.json")
        let first = FavoritesStore(url: file)
        try first.save([])
        XCTAssertEqual(FavoritesStore(url: file).initial?.count, 0)
        let damaged = Data("[{".utf8)
        try damaged.write(to: file)
        let store = FavoritesStore(url: file)
        XCTAssertNil(store.initial)
        XCTAssertThrowsError(try store.save([]))
        XCTAssertEqual(try Data(contentsOf: file), damaged)
    }

    func testOnlyUsablePicturesReachTheEditor() throws {
        XCTAssertThrowsError(try ParamsJSON.decode(Data(#"{"title":"notes"}"#.utf8)))
        XCTAssertThrowsError(try ParamsJSON.decode(Data(#"{"layers":[]}"#.utf8)))
        XCTAssertEqual(try ParamsJSON.decodeList(Data(#"[{"layers":[]},{"symmetry":8}]"#.utf8)).count, 1)
        var invalid = MandalaParameters()
        invalid.layers = []
        let file = try ParamsJSON.encode([Favorite(parameters: invalid, thumbnailData: Data())])
        XCTAssertThrowsError(try ParamsJSON.decodeFavorites(file))
    }

    @MainActor
    func testCompletedAnimationsCanBeReadBack() async throws {
        let context = try XCTUnwrap(CGContext(
            data: nil, width: 128, height: 128, bitsPerComponent: 8, bytesPerRow: 0,
            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        let first = try XCTUnwrap(context.makeImage())
        context.fill(CGRect(x: 0, y: 0, width: 128, height: 128))
        let frames = [0: first, 1: try XCTUnwrap(context.makeImage())]
        let movie = directory.appendingPathComponent("test.mov")
        try await AnimationFile.write(to: movie) { url in
            try await AppState.writeAnimationMOV(to: url, frames: frames, frameCount: 2, fps: 24, size: 128)
        }
        let tracks = try await AVURLAsset(url: movie).loadTracks(withMediaType: .video)
        XCTAssertEqual(tracks.count, 1)

        let gif = directory.appendingPathComponent("test.gif")
        try await AnimationFile.write(to: gif) { url in
            try AppState.writeAnimationGIF(to: url, frames: frames, frameCount: 2, fps: 24)
        }
        let images = try XCTUnwrap(CGImageSourceCreateWithURL(gif as CFURL, nil))
        XCTAssertEqual(CGImageSourceGetCount(images), 2)
    }

    @MainActor
    func testFailedEncoderPreservesExistingMovieAndRemovesPartialOutput() async throws {
        let target = directory.appendingPathComponent("art.mov")
        let original = Data("original".utf8)
        try original.write(to: target)
        do {
            try await AnimationFile.write(to: target) { url in
                try Data("frame one".utf8).write(to: url)
                XCTAssertEqual(try Data(contentsOf: target), original)
                throw CocoaError(.fileWriteOutOfSpace)
            }
            XCTFail("Expected a failed encode")
        } catch CocoaError.fileWriteOutOfSpace {}
        XCTAssertEqual(try Data(contentsOf: target), original)
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: directory.path), ["art.mov"])

        let complete = Data("complete".utf8)
        try await AnimationFile.write(to: target) { try complete.write(to: $0) }
        XCTAssertEqual(try Data(contentsOf: target), complete)
    }
}
