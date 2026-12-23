package org.exoplatform.jitsi;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.apache.commons.collections4.map.PassiveExpiringMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;

/**
 * The Class CallService is used to handle CallInfo and upload links for recordings.
 */
@Service
public class CallService {

  /** The log. */
  private final static Logger                  log = LoggerFactory.getLogger(CallService.class);

  /** The action of the token that tells who a recording of a call belongs to. */
  private static final String                  CALL_RECORDING = "call_recording";

  /** The recordings url. */
  @Value("${exo.recordings.url}")
  private String                               recordingsUrl;

  /** The exo secret. */
  @Value("${exo.jwt.secret}")
  private String                               exoSecret;

  /** The expires (hours) for calls cache. */
  @Value("${calls.cache.expires}")
  private int                                  expires;

  /** The calls. */
  private PassiveExpiringMap<String, CallInfo> calls;

  /**
   * Inits the.
   *
   * @throws InterruptedException the interrupted exception
   */
  @PostConstruct
  public void init() throws InterruptedException {
    PassiveExpiringMap.ConstantTimeToLiveExpirationPolicy<String, CallInfo> expirePeriod =
                                                                                         new PassiveExpiringMap.ConstantTimeToLiveExpirationPolicy<>(expires,
                                                                                                                                                     TimeUnit.HOURS);
    this.calls = new PassiveExpiringMap<>(expirePeriod, new HashMap<>());
  }

  /**
   * Save call info.
   *
   * @param callId the call id
   * @param callInfo the call info
   */
  public void saveCallInfo(String callId, CallInfo callInfo) {
    calls.put(callId, callInfo);
  }

  /**
   * Reads who a recording of a call belongs to from the token the platform
   * signed for that call.
   *
   * @param callId the call id
   * @param recordingToken the token
   * @return the call info, or null when the token is not a valid one of this call
   */
  public CallInfo readCallInfo(String callId, String recordingToken) {
    try {
      Claims claims = Jwts.parser()
                          .setSigningKey(Keys.hmacShaKeyFor(exoSecret.getBytes()))
                          .build()
                          .parseClaimsJws(recordingToken)
                          .getBody();
      if (!CALL_RECORDING.equals(claims.get("action")) || !callId.equals(claims.get("callId"))) {
        return null;
      }
      List<String> participants = ((List<?>) claims.get("participants")).stream().map(String::valueOf).toList();
      return new CallInfo(claims.get("owner", String.class),
                          claims.get("type", String.class),
                          claims.get("moderator", String.class),
                          participants);
    } catch (Exception e) {
      log.debug("Cannot read the recording token of call {}: {}", callId, e.getMessage());
      return null;
    }
  }

  /**
   * Gets the call info.
   *
   * @param callId the call id
   * @return the call info
   */
  public CallInfo getCallInfo(String callId) {
    return calls.get(callId);
  }

  /**
   * Gets the upload link.
   * Generates the links with token, that contains call info ( can be used to determine recording owner )
   *
   * @param callId the call id
   * @return the upload link
   */
  public String getUploadLink(String callId) {

    CallInfo callInfo = getCallInfo(callId);
    if (callInfo != null) {
      String token = Jwts.builder()
                         .setSubject("exo-webconf")
                         .setExpiration(new Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(10)))
                         .claim("callId", callId)
                         .claim("owner", callInfo.getOwner())
                         .claim("type", callInfo.getType())
                         .claim("moderator", callInfo.getModerator())
                         .claim("participants", callInfo.getParticipants())
                         .signWith(Keys.hmacShaKeyFor(exoSecret.getBytes()))
                         .compact();
      // TODO: add support for chat-rooms
      return new StringBuilder(recordingsUrl).append("?token=").append(token).toString();
    }
    return null;
  }

  /**
   * Delete expired items from the cache
   */
  @Scheduled(cron = "${calls.cache.cleanup}")
  private void clearCache() {
    // This triggers cleanup of the cache
    calls.size();
    log.info("Calls cache was cleared from expired items");
  }
}
