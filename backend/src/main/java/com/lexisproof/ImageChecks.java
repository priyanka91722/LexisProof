package com.lexisproof;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.*;

class ImageChecks {
  record Result(Map<String,String> metadata, byte[] ela, long phash, List<String> indicators) {}

  static Result run(byte[] data, String type) throws Exception {
    try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
      var readers = ImageIO.getImageReaders(in);
      if (!readers.hasNext()) throw new IllegalStateException("The image could not be read");
      var reader = readers.next(); reader.setInput(in);
      if ((long) reader.getWidth(0) * reader.getHeight(0) > 16_000_000L) throw new IllegalStateException("Images over 16 megapixels are not supported");
    }
    var metadata = new LinkedHashMap<String,String>(); var indicators = new ArrayList<String>();
    for (var dir : com.drew.imaging.ImageMetadataReader.readMetadata(new ByteArrayInputStream(data)).getDirectories())
      for (var tag : dir.getTags()) {
        var value = String.valueOf(tag.getDescription());
        metadata.put(dir.getName() + ": " + tag.getTagName(), value);
        if (tag.getTagName().contains("Software") && value.toLowerCase(Locale.ROOT).matches(".*(photoshop|gimp|lightroom|snapseed|canva).*"))
          indicators.add("Metadata names editing software: " + value);
      }
    var image = ImageIO.read(new ByteArrayInputStream(data));
    return new Result(metadata, type.equals("JPG") ? ela(image) : null, phash(image), indicators);
  }
  private static BufferedImage resize(BufferedImage src, int w, int h, int type) {
    var out = new BufferedImage(w, h, type); var g = out.createGraphics(); g.drawImage(src, 0, 0, w, h, null); g.dispose(); return out;
  }
  /** Error level analysis: recompress and show the amplified difference. A visual aid, not a verdict. */
  private static byte[] ela(BufferedImage source) throws IOException {
    var rgb = resize(source, source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
    var buffer = new ByteArrayOutputStream(); var writer = ImageIO.getImageWritersByFormatName("jpg").next();
    var param = writer.getDefaultWriteParam(); param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT); param.setCompressionQuality(0.9f);
    try (var out = ImageIO.createImageOutputStream(buffer)) { writer.setOutput(out); writer.write(null, new IIOImage(rgb, null, null), param); }
    finally { writer.dispose(); }
    var again = ImageIO.read(new ByteArrayInputStream(buffer.toByteArray()));
    for (int y = 0; y < rgb.getHeight(); y++)
      for (int x = 0; x < rgb.getWidth(); x++) {
        int a = rgb.getRGB(x,y), b = again.getRGB(x,y), diff = 0;
        for (int shift = 0; shift <= 16; shift += 8) diff |= Math.min(255, 15 * Math.abs((a>>shift & 255) - (b>>shift & 255))) << shift;
        rgb.setRGB(x, y, diff);
      }
    var png = new ByteArrayOutputStream(); ImageIO.write(rgb, "png", png); return png.toByteArray();
  }
  /** 64-bit DCT perceptual hash. */
  static long phash(BufferedImage source) {
    var small = resize(source, 32, 32, BufferedImage.TYPE_BYTE_GRAY).getRaster();
    var dct = new double[64];
    for (int u = 0; u < 8; u++) for (int v = 0; v < 8; v++)
      for (int x = 0; x < 32; x++) for (int y = 0; y < 32; y++)
        dct[u*8+v] += small.getSample(x,y,0) * Math.cos((2*x+1)*u*Math.PI/64) * Math.cos((2*y+1)*v*Math.PI/64);
    var sorted = dct.clone(); Arrays.sort(sorted); long hash = 0;
    for (int i = 0; i < 64; i++) if (dct[i] > sorted[32]) hash |= 1L << i;
    return hash;
  }
}
