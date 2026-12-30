package com.lexisproof;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.*;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

@Component
class Extractor {
  record Page(Integer number, String text) {}
  private static final int OCR_LIMIT = 10;

  List<Page> extract(String type, byte[] data) throws Exception {
    return switch (type) {
      case "TXT" -> List.of(new Page(null, new String(data, StandardCharsets.UTF_8)));
      case "DOCX" -> List.of(new Page(null, new org.apache.tika.Tika().parseToString(new java.io.ByteArrayInputStream(data), new org.apache.tika.metadata.Metadata(), -1)));
      case "JPG", "PNG" -> {
        var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
        if (image == null) throw new IllegalStateException("The image could not be read");
        yield List.of(new Page(1, ocr(image)));
      }
      case "PDF" -> pdf(data);
      default -> throw new IllegalStateException("No text extraction for " + type);
    };
  }
  private List<Page> pdf(byte[] data) throws Exception {
    try (var doc = Loader.loadPDF(data)) {
      var pages = new ArrayList<Page>(); var stripper = new PDFTextStripper(); int scanned = 0;
      for (int i = 0; i < doc.getNumberOfPages(); i++) {
        stripper.setStartPage(i+1); stripper.setEndPage(i+1);
        var text = stripper.getText(doc);
        if (text.strip().length() < 20) {
          if (++scanned > OCR_LIMIT) throw new IllegalStateException("More than " + OCR_LIMIT + " scanned pages. Split the file and upload again.");
          text = ocr(new PDFRenderer(doc).renderImageWithDPI(i, 200, ImageType.GRAY));
        }
        pages.add(new Page(i+1, text));
      }
      return pages;
    }
  }
  private String ocr(BufferedImage image) throws Exception {
    var t = new net.sourceforge.tess4j.Tesseract();
    t.setDatapath(System.getenv().getOrDefault("TESSDATA_PREFIX", "/usr/share/tesseract-ocr/5/tessdata"));
    return t.doOCR(image);
  }
}
