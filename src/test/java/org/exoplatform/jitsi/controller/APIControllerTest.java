/*
 * Copyright (C) 2026 eXo Platform SAS.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package org.exoplatform.jitsi.controller;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.exoplatform.jitsi.CallService;
import org.exoplatform.jitsi.TokenAuthenticationFilter;
import org.exoplatform.jitsi.TokenService;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Runs the endpoints behind the filter that authenticates their callers.
 */
class APIControllerTest {

  private static final String SECRET = "external-secret-external-secret-external";

  private static final String HEADER = "X-Exoplatform-External-Auth";

  private static final String CALL   = "/api/v1/calls/p_john-Mary";

  private MockMvc             mvc;

  @BeforeEach
  void setUp() {
    mvc = callApp();
  }

  @Test
  void aCallerWithoutAValidTokenReachesNoEndpoint() throws Exception {
    mvc.perform(get(CALL + "/token")).andExpect(status().isUnauthorized());
    mvc.perform(get(CALL + "/uploadLink")).andExpect(status().isUnauthorized());
    String expired = callToken("p_john-Mary", -1, SECRET);
    mvc.perform(get(CALL + "/token").header(HEADER, expired)).andExpect(status().isUnauthorized());
    String forged = callToken("p_john-Mary", 10, "another-secret-another-secret-another-se");
    mvc.perform(get(CALL + "/token").header(HEADER, forged)).andExpect(status().isUnauthorized());
    mvc.perform(get(CALL + "/token").header(HEADER, tokenOfAction("other"))).andExpect(status().isUnauthorized());
  }

  @Test
  void theTokenOfACallOpensTheRoomOfThatCallUnderTheNameItHolds() throws Exception {
    String jwt = mvc.perform(get(CALL + "/token").header(HEADER, callToken("p_john-Mary", 10, SECRET)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", containsString("no-store")))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
    JSONObject claims = new JSONObject(new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1])));
    assertEquals("p_john-mary", claims.getString("room"));
    assertEquals("Mary Smith", claims.getJSONObject("context").getJSONObject("user").getString("name"));
  }

  @Test
  void theTokenOfACallOpensNoOtherCall() throws Exception {
    String token = callToken("p_bob-kim", 10, SECRET);
    mvc.perform(get(CALL + "/token").header(HEADER, token)).andExpect(status().isForbidden());
  }

  /**
   * The link of a recording holds the call id only, in a token of its own
   * action, valid 10 minutes: the platform reads who the recording belongs to.
   * Mutants: a claim of the call's data in the token; the action left out.
   *
   * @throws Exception never
   */
  @Test
  void onlyTheJitsiServerGetsTheUploadLinkWhoseTokenNamesTheCallOnly() throws Exception {
    mvc.perform(get(CALL + "/uploadLink").header(HEADER, callToken("p_john-Mary", 10, SECRET)))
       .andExpect(status().isForbidden());
    String link = mvc.perform(get(CALL + "/uploadLink").header(HEADER, tokenOfAction("external_auth")))
                     .andExpect(status().isOk())
                     .andExpect(header().string("Cache-Control", containsString("no-store")))
                     .andReturn()
                     .getResponse()
                     .getContentAsString();
    assertTrue(link.startsWith("https://platform/upload?token="), link);
    Claims claims = linkClaims(link);
    assertEquals(Set.of("sub", "exp", "action", "callId"), claims.keySet());
    assertEquals("recording_upload", claims.get("action"));
    assertEquals("p_john-Mary", claims.get("callId"));
    long lifetime = claims.getExpiration().getTime() - System.currentTimeMillis();
    assertTrue(lifetime > TimeUnit.MINUTES.toMillis(9) && lifetime <= TimeUnit.MINUTES.toMillis(10));
  }

  /**
   * The call app keeps nothing of the calls, so an instance that never saw a
   * call, or one that restarted, gives the same link as any other. Mutant: a
   * link for a call the instance saw only.
   *
   * @throws Exception never
   */
  @Test
  void anInstanceThatNeverSawTheCallGivesTheSameLink() throws Exception {
    Map<String, Object> first = new HashMap<>(linkClaims(uploadLink(mvc)));
    Map<String, Object> other = new HashMap<>(linkClaims(uploadLink(callApp())));
    first.remove("exp");
    other.remove("exp");
    assertEquals(first, other);
  }

  @Test
  void theCallAppTakesNothingOfWhoARecordingBelongsTo() throws Exception {
    mvc.perform(post("/api/v1/calls/p_john-Mary").header(HEADER, callToken("p_john-Mary", 10, SECRET)).content("anything"))
       .andExpect(status().isNotFound());
  }

  @Test
  void theTokenOfTheJitsiServerOpensNoCall() throws Exception {
    mvc.perform(get(CALL + "/token").header(HEADER, tokenOfAction("external_auth"))).andExpect(status().isForbidden());
  }

  @Test
  void noTokenIsGivenForAUserNameAnymore() throws Exception {
    mvc.perform(get("/api/v1/token/Mallory").header(HEADER, tokenOfAction("external_auth")))
       .andExpect(status().isNotFound())
       .andExpect(content().string(""));
  }

  /** A call app that has just started. */
  private MockMvc callApp() {
    CallService callService = new CallService();
    ReflectionTestUtils.setField(callService, "recordingsUrl", "https://platform/upload");
    ReflectionTestUtils.setField(callService, "exoSecret", SECRET);
    TokenService tokenService = new TokenService();
    ReflectionTestUtils.setField(tokenService, "secret", SECRET);
    ReflectionTestUtils.setField(tokenService, "appId", "exo-jitsi");
    ReflectionTestUtils.setField(tokenService, "algorithm", "HS256");
    return MockMvcBuilders.standaloneSetup(new APIController(tokenService, callService))
                          .addFilters(new TokenAuthenticationFilter(SECRET))
                          .build();
  }

  private String uploadLink(MockMvc app) throws Exception {
    return app.perform(get(CALL + "/uploadLink").header(HEADER, tokenOfAction("external_auth")))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
  }

  private Claims linkClaims(String link) {
    return Jwts.parser()
               .setSigningKey(Keys.hmacShaKeyFor(SECRET.getBytes()))
               .build()
               .parseClaimsJws(link.substring(link.indexOf("?token=") + 7))
               .getBody();
  }

  private String callToken(String callId, int minutesToLive, String secret) {
    return token("call_access", callId, minutesToLive).claim("name", "Mary Smith")
                                                      .signWith(Keys.hmacShaKeyFor(secret.getBytes()))
                                                      .compact();
  }

  private JwtBuilder token(String action, String callId, int minutesToLive) {
    return Jwts.builder()
               .setSubject("exo-webconf")
               .claim("action", action)
               .claim("callId", callId)
               .setExpiration(new Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(minutesToLive)));
  }

  private String tokenOfAction(String action) {
    return Jwts.builder()
               .setSubject("exo-webconf")
               .claim("action", action)
               .signWith(Keys.hmacShaKeyFor(SECRET.getBytes()))
               .compact();
  }
}
