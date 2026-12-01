// Usage: swift Scripts/render-app-icon.swift Mobile/iosApp/Movies/Resources/Assets.xcassets/AppIcon.appiconset
//
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

// Renders the app icon from Documentation/Design/project/AppIcon.dc.html (168 pt artboard) at 1024 px.
struct Fill { let colors: [UInt32]; let alphas: [CGFloat]; let angle: CGFloat? }
func solid(_ c: UInt32, _ a: CGFloat = 1) -> Fill { Fill(colors: [c], alphas: [a], angle: nil) }
func gradient(_ angle: CGFloat, _ a: UInt32, _ b: UInt32) -> Fill { Fill(colors: [a, b], alphas: [1, 1], angle: angle) }
struct Variant { let name: String; let background: Fill; let p1: Fill; let p2: Fill; let p3: Fill; let star: UInt32; let shadow: CGFloat }

let variants = [
    Variant(name: "AppIcon-Light", background: gradient(160, 0x2B1607, 0x100803), p1: solid(0x6B3A12), p2: solid(0x8E4E17),
            p3: gradient(170, 0xFFC861, 0xF08A12), star: 0x2B1607, shadow: 0.45),
    Variant(name: "AppIcon-Dark", background: solid(0x000000), p1: solid(0x3A2412), p2: solid(0x4D2E14),
            p3: gradient(170, 0xFFC861, 0xF08A12), star: 0x000000, shadow: 0.6),
    Variant(name: "AppIcon-Tinted", background: gradient(160, 0x2C2C2E, 0x121214), p1: solid(0xFFFFFF, 0.22), p2: solid(0xFFFFFF, 0.34),
            p3: solid(0xE8E8ED), star: 0x1C1C1E, shadow: 0.45),
]

let size = 1024
let scale = CGFloat(size) / 168
let space = CGColorSpace(name: CGColorSpace.sRGB)!

func color(_ hex: UInt32, _ alpha: CGFloat = 1) -> CGColor {
    CGColor(colorSpace: space, components: [CGFloat((hex >> 16) & 0xFF) / 255, CGFloat((hex >> 8) & 0xFF) / 255, CGFloat(hex & 0xFF) / 255, alpha])!
}

/// Fills `rect` (already in the current transform) honouring CSS linear-gradient angles.
func paint(_ fill: Fill, in rect: CGRect, path: CGPath, context: CGContext) {
    context.saveGState()
    context.addPath(path)
    context.clip()
    if let angle = fill.angle {
        let radians = angle * .pi / 180
        let direction = CGVector(dx: sin(radians), dy: -cos(radians)) // CSS: 0deg points up, 180deg down; y grows downward here
        let half = (abs(rect.width * direction.dx) + abs(rect.height * direction.dy)) / 2
        let center = CGPoint(x: rect.midX, y: rect.midY)
        let start = CGPoint(x: center.x - direction.dx * half, y: center.y - direction.dy * half)
        let end = CGPoint(x: center.x + direction.dx * half, y: center.y + direction.dy * half)
        let colors = fill.colors.enumerated().map { color($1, fill.alphas[$0]) } as CFArray
        let gradient = CGGradient(colorsSpace: space, colors: colors, locations: [0, 1])!
        context.drawLinearGradient(gradient, start: start, end: end, options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
    } else {
        context.setFillColor(color(fill.colors[0], fill.alphas[0]))
        context.fill(rect)
    }
    context.restoreGState()
}

func starPath() -> CGPath {
    // SVG: M12 2.8l2.7 5.9 6.4.7-4.8 4.3 1.4 6.3L12 16.8 6.3 20l1.4-6.3L2.9 9.4l6.4-.7z (24-unit viewBox)
    let path = CGMutablePath()
    var p = CGPoint(x: 12, y: 2.8)
    path.move(to: p)
    for (dx, dy) in [(2.7, 5.9), (6.4, 0.7), (-4.8, 4.3), (1.4, 6.3)] as [(CGFloat, CGFloat)] {
        p = CGPoint(x: p.x + dx, y: p.y + dy); path.addLine(to: p)
    }
    p = CGPoint(x: 12, y: 16.8); path.addLine(to: p)
    p = CGPoint(x: 6.3, y: 20); path.addLine(to: p)
    for (dx, dy) in [(1.4, -6.3)] as [(CGFloat, CGFloat)] { p = CGPoint(x: p.x + dx, y: p.y + dy); path.addLine(to: p) }
    p = CGPoint(x: 2.9, y: 9.4); path.addLine(to: p)
    p = CGPoint(x: p.x + 6.4, y: p.y - 0.7); path.addLine(to: p)
    path.closeSubpath()
    return path
}

func render(_ variant: Variant, to url: URL) {
    let context = CGContext(data: nil, width: size, height: size, bitsPerComponent: 8, bytesPerRow: 0, space: space,
                            bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)!
    // Flip to a top-left origin and work in artboard points.
    context.translateBy(x: 0, y: CGFloat(size))
    context.scaleBy(x: scale, y: -scale)

    let canvas = CGRect(x: 0, y: 0, width: 168, height: 168)
    paint(variant.background, in: canvas, path: CGPath(rect: canvas, transform: nil), context: context)

    let poster = CGRect(x: 84 - 31, y: 84 - 50, width: 62, height: 93)
    func drawPoster(_ fill: Fill, dx: CGFloat, dy: CGFloat, degrees: CGFloat, shadow: Bool) {
        context.saveGState()
        context.translateBy(x: poster.midX + dx, y: poster.midY + dy)
        context.rotate(by: degrees * .pi / 180)
        let local = CGRect(x: -poster.width / 2, y: -poster.height / 2, width: poster.width, height: poster.height)
        let path = CGPath(roundedRect: local, cornerWidth: 9, cornerHeight: 9, transform: nil)
        if shadow {
            context.saveGState()
            context.setShadow(offset: CGSize(width: 0, height: 8 * scale), blur: 18 * scale, color: color(0, variant.shadow))
            context.addPath(path); context.setFillColor(color(0)); context.fillPath()
            context.restoreGState()
        }
        paint(fill, in: local, path: path, context: context)
        context.restoreGState()
    }
    drawPoster(variant.p1, dx: -30, dy: 0, degrees: -14, shadow: false)
    drawPoster(variant.p2, dx: 30, dy: 0, degrees: 14, shadow: false)
    drawPoster(variant.p3, dx: 0, dy: -4, degrees: 0, shadow: true)

    context.saveGState()
    context.translateBy(x: 84 - 15, y: 84 - 21)
    context.scaleBy(x: 30 / 24, y: 30 / 24)
    context.addPath(starPath())
    context.setFillColor(color(variant.star))
    context.fillPath()
    context.restoreGState()

    let image = context.makeImage()!
    let destination = CGImageDestinationCreateWithURL(url as CFURL, UTType.png.identifier as CFString, 1, nil)!
    CGImageDestinationAddImage(destination, image, nil)
    CGImageDestinationFinalize(destination)
}

let output = URL(fileURLWithPath: CommandLine.arguments[1])
for variant in variants {
    render(variant, to: output.appending(path: "\(variant.name).png"))
}
