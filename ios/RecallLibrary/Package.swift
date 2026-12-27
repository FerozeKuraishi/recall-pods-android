// swift-tools-version: 6.0
import PackageDescription

// Feeds, the saved library and the model behind the screens. No SwiftUI, so it also builds on Linux (IOS-ADR-008).
let package = Package(
    name: "RecallLibrary",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "RecallLibrary", targets: ["RecallLibrary"])],
    dependencies: [.package(path: "../RecallRules")],
    targets: [
        // Linux only: Apple's SDKs already have a SQLite3 module.
        .systemLibrary(name: "CSQLite", providers: [.apt(["libsqlite3-dev"])]),
        .target(name: "RecallLibrary", dependencies: [
            .product(name: "RecallRules", package: "RecallRules"),
            .target(name: "CSQLite", condition: .when(platforms: [.linux])),
        ]),
        .testTarget(name: "RecallLibraryTests", dependencies: ["RecallLibrary"]),
    ]
)
