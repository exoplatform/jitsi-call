/*
 * 
 */
package org.exoplatform.jitsi.controller;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.exoplatform.jitsi.CallAccess;
import org.exoplatform.jitsi.CallInfo;
import org.exoplatform.jitsi.CallService;
import org.exoplatform.jitsi.TokenAuthenticationFilter;
import org.exoplatform.jitsi.TokenService;

/**
 * The Class APIController used to handle REST requests to Jitsi Call APP.
 */
@RestController
@RequestMapping("api/v1")
public class APIController {

  /** The log. */
  private final static Logger log = LoggerFactory.getLogger(APIController.class);

  /** The token service. */
  private final TokenService  tokenService;

  /** The call service. */
  private final CallService   callService;

  /**
   * Instantiates a new API controller.
   *
   * @param tokenService the token service
   * @param callService the call service
   */
  public APIController(TokenService tokenService, CallService callService) {
    this.tokenService = tokenService;
    this.callService = callService;
  }

  /**
   * Get the JWT token of a call for Jitsi Meet. The caller gets it with the
   * token the platform gave them for that call, which names them.
   *
   * @param callAccess the call the request is made for, or null
   * @param callId the call id
   * @return the response entity
   */
  @GetMapping("/calls/{callId}/token")
  public ResponseEntity<String> token(@RequestAttribute(name = TokenAuthenticationFilter.CALL_ACCESS_ATTRIBUTE, required = false) CallAccess callAccess,
                                      @PathVariable("callId") String callId) {
    if (log.isDebugEnabled()) {
      log.debug("Handled token request with callId {}", callId);
    }
    if (callAccess == null || !callId.equals(callAccess.callId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }
    try {
      return ResponseEntity.ok()
                           .cacheControl(CacheControl.noStore())
                           .body(tokenService.createJitsiToken(callAccess.name(), callId));
    } catch (Exception e) {
      log.error("Cannot generate token: {}", e.getMessage());
      return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
    }
  }

  /**
   * Save call info. Used to store who a recording of the call belongs to. It is
   * read from the recording token the platform signed for that call, which the
   * request body holds as is: a guest has none.
   *
   * @param callAccess the call the request is made for, or null
   * @param callId the call id
   * @param recordingToken the recording token, or null
   * @return the response entity
   */
  @PostMapping("/calls/{callId}")
  public ResponseEntity<String> saveCallInfo(@RequestAttribute(name = TokenAuthenticationFilter.CALL_ACCESS_ATTRIBUTE, required = false) CallAccess callAccess,
                                             @PathVariable("callId") String callId,
                                             @RequestBody(required = false) String recordingToken) {
    if (log.isDebugEnabled()) {
      log.debug("Handled saveCallInfo request with callId {}", callId);
    }
    if (callAccess == null || !callId.equals(callAccess.callId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }
    CallInfo callInfo = callService.readCallInfo(callId, recordingToken);
    if (callInfo == null) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }
    callService.saveCallInfo(callId, callInfo);
    return ResponseEntity.ok().build();
  }

  /**
   * Get upload link. 
   * Returns link that will be used by Jibri ( finalize.sh ) to upload recording to eXo side.
   * Only the Jitsi server gets it.
   *
   * @param server true when the request is one of the Jitsi server, or null
   * @param callId the call id
   * @return the response entity
   */
  @GetMapping("/calls/{callId}/uploadLink")
  public ResponseEntity<String> uploadLink(@RequestAttribute(name = TokenAuthenticationFilter.SERVER_ATTRIBUTE, required = false) Boolean server,
                                           @PathVariable("callId") String callId) {
    if (log.isDebugEnabled()) {
      log.debug("Handled uploadLink request with callId {}", callId);
    }
    if (!Boolean.TRUE.equals(server)) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }
    String uploadLink = callService.getUploadLink(callId);
    // TODO: use ControllerAdvice for Exception Handling
    if (uploadLink != null) {
      return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(uploadLink);
    }
    return ResponseEntity.badRequest().build();
  }

  /**
   * The Class UserInfoResponse.
   */
  public static class UserInfoResponse {

    /** The user info. */
    private final UserInfo userInfo;

    /** The auth token. */
    private final String   authToken;

    /**
     * Instantiates a new user info response.
     *
     * @param userInfo the user info
     * @param authToken the auth token
     */
    public UserInfoResponse(UserInfo userInfo, String authToken) {
      super();
      this.userInfo = userInfo;
      this.authToken = authToken;
    }

    /**
     * Gets the user info.
     *
     * @return the user info
     */
    public UserInfo getUserInfo() {
      return userInfo;
    }

    /**
     * Gets the auth token.
     *
     * @return the auth token
     */
    public String getAuthToken() {
      return authToken;
    }

  }

  /**
   * The Class UserInfo.
   */
  public static class UserInfo {

    /** The id. */
    private final String id;

    /** The firstname. */
    private final String firstName;

    /** The lastname. */
    private final String lastName;

    /**
     * Instantiates a new user info.
     *
     * @param id the id
     * @param firstname the firstname
     * @param lastname the lastname
     */
    public UserInfo(String id, String firstname, String lastname) {
      super();
      this.id = id;
      this.firstName = firstname;
      this.lastName = lastname;
    }

    /**
     * Gets the id.
     *
     * @return the id
     */
    public String getId() {
      return id;
    }

    /**
     * Gets the firstname.
     *
     * @return the firstname
     */
    public String getFirstName() {
      return firstName;
    }

    /**
     * Gets the lastname.
     *
     * @return the lastname
     */
    public String getLastName() {
      return lastName;
    }

  }
}
