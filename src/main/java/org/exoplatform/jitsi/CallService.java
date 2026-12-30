package org.exoplatform.jitsi;

import java.util.Date;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * The Class CallService is used to make the upload links of recordings. It keeps
 * nothing of the calls: the platform keeps who a recording belongs to.
 */
@Service
public class CallService {

  /** The action of the token of an upload link, which holds the call id only. */
  private static final String RECORDING_UPLOAD = "recording_upload";

  /** The recordings url. */
  @Value("${exo.recordings.url}")
  private String              recordingsUrl;

  /** The exo secret. */
  @Value("${exo.jwt.secret}")
  private String              exoSecret;

  /**
   * Gets the upload link of the recording of a call. Its token is valid 10
   * minutes and names the call only: the platform reads who the recording
   * belongs to from what it kept of that call.
   *
   * @param callId the call id
   * @return the upload link
   */
  public String getUploadLink(String callId) {
    String token = Jwts.builder()
                       .setSubject("exo-webconf")
                       .setExpiration(new Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(10)))
                       .claim("action", RECORDING_UPLOAD)
                       .claim("callId", callId)
                       .signWith(Keys.hmacShaKeyFor(exoSecret.getBytes()))
                       .compact();
    // TODO: add support for chat-rooms
    return new StringBuilder(recordingsUrl).append("?token=").append(token).toString();
  }
}
