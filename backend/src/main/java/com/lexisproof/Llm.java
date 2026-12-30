package com.lexisproof;

interface Llm { String complete(String system, String user); }

@org.springframework.stereotype.Component @org.springframework.context.annotation.Profile("!test")
class SpringAiLlm implements Llm {
  private final org.springframework.ai.chat.client.ChatClient client;
  SpringAiLlm(org.springframework.ai.chat.client.ChatClient.Builder b) { client = b.build(); }
  public String complete(String system, String user) { return client.prompt().system(s -> s.text("{rules}").param("rules", system)).user(u -> u.text("{doc}").param("doc", user)).call().content(); }
}
