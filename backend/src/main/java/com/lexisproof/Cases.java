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
@Entity @Table(name="cases") class Case { @Id public UUID id = UUID.randomUUID(); public UUID ownerId; public String title; public String description; public String status="ACTIVE"; public Instant createdAt=Instant.now(); }
@Entity @Table(name="case_members") class Member { @Id UUID id = UUID.randomUUID(); UUID caseId; UUID userId; }
interface CaseRepo extends JpaRepository<Case,UUID> {
  @org.springframework.data.jpa.repository.Query("select c from Case c where c.ownerId=?1 or c.id in (select m.caseId from Member m where m.userId=?1) order by c.createdAt desc")
  List<Case> visibleTo(UUID user);
}
interface Members extends JpaRepository<Member,UUID> { boolean existsByCaseIdAndUserId(UUID c, UUID u); void deleteByCaseIdAndUserId(UUID c, UUID u); }

@Component
class Access {
  private final CaseRepo cases; private final Members members;
  Access(CaseRepo c, Members m) { cases=c; members=m; }
  static UUID uid(Jwt j) { return UUID.fromString(j.getSubject()); }
  /** Outsiders get 404 so case ids are not revealed. Writing needs the owning lawyer. */
  Case check(UUID caseId, Jwt j, boolean write) {
    var c = cases.findById(caseId).orElse(null); var u = uid(j);
    if (c==null || !(c.ownerId.equals(u) || members.existsByCaseIdAndUserId(caseId,u))) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Case not found");
    if (write && !(c.ownerId.equals(u) && "LAWYER".equals(j.getClaimAsString("role")))) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Read-only access");
    return c;
  }
}

@RestController @RequestMapping("/api/cases")
class CaseController {
  record CaseForm(@jakarta.validation.constraints.NotBlank String title, String description) {}
  private final CaseRepo cases; private final Members members; private final Users users; private final Access access; private final Audit audit;
  CaseController(CaseRepo c, Members m, Users u, Access a, Audit au) { cases=c; members=m; users=u; access=a; audit=au; }

  @GetMapping List<Case> list(@AuthenticationPrincipal Jwt j) { return cases.visibleTo(Access.uid(j)); }
  @GetMapping("/{id}") Case get(@PathVariable UUID id, @AuthenticationPrincipal Jwt j) { return access.check(id,j,false); }
  @PostMapping @Transactional Case create(@jakarta.validation.Valid @RequestBody CaseForm f, @AuthenticationPrincipal Jwt j) {
    if (!"LAWYER".equals(j.getClaimAsString("role"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only lawyers create cases");
    var c = new Case(); c.ownerId=Access.uid(j); c.title=f.title(); c.description=f.description();
    cases.save(c); audit.log(c.id, c.ownerId, "CASE_CREATED", c.title); return c;
  }
  @PatchMapping("/{id}") @Transactional Case edit(@PathVariable UUID id, @jakarta.validation.Valid @RequestBody CaseForm f, @AuthenticationPrincipal Jwt j) {
    var c = access.check(id,j,true); c.title=f.title(); c.description=f.description();
    audit.log(id, c.ownerId, "CASE_EDITED", c.title); return cases.save(c);
  }
  @PostMapping("/{id}/archive") @Transactional Case archive(@PathVariable UUID id, @AuthenticationPrincipal Jwt j) {
    var c = access.check(id,j,true); c.status="ARCHIVED"; audit.log(id, c.ownerId, "CASE_ARCHIVED", null); return cases.save(c);
  }
  @DeleteMapping("/{id}/members") @Transactional void unshare(@PathVariable UUID id, @RequestParam String email, @AuthenticationPrincipal Jwt j) {
    var c = access.check(id,j,true);
    users.findByEmail(email.toLowerCase(Locale.ROOT)).ifPresent(u -> { members.deleteByCaseIdAndUserId(id,u.id); audit.log(id, c.ownerId, "CASE_UNSHARED", u.email); });
  }
  @PostMapping("/{id}/members") @Transactional void share(@PathVariable UUID id, @RequestBody Map<String,String> body, @AuthenticationPrincipal Jwt j) {
    var c = access.check(id,j,true);
    var u = users.findByEmail(String.valueOf(body.get("email")).toLowerCase(Locale.ROOT)).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such user"));
    if (!members.existsByCaseIdAndUserId(id,u.id)) { var m = new Member(); m.caseId=id; m.userId=u.id; members.save(m); audit.log(id, c.ownerId, "CASE_SHARED", u.email); }
  }
}
