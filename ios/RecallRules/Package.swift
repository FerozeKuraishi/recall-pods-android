// swift-tools-version: 6.0
import PackageDescription

// Rules shared by every iPhone screen and service. No Apple frameworks, so they also build on Linux (IOS-ADR-007).
let package = Package(
    name: "RecallRules",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "RecallRules", targets: ["RecallRules"])],
    targets: [
        .target(name: "RecallRules"),
        .testTarget(name: "RecallRulesTests", dependencies: ["RecallRules"]),
    ]
)
