package com.lexisproof;

import java.io.*;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/cases/{id}")
class ReportController {
  private final JdbcTemplate db; private final Access access; private final Audit audit;
  ReportController(JdbcTemplate d, Access a, Audit au) { db=d; access=a; audit=au; }

  /** This case's custody log, plus a recheck of the whole hash chain. */
  @GetMapping("/audit") Map<String,Object> log(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
    access.check(id,jwt,false);
    var previous = new String[]{""}; var intact = new boolean[]{true}; var entries = new ArrayList<Map<String,Object>>();
    db.query("select a.*, u.email from audit_log a left join users u on u.id=a.user_id order by a.id", (org.springframework.jdbc.core.RowCallbackHandler) r -> {
      var at = r.getTimestamp("at").toInstant(); var caseId = r.getObject("case_id", UUID.class);
      var expected = Audit.sha256((previous[0]+"|"+caseId+"|"+r.getObject("user_id", UUID.class)+"|"+r.getString("action")+"|"+r.getString("detail")+"|"+at).getBytes(java.nio.charset.StandardCharsets.UTF_8));
      if (!previous[0].equals(r.getString("prev_hash")) || !expected.equals(r.getString("hash"))) intact[0] = false;
      previous[0] = r.getString("hash");
      if (id.equals(caseId)) entries.add(Map.of("at", at.toString(), "action", r.getString("action"), "detail", Objects.toString(r.getString("detail"), ""), "by", Objects.toString(r.getString("email"), "unknown"), "hash", r.getString("hash")));
    });
    Collections.reverse(entries);
    return Map.of("intact", intact[0], "entries", entries);
  }

  @GetMapping("/search") List<Map<String,Object>> search(@PathVariable UUID id, @RequestParam String q, @AuthenticationPrincipal Jwt jwt) {
    access.check(id,jwt,false);
    return db.queryForList("""
      select s.id,e.filename,s.page,s.start_ms,ts_headline('english',coalesce(s.edited_text,s.original_text),websearch_to_tsquery('english',?),'StartSel=«,StopSel=»,MaxFragments=2') as snippet
      from segments s join evidence e on e.id=s.evidence_id
      where e.case_id=? and to_tsvector('english',coalesce(s.edited_text,s.original_text)) @@ websearch_to_tsquery('english',?) limit 50""", q, id, q);
  }

  @GetMapping("/report") ResponseEntity<byte[]> report(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) throws IOException {
    var c = access.check(id,jwt,false);
    try (var pdf = new Writer()) {
      pdf.line("LexisProof case report: " + c.title);
      pdf.line("Generated " + java.time.Instant.now() + " (UTC)");
      pdf.line("Disclaimer: machine-assisted findings for human review. This report does not decide guilt, authenticity or admissibility. Text recognition, transcription and AI extraction can be wrong or incomplete. Check every citation against the original file.");
      pdf.section("Evidence", "select filename||' ['||type||'] SHA-256 '||sha256 from evidence where case_id=? order by uploaded_at", id);
      pdf.section("Contradictions (dismissed ones left out)", """
        select '['||c.status||', model confidence '||round((c.confidence*100)::numeric)||'%] '||c.reason||' | "'||c.quote_a||'" ('||ea.filename||coalesce(', page '||sa.page,'')||') | "'||c.quote_b||'" ('||eb.filename||coalesce(', page '||sb.page,'')||')'
        from contradictions c join segments sa on sa.id=c.segment_a join evidence ea on ea.id=sa.evidence_id join segments sb on sb.id=c.segment_b join evidence eb on eb.id=sb.evidence_id
        where c.case_id=? and c.status<>'DISMISSED'""", id);
      pdf.section("Timeline and facts", """
        select coalesce(f.event_date::text,'Date unknown')||case when f.date_precision='APPROXIMATE' then ' (approximate)' else '' end||' - '||f.kind||': '||f.value||' | "'||f.quote||'" ('||e.filename||coalesce(', page '||s.page,'')||coalesce(', at '||(s.start_ms/1000)||' s','')||')'
        from facts f join segments s on s.id=f.segment_id join evidence e on e.id=s.evidence_id where f.case_id=? order by f.event_date nulls last,e.uploaded_at,s.position,f.char_start""", id);
      pdf.section("Image indicators (not a finding of authenticity)", "select e.filename||': '||c.indicators_json from image_checks c join evidence e on e.id=c.evidence_id where e.case_id=?", id);
      pdf.line("Near-duplicate comparisons are shown in the application only.");
      var bytes = pdf.finish();
      audit.log(id, Access.uid(jwt), "REPORT_EXPORTED", Audit.sha256(bytes));
      return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).header("Content-Disposition", "attachment; filename=\"case-report.pdf\"").body(bytes);
    }
  }

  /** Minimal wrapping text writer. The built-in font covers Latin text only. */
  private class Writer implements AutoCloseable {
    private final PDDocument doc = new PDDocument(); private final PDFont font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private PDPageContentStream page; private float y;

    void section(String title, String sql, UUID id) throws IOException {
      line(" "); line(title.toUpperCase(Locale.ROOT));
      var rows = db.queryForList(sql, String.class, id);
      if (rows.isEmpty()) line("None recorded.");
      for (var row : rows) line(row);
    }
    void line(String text) throws IOException {
      var current = new StringBuilder();
      for (int cp : text.replaceAll("\\s+", " ").codePoints().toArray()) {
        var ch = new String(Character.toChars(cp));
        try { font.encode(ch); } catch (IllegalArgumentException x) { ch = "?"; }
        current.append(ch);
        if (font.getStringWidth(current.toString()) / 100 > 495) {
          int cut = current.lastIndexOf(" "); if (cut <= 0) cut = current.length();
          write(current.substring(0, cut)); current.delete(0, cut);
        }
      }
      write(current.toString());
    }
    private void write(String s) throws IOException {
      if (page == null || y < 60) {
        if (page != null) page.close();
        var p = new PDPage(org.apache.pdfbox.pdmodel.common.PDRectangle.A4); doc.addPage(p); page = new PDPageContentStream(doc, p); y = 790;
      }
      page.beginText(); page.setFont(font, 10); page.newLineAtOffset(50, y); page.showText(s.strip()); page.endText(); y -= 15;
    }
    byte[] finish() throws IOException { page.close(); page = null; var out = new ByteArrayOutputStream(); doc.save(out); return out.toByteArray(); }
    public void close() throws IOException { if (page != null) page.close(); doc.close(); }
  }
}
