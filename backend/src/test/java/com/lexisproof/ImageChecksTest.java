package com.lexisproof;

import static org.junit.jupiter.api.Assertions.*;

class ImageChecksTest {
  @org.junit.jupiter.api.Test void jpegGetsElaAndStableHash() throws Exception {
    var image = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_RGB);
    var out = new java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(image, "jpg", out);
    var a = ImageChecks.run(out.toByteArray(), "JPG");
    assertNotNull(a.ela()); assertTrue(a.indicators().isEmpty());
    assertEquals(a.phash(), ImageChecks.run(out.toByteArray(), "JPG").phash());
  }
}
