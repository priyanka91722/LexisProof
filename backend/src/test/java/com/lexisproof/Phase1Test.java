package com.lexisproof;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(properties="app.jwt-secret=test-only-secret-test-only-secret-123")
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@org.springframework.test.context.ActiveProfiles("test")
@org.testcontainers.junit.jupiter.Testcontainers
class Phase1Test {
  @org.testcontainers.junit.jupiter.Container @org.springframework.boot.testcontainers.service.connection.ServiceConnection
  static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16");

  @TestConfiguration static class Fake {
    @org.springframework.context.annotation.Bean Storage storage() {
      var map = new ConcurrentHashMap<String,byte[]>();
      return new Storage() { public void put(String k, byte[] d) { map.put(k,d); } public byte[] get(String k) { return map.get(k); } };
    }
  }
  @TestConfiguration static class FakeModel {
    // one real quote and one invented quote: only the real one may be saved
    @org.springframework.context.annotation.Bean Llm llm() {
      return (system, user) -> system.contains("contradict")
        ? "[{\"a\":1,\"quoteA\":\"I saw him at 9pm\",\"b\":2,\"quoteB\":\"He was not there\",\"reason\":\"r\",\"confidence\":0.9},{\"a\":1,\"quoteA\":\"invented\",\"b\":2,\"quoteB\":\"invented\",\"reason\":\"r\",\"confidence\":0.9}]"
        : "[{\"kind\":\"EVENT\",\"value\":\"sighting\",\"quote\":\"I saw him at 9pm\"},{\"kind\":\"PERSON\",\"value\":\"X\",\"quote\":\"never written\"}]";
    }
  }
  @TestConfiguration static class FakeSpeech {
    @org.springframework.context.annotation.Bean Transcriber transcriber() { return (name, data) -> java.util.List.of(); }
  }
  @Autowired MockMvc mvc; @Autowired com.fasterxml.jackson.databind.ObjectMapper json; @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

  String register(String email) throws Exception {
    var body = "{\"email\":\""+email+"\",\"password\":\"password123\"}";
    var res = mvc.perform(post("/api/auth/register").contentType("application/json").content(body)).andExpect(status().isOk()).andReturn();
    return "Bearer " + json.readTree(res.getResponse().getContentAsString()).get("token").asText();
  }

  void idle() throws Exception {
    for (int i=0; i<100 && jdbc.queryForObject("select count(*) from jobs where status in ('QUEUED','RUNNING')", Integer.class)>0; i++) Thread.sleep(200);
  }

  @Test void ownershipUploadAndAudit() throws Exception {
    var a = register("a@example.com"); var b = register("b@example.com");
    var res = mvc.perform(post("/api/cases").header("Authorization",a).contentType("application/json").content("{\"title\":\"Sample\"}")).andExpect(status().isOk()).andReturn();
    var id = json.readTree(res.getResponse().getContentAsString()).get("id").asText();
    mvc.perform(get("/api/cases/"+id).header("Authorization",b)).andExpect(status().isNotFound());
    var good = new org.springframework.mock.web.MockMultipartFile("file","s.txt","text/plain","I saw him at 9pm".getBytes());
    var fake = new org.springframework.mock.web.MockMultipartFile("file","s.pdf","application/pdf","not a pdf".getBytes());
    mvc.perform(multipart("/api/cases/"+id+"/evidence").file(good).header("Authorization",a)).andExpect(status().isOk());
    mvc.perform(multipart("/api/cases/"+id+"/evidence").file(fake).header("Authorization",a)).andExpect(status().isUnsupportedMediaType());
    for (int i=0; i<100 && jdbc.queryForObject("select count(*) from jobs where status='DONE'", Integer.class)<2; i++) Thread.sleep(200);
    assertEquals(1, jdbc.queryForObject("select count(*) from facts", Integer.class));
    var second = new org.springframework.mock.web.MockMultipartFile("file","t.txt","text/plain","He was not there at 9pm".getBytes());
    mvc.perform(multipart("/api/cases/"+id+"/evidence").file(second).header("Authorization",a)).andExpect(status().isOk());
    idle();
    for (var evidenceId : jdbc.queryForList("select id from evidence", java.util.UUID.class))
      mvc.perform(patch("/api/evidence/"+evidenceId).header("Authorization",a).contentType("application/json").content("{\"witnessStatement\":true}")).andExpect(status().isOk());
    mvc.perform(post("/api/cases/"+id+"/analyze").header("Authorization",a)).andExpect(status().isOk());
    idle();
    assertEquals(1, jdbc.queryForObject("select count(*) from contradictions", Integer.class));
    mvc.perform(get("/api/cases/"+id+"/search?q=saw").header("Authorization",a)).andExpect(status().isOk()).andExpect(jsonPath("$[0].filename").value("s.txt"));
    mvc.perform(get("/api/cases/"+id+"/report").header("Authorization",a)).andExpect(status().isOk()).andExpect(content().contentType("application/pdf"));
    mvc.perform(get("/api/cases/"+id+"/report").header("Authorization",b)).andExpect(status().isNotFound());
    mvc.perform(get("/api/cases/"+id+"/audit").header("Authorization",a)).andExpect(status().isOk()).andExpect(jsonPath("$.intact").value(true));
    assertThrows(Exception.class, () -> jdbc.update("delete from audit_log"));
  }
}
