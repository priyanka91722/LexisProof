package com.lexisproof;

import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
class MediaController {
  private final JdbcTemplate db; private final EvidenceRepo evidence; private final Storage storage; private final Access access; private final Jobs jobs; private final Audit audit;
  MediaController(JdbcTemplate d, EvidenceRepo e, Storage s, Access a, Jobs j, Audit au) { db=d; evidence=e; storage=s; access=a; jobs=j; audit=au; }

  private Evidence allowed(UUID id, Jwt jwt, boolean write) {
    var e = evidence.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    access.check(e.caseId, jwt, write); return e;
  }
  @GetMapping("/evidence/{id}/segments") List<Map<String,Object>> segments(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
    allowed(id, jwt, false);
    return db.queryForList("select id,page,start_ms,end_ms,original_text,edited_text from segments where evidence_id=? order by position", id);
  }
  @PatchMapping("/segments/{id}") @Transactional
  void edit(@PathVariable UUID id, @RequestBody Map<String,String> body, @AuthenticationPrincipal Jwt jwt) {
    var found = db.queryForList("select evidence_id from segments where id=? and start_ms is not null", id);
    var text = body.getOrDefault("text", "").strip();
    if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var e = allowed((UUID) found.get(0).get("evidence_id"), jwt, true);
    if (text.isEmpty() || text.length() > 6000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    db.update("update segments set edited_text=? where id=?", text, id); // original_text is never changed
    db.update("delete from facts where segment_id=?", id);
    db.update("delete from contradictions where segment_a=? or segment_b=?", id, id);
    audit.log(e.caseId, Access.uid(jwt), "TRANSCRIPT_EDITED", e.filename + " segment " + id);
    jobs.enqueue(e.caseId, e.id, "FACTS");
  }
  @GetMapping("/evidence/{id}/image-check") Map<String,Object> check(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
    var e = allowed(id, jwt, false);
    var rows = db.queryForList("select * from image_checks where evidence_id=?", id);
    if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var row = rows.get(0); long hash = (Long) row.get("phash");
    var indicators = new ArrayList<Object>();
    try { indicators.addAll(new com.fasterxml.jackson.databind.ObjectMapper().readValue((String) row.get("indicators_json"), List.class)); }
    catch (com.fasterxml.jackson.core.JsonProcessingException x) { throw new IllegalStateException(x); }
    for (var other : db.queryForList("select e.filename,c.phash from image_checks c join evidence e on e.id=c.evidence_id where e.case_id=? and e.id<>?", e.caseId, id))
      if (Long.bitCount(hash ^ (Long) other.get("phash")) <= 10) indicators.add("Looks like a near-duplicate of " + other.get("filename"));
    return Map.of("result", indicators.isEmpty() ? "none found" : "indicators found", "indicators", indicators,
      "metadata", row.get("metadata_json"), "hasEla", row.get("ela_key") != null,
      "limitations", "These checks can miss edits and can flag harmless changes. Metadata is easy to remove or forge. Error level analysis is only a visual aid for JPEGs. No result shows an image is authentic or fake.");
  }
  @GetMapping(value="/evidence/{id}/ela", produces=MediaType.IMAGE_PNG_VALUE) byte[] ela(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
    allowed(id, jwt, false);
    var keys = db.queryForList("select ela_key from image_checks where evidence_id=? and ela_key is not null", String.class, id);
    if (keys.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return storage.get(keys.get(0));
  }
}
