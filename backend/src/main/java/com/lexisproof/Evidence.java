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
@Entity @Table(name="evidence") class Evidence { @Id public UUID id = UUID.randomUUID(); public UUID caseId; public String filename; public String type; public long size;
  @Column(columnDefinition="bpchar") public String sha256; public String storageKey; public UUID uploadedBy; public Instant uploadedAt=Instant.now(); public boolean witnessStatement; }
interface EvidenceRepo extends JpaRepository<Evidence,UUID> { List<Evidence> findByCaseIdOrderByUploadedAt(UUID caseId); }

interface Storage { void put(String key, byte[] data); byte[] get(String key); }

@Component @org.springframework.context.annotation.Profile("!test")
class S3Storage implements Storage {
  private final software.amazon.awssdk.services.s3.S3Client s3; private final String bucket;
  S3Storage(org.springframework.core.env.Environment env) {
    bucket = env.getRequiredProperty("app.s3.bucket");
    s3 = software.amazon.awssdk.services.s3.S3Client.builder()
      .endpointOverride(java.net.URI.create(env.getRequiredProperty("app.s3.endpoint")))
      .region(software.amazon.awssdk.regions.Region.of(env.getRequiredProperty("app.s3.region")))
      .credentialsProvider(software.amazon.awssdk.auth.credentials.StaticCredentialsProvider.create(
        software.amazon.awssdk.auth.credentials.AwsBasicCredentials.create(env.getRequiredProperty("app.s3.key"), env.getRequiredProperty("app.s3.secret"))))
      .forcePathStyle(true).build();
  }
  public void put(String key, byte[] d) { s3.putObject(b -> b.bucket(bucket).key(key), software.amazon.awssdk.core.sync.RequestBody.fromBytes(d)); }
  public byte[] get(String key) { return s3.getObjectAsBytes(b -> b.bucket(bucket).key(key)).asByteArray(); }
}

class FileTypes {
  /** Checks the content, not just the extension. Returns the type, or null if rejected. */
  static String detect(String name, byte[] d) {
    var ext = name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
    boolean ok = switch (ext) {
      case "pdf" -> at(d,0,"%PDF-");
      case "png" -> at(d,0,"\u0089PNG");
      case "jpg","jpeg" -> at(d,0,"\u00ff\u00d8\u00ff");
      case "wav" -> at(d,0,"RIFF") && at(d,8,"WAVE");
      case "mp3" -> at(d,0,"ID3") || (d.length>1 && (d[0]&0xff)==0xff && (d[1]&0xe0)==0xe0);
      case "docx" -> at(d,0,"PK") && new String(d, java.nio.charset.StandardCharsets.ISO_8859_1).contains("word/document.xml");
      case "txt" -> isText(d);
      default -> false;
    };
    return ok ? ext.toUpperCase(Locale.ROOT).replace("JPEG","JPG") : null;
  }
  private static boolean at(byte[] d, int off, String magic) {
    var m = magic.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
    return d.length>=off+m.length && Arrays.equals(d,off,off+m.length,m,0,m.length);
  }
  private static boolean isText(byte[] d) {
    for (byte b : d) if (b==0) return false;
    try { java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(d)); return d.length>0; }
    catch (java.nio.charset.CharacterCodingException e) { return false; }
  }
}

@RestController @RequestMapping("/api")
class EvidenceController {
  private final EvidenceRepo repo; private final Storage storage; private final Access access; private final Audit audit; private final Jobs jobs;
  EvidenceController(EvidenceRepo r, Storage s, Access a, Audit au, Jobs jb) { repo=r; storage=s; access=a; audit=au; jobs=jb; }

  @GetMapping("/cases/{id}/evidence") List<Evidence> list(@PathVariable UUID id, @AuthenticationPrincipal Jwt j) { access.check(id,j,false); return repo.findByCaseIdOrderByUploadedAt(id); }

  @PostMapping("/cases/{id}/evidence") @Transactional
  Evidence upload(@PathVariable UUID id, @RequestParam("file") org.springframework.web.multipart.MultipartFile file, @AuthenticationPrincipal Jwt j) throws java.io.IOException {
    if ("ARCHIVED".equals(access.check(id,j,true).status)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Case is archived");
    var name = Objects.requireNonNullElse(file.getOriginalFilename(), "");
    var data = file.getBytes(); var type = FileTypes.detect(name, data);
    if (type==null) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported file, or content does not match the extension");
    var e = new Evidence(); e.caseId=id; e.filename=name; e.type=type; e.size=data.length; e.sha256=Audit.sha256(data);
    e.storageKey=id+"/"+e.id; e.uploadedBy=Access.uid(j);
    storage.put(e.storageKey, data); repo.save(e); audit.log(id, e.uploadedBy, "EVIDENCE_UPLOADED", name+" "+e.sha256);
    repo.flush();
    if (Set.of("JPG","PNG").contains(type)) jobs.enqueue(id, e.id, "IMAGE");
    jobs.enqueue(id, e.id, Set.of("MP3","WAV").contains(type) ? "TRANSCRIBE" : "EXTRACT");
    return e;
  }
  @PatchMapping("/evidence/{id}") @Transactional
  Evidence mark(@PathVariable UUID id, @RequestBody Map<String,Boolean> body, @AuthenticationPrincipal Jwt j) {
    var e = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    access.check(e.caseId,j,true);
    e.witnessStatement = Boolean.TRUE.equals(body.get("witnessStatement"));
    audit.log(e.caseId, Access.uid(j), "STATEMENT_FLAG", e.filename+" "+e.witnessStatement);
    return repo.save(e);
  }
  @PostMapping("/evidence/{id}/verify") Map<String,Object> verify(@PathVariable UUID id, @AuthenticationPrincipal Jwt j) {
    var e = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    access.check(e.caseId,j,false);
    boolean match = Audit.sha256(storage.get(e.storageKey)).equals(e.sha256);
    audit.log(e.caseId, Access.uid(j), "HASH_VERIFIED", e.filename+" match="+match);
    return Map.of("match", match, "sha256", e.sha256);
  }

  @GetMapping("/evidence/{id}/file")
  org.springframework.http.ResponseEntity<byte[]> file(@PathVariable UUID id, @AuthenticationPrincipal Jwt j) {
    var e = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    access.check(e.caseId,j,false);
    return org.springframework.http.ResponseEntity.ok()
      .contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
      .header("Content-Disposition", org.springframework.http.ContentDisposition.attachment().filename(e.filename, java.nio.charset.StandardCharsets.UTF_8).build().toString())
      .body(storage.get(e.storageKey));
  }
}
