import Foundation
import RecallLibrary

/// Opens the library in a private folder: not in iCloud or device backups, and readable only after the
/// phone has been unlocked once since it started.
enum LibraryLocation {
    static func open(folderName: String = "Library") throws -> LibraryStore {
        let folder = self.folder(folderName)
        try protect(folder)
        return try LibraryStore(path: folder.appending(path: "library.db").path(percentEncoded: false))
    }

    /// Downloaded episodes, next to the library and protected the same way.
    static func audio(folderName: String = "Library") throws -> MediaFiles {
        let audio = audioFolder(folderName)
        try protect(audio)
        return try MediaFiles(folder: audio)
    }

    static func audioFolder(_ folderName: String) -> URL { folder(folderName).appending(path: "Audio", directoryHint: .isDirectory) }

    private static func folder(_ name: String) -> URL { .applicationSupportDirectory.appending(path: name, directoryHint: .isDirectory) }

    /// New files in the folder, including SQLite's temporary ones, take on its protection.
    static func protect(_ folder: URL) throws {
        let protection: [FileAttributeKey: Any] = [.protectionKey: FileProtectionType.completeUntilFirstUserAuthentication]
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true, attributes: protection)
        try FileManager.default.setAttributes(protection, ofItemAtPath: folder.path(percentEncoded: false))
        var folder = folder
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try folder.setResourceValues(values)
    }
}
