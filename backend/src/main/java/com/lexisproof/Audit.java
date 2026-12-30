package com.lexisproof;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@Service
class Audit {
  private final org.springframework.jdbc.core.JdbcTemplate db;
  Audit(org.springframework.jdbc.core.JdbcTemplate db) { this.db=db; }
  @Transactional void log(UUID caseId, UUID userId, String action, String detail) {
    db.execute("select pg_advisory_xact_lock(42)"); // one writer at a time keeps the chain linear
    var prev = db.query("select hash from audit_log order by id desc limit 1", (r,i) -> r.getString(1)).stream().findFirst().orElse("");
    var at = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    var hash = sha256((prev+"|"+caseId+"|"+userId+"|"+action+"|"+detail+"|"+at).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    db.update("insert into audit_log(case_id,user_id,action,detail,at,prev_hash,hash) values (?,?,?,?,?,?,?)",
      caseId, userId, action, detail, java.sql.Timestamp.from(at), prev, hash);
  }
  static String sha256(byte[] data) {
    try { return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data)); }
    catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
}
