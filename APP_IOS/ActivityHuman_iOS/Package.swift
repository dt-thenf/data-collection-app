// swift-tools-version: 5.9
import PackageDescription
let package = Package(
    name: "ActivityHumanCore",
    platforms: [.iOS(.v16), .macOS(.v13)],
    products: [.library(name: "ActivityHumanCore", targets: ["ActivityHumanCore"])],
    targets: [
        .target(name: "ActivityHumanCore", path: "ActivityHuman/Core"),
        .testTarget(name: "ActivityHumanCoreTests", dependencies: ["ActivityHumanCore"], path: "Tests")
    ]
)
