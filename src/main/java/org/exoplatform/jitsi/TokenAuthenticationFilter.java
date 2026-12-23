/*
 * 
 */
package org.exoplatform.jitsi;

import java.io.IOException;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * The Class TokenAuthenticationFilter used to secure endpoints. It accepts two
 * tokens signed with the platform's secret: the one of the Jitsi server, and
 * the one the platform gives a caller for one call. It tells the endpoints
 * which one the request holds, and each endpoint accepts its own only.
 */
public class TokenAuthenticationFilter implements Filter {

  /** The request attribute set to true for a request of the Jitsi server. */
  public static final String  SERVER_ATTRIBUTE      = "org.exoplatform.jitsi.server";

  /** The request attribute that holds the {@link CallAccess} of a request made for one call. */
  public static final String  CALL_ACCESS_ATTRIBUTE = "org.exoplatform.jitsi.callAccess";

  /** The Constant log. */
  private static final Logger log               = LoggerFactory.getLogger(TokenAuthenticationFilter.class);

  /** The Constant AUTH_TOKEN_HEADER. */
  private final static String AUTH_TOKEN_HEADER = "X-Exoplatform-External-Auth";

  /** The Constant EXTERNAL_AUTH. */
  private static final String EXTERNAL_AUTH     = "external_auth";

  /** The Constant CALL_ACCESS. */
  private static final String CALL_ACCESS       = "call_access";

  /** The secret. */
  private String              secret;

  /**
   * Instantiates a new token authentication filter.
   *
   * @param secret the secret
   */
  public TokenAuthenticationFilter(String secret) {
    this.secret = secret;
  }

  /**
   * Do filter.
   *
   * @param request the request
   * @param response the response
   * @param chain the chain
   * @throws IOException Signals that an I/O exception has occurred.
   * @throws ServletException the servlet exception
   */
  @Override
  public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {

    HttpServletRequest req = (HttpServletRequest) request;
    HttpServletResponse res = (HttpServletResponse) response;
    String authToken = req.getHeader(AUTH_TOKEN_HEADER);
    if (authToken != null && !authToken.trim().isEmpty()) {
      if (verifyToken(authToken, req)) {
        chain.doFilter(request, response);
      } else {
        res.sendError(HttpStatus.UNAUTHORIZED.value(), "The auth token is not valid");
      }
    } else {
      res.sendError(HttpStatus.UNAUTHORIZED.value(), "The auth token is not provided");
    }
  }

  /**
   * Verify token, and set on the request what it opens.
   *
   * @param token the token
   * @param request the request
   * @return true, if successful
   */
  private boolean verifyToken(String token, HttpServletRequest request) {
    try {
      Jws<Claims> jws = Jwts.parser().setSigningKey(Keys.hmacShaKeyFor(secret.getBytes())).build().parseClaimsJws(token);
      String action = String.valueOf(jws.getBody().get("action"));
      if (EXTERNAL_AUTH.equals(action)) {
        request.setAttribute(SERVER_ATTRIBUTE, Boolean.TRUE);
        return true;
      }
      if (CALL_ACCESS.equals(action)) {
        Claims claims = jws.getBody();
        request.setAttribute(CALL_ACCESS_ATTRIBUTE,
                             new CallAccess(claims.get("callId", String.class), claims.get("name", String.class)));
        return true;
      }
    } catch (Exception e) {
      log.warn("Cannot verify token: {}", e.getMessage());
    }
    return false;
  }

  @Override
  public void init(FilterConfig filterConfig) throws ServletException {
    // Nothing to do
  }

  @Override
  public void destroy() {
    // Nothing to do
  }

}
