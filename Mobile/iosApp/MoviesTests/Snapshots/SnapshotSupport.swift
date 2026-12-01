import Shared
import SnapshotTesting
import SwiftUI
import Testing
import UIKit

@testable import Movies

/// The appearance matrix every screen is recorded in.
nonisolated enum SnapshotVariant: String, CaseIterable, CustomTestStringConvertible {
    case light
    case dark
    case largeText

    var testDescription: String { rawValue }

    static let colorSchemes: [SnapshotVariant] = [.light, .dark]

    @MainActor
    private static func traits(
        style: UIUserInterfaceStyle,
        size: UIContentSizeCategory = .large
    ) -> UITraitCollection {
        UITraitCollection { traits in
            traits.userInterfaceStyle = style
            traits.preferredContentSizeCategory = size
        }
    }

    @MainActor
    var traits: UITraitCollection {
        switch self {
        case .light: Self.traits(style: .light)
        case .dark: Self.traits(style: .dark)
        case .largeText: Self.traits(style: .light, size: .accessibilityLarge)
        }
    }
}

/// Records `view` full-screen on an iPhone-sized canvas, after animations settle. References live in
/// `Mobile/iosApp/SnapshotReferences`, outside the test target so they are never copied into the test bundle.
/// Reference images depend on the simulator OS: record and verify on the same device and OS.
@MainActor
func assertScreenSnapshot(
    _ view: some View,
    named name: String,
    variant: SnapshotVariant,
    fileID: StaticString = #fileID,
    filePath: StaticString = #filePath,
    testName: String = #function,
    line: UInt = #line,
    column: UInt = #column
) {
    let host = UIHostingController(
        rootView:
            view
            .environment(\.posterImageOverride, PosterImageOverride(image: SnapshotPosters.image(for:)))
    )
    let failure = verifySnapshot(
        of: host,
        as: .screen(traits: variant.traits),
        named: "\(name)-\(variant.rawValue)",
        snapshotDirectory: snapshotReferenceDirectory(for: filePath),
        fileID: fileID,
        file: filePath,
        testName: "screen",
        line: line,
        column: column
    )
    if let failure {
        Issue.record(
            Comment(rawValue: failure),
            sourceLocation: SourceLocation(
                fileID: String(describing: fileID),
                filePath: String(describing: filePath),
                line: Int(line),
                column: Int(column)
            )
        )
    }
}

/// `Mobile/iosApp/SnapshotReferences`, resolved from this file's location (`MoviesTests/Snapshots/…`).
private func snapshotReferenceDirectory(for filePath: StaticString) -> String {
    URL(filePath: String(describing: filePath))
        .deletingLastPathComponent()
        .deletingLastPathComponent()
        .deletingLastPathComponent()
        .appending(path: "SnapshotReferences", directoryHint: .isDirectory)
        .path()
}

extension Snapshotting where Value == UIViewController, Format == UIImage {
    /// Window-based rendering (so Liquid Glass and toolbars appear), settled for 0.6 s, then downscaled to 2x to keep
    /// reference images small.
    @MainActor
    static func screen(traits: UITraitCollection) -> Snapshotting {
        let base = Snapshotting.wait(
            for: 0.6,
            on: .image(
                drawHierarchyInKeyWindow: true,
                precision: 0.99,
                perceptualPrecision: 0.98,
                size: CGSize(width: 393, height: 852),
                traits: traits
            )
        )
        return Snapshotting(pathExtension: "png", diffing: base.diffing) { controller in
            base.snapshot(controller).map { $0.rescaled(to: 2) }
        }
    }
}

private extension UIImage {
    func rescaled(to targetScale: CGFloat) -> UIImage {
        guard scale != targetScale else { return self }
        let format = UIGraphicsImageRendererFormat()
        format.scale = targetScale
        // Opaque 8-bit sRGB: the default wide-colour, alpha format makes each reference image several times larger.
        format.opaque = true
        format.preferredRange = .standard
        return UIGraphicsImageRenderer(size: size, format: format).image { _ in
            draw(in: CGRect(origin: .zero, size: size))
        }
    }
}

/// Deterministic poster art for `preview://poster/<id>` URLs: a distinct gradient per movie.
enum SnapshotPosters {
    private static let palette: [(UIColor, UIColor)] = [
        (.systemTeal, .systemIndigo), (.systemOrange, .systemRed), (.systemMint, .systemBlue),
        (.systemYellow, .systemBrown), (.systemPink, .systemPurple), (.systemGreen, .systemTeal),
        (.systemCyan, .systemGray), (.systemRed, .systemOrange),
    ]

    static func image(for url: String) -> UIImage? {
        guard url.hasPrefix("preview://poster/"), let id = Int(url.split(separator: "/").last ?? "") else { return nil }
        let (top, bottom) = palette[(id - 1) % palette.count]
        let size = CGSize(width: 200, height: 300)
        return UIGraphicsImageRenderer(size: size).image { context in
            let colors = [top.cgColor, bottom.cgColor] as CFArray
            let gradient = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: [0, 1])
            if let gradient {
                context.cgContext.drawLinearGradient(
                    gradient,
                    start: .zero,
                    end: CGPoint(x: size.width, y: size.height),
                    options: []
                )
            }
        }
    }
}
