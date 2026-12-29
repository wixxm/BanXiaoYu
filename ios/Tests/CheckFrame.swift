import Foundation
import CoreGraphics
import ImageIO

// Check the actual simulator frame, independent of app process liveness.
// The 16 Pro screen is 402 x 874 points. Normalize any screenshot scale.
let args = CommandLine.arguments
let width = 402, height = 874
guard args.count == 4, let tab = Int(args[2]), (0..<5).contains(tab),
      let source = CGImageSourceCreateWithURL(URL(fileURLWithPath: args[1]) as CFURL, nil),
      let image = CGImageSourceCreateImageAtIndex(source, 0, nil),
      let space = CGColorSpace(name: CGColorSpace.sRGB),
      let context = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8,
                              bytesPerRow: width * 4, space: space,
                              bitmapInfo: CGBitmapInfo.byteOrder32Big.rawValue | CGImageAlphaInfo.premultipliedLast.rawValue),
      let data = context.data else { exit(2) }
context.draw(image, in: CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height)))
context.flush()
let pixels = data.assumingMemoryBound(to: UInt8.self)
var accent = 0, dark = 0, bright = 0
let left = 20 + tab * 72
for y in 65..<842 {
    for x in 10..<392 {
        let p = (y * width + x) * 4
        let r = Int(pixels[p]), g = Int(pixels[p + 1]), b = Int(pixels[p + 2])
        if y >= 793 && x >= left && x < left + 72 && g - r > 45 && b - r > 45 && abs(b - g) < 40 {
            accent += 1
        }
        if y < 670 {
            if r < 90 && g < 110 && b < 140 { dark += 1 }
            if min(r, min(g, b)) > 195 { bright += 1 }
        }
    }
}
print("Tab \(tab): accent \(accent), dark \(dark), bright \(bright)")
let correctTheme = args[3] == "YES" ? dark > 100000 : bright > 85000
let ready = accent > 75 && dark > 750 && bright > 1000 && correctTheme
exit(ready ? 0 : 1)
