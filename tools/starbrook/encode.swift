// Swift on macOS. Feed consecutive, unadorned PNG frames from Godot to AVFoundation.
import Foundation
import AVFoundation
import CoreGraphics
import ImageIO

enum MovieError: Error { case invalid(String) }

func load(_ url: URL) throws -> CGImage {
    guard let src = CGImageSourceCreateWithURL(url as CFURL,nil),
          let png = CGImageSourceCreateImageAtIndex(src,0,nil) else { throw MovieError.invalid(url.path) }
    return png
}
let arguments = CommandLine.arguments
guard arguments.count >= 4 else { fatalError("encode <png directory> <new.mp4> <fps> [bitrate]") }
let dir = URL(fileURLWithPath:arguments[1],isDirectory:true)
let dest = URL(fileURLWithPath:arguments[2])
let fps = Int32(arguments[3])!
let bps = arguments.count>4 ? Int(arguments[4])! : 11600000
let frames = try FileManager.default.contentsOfDirectory(at:dir,includingPropertiesForKeys:nil)
    .filter { $0.lastPathComponent.hasPrefix("frame") && $0.pathExtension=="png" }
    .sorted { $0.lastPathComponent < $1.lastPathComponent }
guard frames.count>0, !FileManager.default.fileExists(atPath:dest.path) else { throw MovieError.invalid("Input/output") }
let first = try load(frames[0])
let w = first.width, h = first.height
let writer = try AVAssetWriter(outputURL:dest,fileType:.mp4)
writer.shouldOptimizeForNetworkUse=true
let input = AVAssetWriterInput(mediaType:.video,outputSettings:[
 AVVideoCodecKey:AVVideoCodecType.h264, AVVideoWidthKey:w, AVVideoHeightKey:h,
 AVVideoCompressionPropertiesKey:[AVVideoAverageBitRateKey:bps,
   AVVideoExpectedSourceFrameRateKey:Int(fps), AVVideoMaxKeyFrameIntervalKey:Int(fps),
   AVVideoAllowFrameReorderingKey:false, AVVideoProfileLevelKey:AVVideoProfileLevelH264HighAutoLevel],
 AVVideoColorPropertiesKey:[AVVideoColorPrimariesKey:AVVideoColorPrimaries_ITU_R_709_2,AVVideoTransferFunctionKey:AVVideoTransferFunction_ITU_R_709_2,AVVideoYCbCrMatrixKey:AVVideoYCbCrMatrix_ITU_R_709_2]
])
input.expectsMediaDataInRealTime=false
let adaptor=AVAssetWriterInputPixelBufferAdaptor(assetWriterInput:input,sourcePixelBufferAttributes:[
 kCVPixelBufferPixelFormatTypeKey as String:kCVPixelFormatType_32BGRA,
 kCVPixelBufferWidthKey as String:w,kCVPixelBufferHeightKey as String:h,
 kCVPixelBufferCGImageCompatibilityKey as String:true,kCVPixelBufferCGBitmapContextCompatibilityKey as String:true,
 kCVPixelBufferIOSurfacePropertiesKey as String:[:] as [String:Any]])
writer.add(input)
guard writer.startWriting() else { throw writer.error ?? MovieError.invalid("writer start") }
writer.startSession(atSourceTime:.zero)
let cs=CGColorSpace(name:CGColorSpace.sRGB)!
for (i,url) in frames.enumerated() {
    try autoreleasepool {
        let image=try load(url)
        guard image.width==w,image.height==h else {throw MovieError.invalid("Dimensions: "+url.path)}
        let deadline=Date().addingTimeInterval(12)
        while !input.isReadyForMoreMediaData {
            guard writer.status == .writing && Date()<deadline else { throw writer.error ?? MovieError.invalid("video queue") }
            Thread.sleep(forTimeInterval:0.002)
        }
        var buffer:CVPixelBuffer?
        guard let pool=adaptor.pixelBufferPool,
              CVPixelBufferPoolCreatePixelBuffer(nil,pool,&buffer)==kCVReturnSuccess,
              let px=buffer else {throw MovieError.invalid("buffer")}
        CVPixelBufferLockBaseAddress(px,[])
        let ctx=CGContext(data:CVPixelBufferGetBaseAddress(px),width:w,height:h,bitsPerComponent:8,bytesPerRow:CVPixelBufferGetBytesPerRow(px),space:cs,bitmapInfo:CGBitmapInfo.byteOrder32Little.rawValue|CGImageAlphaInfo.premultipliedFirst.rawValue)!
        ctx.draw(image,in:CGRect(x:0,y:0,width:w,height:h))
        CVPixelBufferUnlockBaseAddress(px,[])
        guard adaptor.append(px,withPresentationTime:CMTime(value:Int64(i),timescale:fps)) else {throw writer.error ?? MovieError.invalid("frame \(i)")}
    }
}
input.markAsFinished()
writer.endSession(atSourceTime:CMTime(value:Int64(frames.count),timescale:fps))
let wait=DispatchSemaphore(value:0)
writer.finishWriting { wait.signal() }
wait.wait()
guard writer.status == .completed else { throw writer.error ?? MovieError.invalid("end") }
print("Encoded",dest.lastPathComponent,frames.count,"frames",fps,"fps",w,"x",h)
