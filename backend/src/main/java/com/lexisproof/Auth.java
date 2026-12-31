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
@Entity @Table(name="users") class User { @Id UUID id = UUID.randomUUID(); String email; String passwordHash; String role; }
interface Users extends JpaRepository<User,UUID> { Optional<User> findByEmail(String email); }

@org.springframework.context.annotation.Configuration
class SecurityConfig {
  @org.springframework.context.annotation.Bean
  org.springframework.security.web.SecurityFilterChain chain(org.springframework.security.config.annotation.web.builders.HttpSecurity http) throws Exception {
    return http.csrf(c -> c.disable()).cors(c -> {})
      .sessionManagement(s -> s.sessionCreationPolicy(org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(a -> a.requestMatchers("/api/auth/register","/api/auth/login","/api/health","/error").permitAll()
        .requestMatchers("/api/admin/**").hasAuthority("ADMIN").anyRequest().authenticated())
      .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter()))).build();
  }
  private org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter converter() {
    var roles = new org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter();
    roles.setAuthoritiesClaimName("role"); roles.setAuthorityPrefix("");
    var c = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter();
    c.setJwtGrantedAuthoritiesConverter(roles); return c;
  }
  private javax.crypto.SecretKey key(String s) { return new javax.crypto.spec.SecretKeySpec(s.getBytes(), "HmacSHA256"); }
  @org.springframework.context.annotation.Bean
  JwtDecoder decoder(@org.springframework.beans.factory.annotation.Value("${app.jwt-secret}") String s) {
    return NimbusJwtDecoder.withSecretKey(key(s)).build();
  }
  @org.springframework.context.annotation.Bean
  JwtEncoder encoder(@org.springframework.beans.factory.annotation.Value("${app.jwt-secret}") String s) {
    return new NimbusJwtEncoder(new com.nimbusds.jose.jwk.source.ImmutableSecret<>(key(s)));
  }
  @org.springframework.context.annotation.Bean
  org.springframework.security.crypto.password.PasswordEncoder passwords() { return new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(); }
  @org.springframework.context.annotation.Bean
  org.springframework.web.cors.CorsConfigurationSource corsConfigurationSource(@org.springframework.beans.factory.annotation.Value("${app.cors-origin}") String origin) {
    var c = new org.springframework.web.cors.CorsConfiguration();
    c.setAllowedOrigins(List.of(origin)); c.setAllowedMethods(List.of("*")); c.setAllowedHeaders(List.of("*"));
    var src = new org.springframework.web.cors.UrlBasedCorsConfigurationSource(); src.registerCorsConfiguration("/**", c); return src;
  }
}

@RestController @RequestMapping("/api")
class AuthController {
  record Credentials(@jakarta.validation.constraints.Email @jakarta.validation.constraints.NotBlank String email,
                     @jakarta.validation.constraints.Size(min=8,max=72) @jakarta.validation.constraints.NotNull String password) {}
  private final Users users; private final JwtEncoder jwt; private final org.springframework.security.crypto.password.PasswordEncoder pw;
  AuthController(Users u, JwtEncoder j, org.springframework.security.crypto.password.PasswordEncoder p) { users=u; jwt=j; pw=p; }

  @PostMapping("/auth/register") Map<String,String> register(@jakarta.validation.Valid @RequestBody Credentials c) {
    var email = c.email().toLowerCase(Locale.ROOT);
    if (users.findByEmail(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
    var u = new User(); u.email=email; u.passwordHash=pw.encode(c.password()); u.role="LAWYER";
    users.save(u); return token(u);
  }
  @PostMapping("/auth/login") Map<String,String> login(@RequestBody Credentials c) {
    var u = users.findByEmail(String.valueOf(c.email()).toLowerCase(Locale.ROOT))
      .filter(x -> c.password()!=null && pw.matches(c.password(), x.passwordHash))
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password"));
    return token(u);
  }
  @GetMapping("/auth/me") Map<String,String> me(@AuthenticationPrincipal Jwt j) { return Map.of("id", j.getSubject(), "role", j.getClaimAsString("role")); }
  @GetMapping("/health") String health() { return "ok"; }
  @GetMapping("/admin/users") List<Map<String,Object>> all() { return users.findAll().stream().map(u -> Map.<String,Object>of("id",u.id,"email",u.email,"role",u.role)).toList(); }
  @PatchMapping("/admin/users/{id}") void role(@PathVariable UUID id, @RequestBody Map<String,String> body) {
    var role = body.get("role");
    if (role==null || !Set.of("ADMIN","LAWYER","VIEWER").contains(role)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role");
    var u = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)); u.role=role; users.save(u);
  }
  private Map<String,String> token(User u) {
    var now = Instant.now();
    var claims = JwtClaimsSet.builder().subject(u.id.toString()).claim("role", u.role).issuedAt(now).expiresAt(now.plusSeconds(8*3600)).build();
    var header = JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
    return Map.of("token", jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), "role", u.role);
  }
}
