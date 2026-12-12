import Foundation
@preconcurrency import MandalaCore
import XCTest

final class FavoritesStoreTests: XCTestCase {
    func testOnlyAbsentFilesAreSeededAndReadFailuresProtectTheOriginal() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: dir) }
        let url = dir.appendingPathComponent("favorites.json")
        let first = FavoritesStore(url: url, starters: [])
        XCTAssertFalse(first.seedFailed)
        XCTAssertFalse(first.unreadable)
        XCTAssertEqual(try String(contentsOf: url, encoding: .utf8), "[]")
        for broken in ["[{", #"[{"id":"a","parameters":{"layers":[]}}]"#] {
            try Data(broken.utf8).write(to: url)
            let store = FavoritesStore(url: url, starters: [])
            XCTAssertTrue(store.unreadable)
            XCTAssertThrowsError(try store.save([]))
            XCTAssertEqual(try String(contentsOf: url, encoding: .utf8), broken)
        }
        try Data("[]".utf8).write(to: url)
        let empty = FavoritesStore(url: url, starters: [])
        XCTAssertFalse(empty.unreadable)
        try empty.save([])
        try FileManager.default.removeItem(at: dir)
        XCTAssertThrowsError(try empty.save([]))
    }
}
