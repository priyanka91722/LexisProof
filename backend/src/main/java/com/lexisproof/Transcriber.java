package com.lexisproof;

import java.util.*;

interface Transcriber {
  record Part(long startMs, long endMs, String text) {}
  List<Part> transcribe(String filename, byte[] audio);
}

@org.springframework.stereotype.Component @org.springframework.context.annotation.Profile("!test")
class GroqTranscriber implements Transcriber {
  private final String key;
  GroqTranscriber(@org.springframework.beans.factory.annotation.Value("${app.groq-key}") String key) { this.key = key; }
  public List<Part> transcribe(String filename, byte[] audio) {
    var body = new org.springframework.util.LinkedMultiValueMap<String,Object>();
    body.add("file", new org.springframework.core.io.ByteArrayResource(audio) { @Override public String getFilename() { return filename; } });
    body.add("model", "whisper-large-v3"); body.add("response_format", "verbose_json");
    var reply = org.springframework.web.client.RestClient.create().post().uri("https://api.groq.com/openai/v1/audio/transcriptions")
      .header("Authorization", "Bearer " + key).contentType(org.springframework.http.MediaType.MULTIPART_FORM_DATA)
      .body(body).retrieve().body(com.fasterxml.jackson.databind.JsonNode.class);
    var parts = new ArrayList<Part>();
    for (var s : reply.path("segments"))
      parts.add(new Part(Math.round(s.path("start").asDouble()*1000), Math.round(s.path("end").asDouble()*1000), s.path("text").asText()));
    return parts;
  }
}
