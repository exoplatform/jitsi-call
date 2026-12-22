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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.exoplatform.jitsi.CallInfo;
import org.exoplatform.jitsi.CallService;
import org.exoplatform.jitsi.TokenAuthenticationFilter;
import org.exoplatform.jitsi.TokenService;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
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

  private CallService         callService;

  private MockMvc             mvc;

  @BeforeEach
  void setUp() throws Exception {
    callService = new CallService();
    ReflectionTestUtils.setField(callService, "recordingsUrl", "https://platform/upload");
    ReflectionTestUtils.setField(callService, "exoSecret", SECRET);
    ReflectionTestUtils.setField(callService, "expires", 12);
    callService.init();
    TokenService tokenService = new TokenService();
    ReflectionTestUtils.setField(tokenService, "secret", SECRET);
    ReflectionTestUtils.setField(tokenService, "appId", "exo-jitsi");
    ReflectionTestUtils.setField(tokenService, "algorithm", "HS256");
    mvc = MockMvcBuilders.standaloneSetup(new APIController(tokenService, callService))
                         .addFilters(new TokenAuthenticationFilter(SECRET))
                         .build();
  }

  @Test
  void aCallerWithoutAValidTokenReachesNoEndpoint() throws Exception {
    mvc.perform(get(CALL + "/token")).andExpect(status().isUnauthorized());
    mvc.perform(post(CALL)).andExpect(status().isUnauthorized());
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
    mvc.perform(post(CALL).header(HEADER, token).content(recordingToken("call_recording", "p_john-Mary", 10, SECRET)))
       .andExpect(status().isForbidden());
    assertNull(callService.getCallInfo("p_john-Mary"));
  }

  @Test
  void theRecordingOwnerIsReadFromTheRecordingTokenOfTheCall() throws Exception {
    save(recordingToken("call_recording", "p_john-Mary", 10, SECRET)).andExpect(status().isOk());
    CallInfo saved = callService.getCallInfo("p_john-Mary");
    assertEquals("john", saved.getOwner());
    assertEquals("user", saved.getType());
    assertEquals("mary", saved.getModerator());
    assertEquals(List.of("john", "mary"), saved.getParticipants());
  }

  @Test
  void aRecordingOwnerNoRecordingTokenOfTheCallTellsIsRefused() throws Exception {
    save("{\"owner\":\"eve\",\"type\":\"user\",\"moderator\":\"eve\",\"participants\":[\"eve\"]}").andExpect(status().isForbidden());
    save("").andExpect(status().isForbidden());
    save(callToken("p_john-Mary", 10, SECRET)).andExpect(status().isForbidden());
    save(recordingToken("call_access", "p_john-Mary", 10, SECRET)).andExpect(status().isForbidden());
    save(recordingToken("call_recording", "p_bob-kim", 10, SECRET)).andExpect(status().isForbidden());
    save(recordingToken("call_recording", "p_john-Mary", -1, SECRET)).andExpect(status().isForbidden());
    save(recordingToken("call_recording", "p_john-Mary", 10, "another-secret-another-secret-another-se")).andExpect(status().isForbidden());
    assertNull(callService.getCallInfo("p_john-Mary"));
  }

  @Test
  void onlyTheJitsiServerGetsTheUploadLink() throws Exception {
    callService.saveCallInfo("p_john-Mary", new CallInfo("john", "user", "mary", List.of("john", "mary")));
    mvc.perform(get(CALL + "/uploadLink").header(HEADER, callToken("p_john-Mary", 10, SECRET)))
       .andExpect(status().isForbidden());
    String link = mvc.perform(get(CALL + "/uploadLink").header(HEADER, tokenOfAction("external_auth")))
                     .andExpect(status().isOk())
                     .andExpect(header().string("Cache-Control", containsString("no-store")))
                     .andReturn()
                     .getResponse()
                     .getContentAsString();
    Claims claims = Jwts.parser()
                        .setSigningKey(Keys.hmacShaKeyFor(SECRET.getBytes()))
                        .build()
                        .parseClaimsJws(link.substring(link.indexOf("?token=") + 7))
                        .getBody();
    assertEquals("mary", claims.get("moderator"));
    // The platform refuses an upload with a token issued for an action
    assertNull(claims.get("action"));
  }

  @Test
  void theTokenOfTheJitsiServerOpensNoCall() throws Exception {
    mvc.perform(get(CALL + "/token").header(HEADER, tokenOfAction("external_auth"))).andExpect(status().isForbidden());
    mvc.perform(post(CALL).header(HEADER, tokenOfAction("external_auth"))
                          .content(recordingToken("call_recording", "p_john-Mary", 10, SECRET)))
       .andExpect(status().isForbidden());
  }

  @Test
  void noTokenIsGivenForAUserNameAnymore() throws Exception {
    mvc.perform(get("/api/v1/token/Mallory").header(HEADER, tokenOfAction("external_auth")))
       .andExpect(status().isNotFound())
       .andExpect(content().string(""));
  }

  private ResultActions save(String body) throws Exception {
    return mvc.perform(post(CALL).header(HEADER, callToken("p_john-Mary", 10, SECRET))
                                 .contentType(MediaType.TEXT_PLAIN)
                                 .content(body));
  }

  private String callToken(String callId, int minutesToLive, String secret) {
    return token("call_access", callId, minutesToLive).claim("name", "Mary Smith")
                                                      .signWith(Keys.hmacShaKeyFor(secret.getBytes()))
                                                      .compact();
  }

  private String recordingToken(String action, String callId, int minutesToLive, String secret) {
    return token(action, callId, minutesToLive).claim("owner", "john")
                                               .claim("type", "user")
                                               .claim("moderator", "mary")
                                               .claim("participants", List.of("john", "mary"))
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
