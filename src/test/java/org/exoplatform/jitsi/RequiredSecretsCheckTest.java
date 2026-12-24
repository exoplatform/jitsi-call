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
package org.exoplatform.jitsi;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class RequiredSecretsCheckTest {

  private static final String PLATFORM_PROPERTY = "exo.jwt.secret";

  private static final String JITSI_PROPERTY    = "jitsi.jwt.secret";

  private static final String PLATFORM_MESSAGE  =
                                               "set EXO_JWT_SECRET to a new random value of at least 32 characters, and webconferencing.jitsi.external.secret of the platform to the same value";

  private static final String JITSI_MESSAGE     = jitsiMessage(32);

  private static final String ALGORITHM_MESSAGE = "set SIGNATURE_ALGORITHM to HS256, HS384 or HS512";

  private static final String OWN_VALUE         = "made-up-value-used-by-tests-only-000";

  private static final String REFUSED_VALUE     = "made-up-value-the-tests-do-not-accept";

  private static final String OTHER_REFUSED     = "another-made-up-value-that-is-refused-as-well";

  @ParameterizedTest
  @ValueSource(strings = { "", "                                        ", "${SOME_VARIABLE_THAT_IS_NOT_SET_ANYWHERE}",
      "made-up-short-value-of-31-chars", REFUSED_VALUE, OTHER_REFUSED })
  void anUnusablePlatformSecretIsRefused(String value) {
    String message = refusal(value, OWN_VALUE, "HS256");
    assertTrue(message.contains(PLATFORM_MESSAGE));
    assertFalse(message.contains("JWT_APP_SECRET"));
  }

  @ParameterizedTest
  @ValueSource(strings = { "", "                                        ", "${SOME_VARIABLE_THAT_IS_NOT_SET_ANYWHERE}",
      "made-up-short-value-of-31-chars", REFUSED_VALUE, OTHER_REFUSED })
  void anUnusableJitsiSecretIsRefused(String value) {
    String message = refusal(OWN_VALUE, value, "HS256");
    assertTrue(message.contains(JITSI_MESSAGE));
    assertFalse(message.contains("EXO_JWT_SECRET"));
  }

  @Test
  void aMissingPropertyIsRefused() {
    RequiredSecretsCheck check = check(new MockEnvironment());
    String message = assertThrows(RequiredSecretsException.class, check::check).getMessage();
    assertTrue(message.contains(PLATFORM_MESSAGE));
    assertTrue(message.contains(JITSI_MESSAGE));
  }

  @Test
  void bothSecretsAreNamedInOneMessageThatHoldsNoValue() {
    String message = refusal("first-short-value", "second-short-value", "HS256");
    assertEquals("The call service cannot start: " + PLATFORM_MESSAGE + "; " + JITSI_MESSAGE + ".", message);
  }

  @Test
  void aValueOfTheMinimalLengthIsAccepted() {
    assertDoesNotThrow(check(environment("a".repeat(32), "b".repeat(32), "HS256"))::check);
  }

  @Test
  void theLengthIsCountedInBytes() {
    assertDoesNotThrow(check(environment("\u00e9".repeat(16), "\u00e9".repeat(16), "HS256"))::check);
  }

  @ParameterizedTest
  @CsvSource({ "HS256,32", "HS384,48", "HS512,64", "hs512,64" })
  void theJitsiSecretFollowsTheSignatureAlgorithm(String algorithm, int minimum) {
    // The platform secret does not sign with this algorithm
    assertDoesNotThrow(check(environment("a".repeat(32), "b".repeat(minimum), algorithm))::check);
    String message = refusal("a".repeat(32), "b".repeat(minimum - 1), algorithm);
    assertTrue(message.contains(jitsiMessage(minimum)));
    assertFalse(message.contains("EXO_JWT_SECRET"));
  }

  @ParameterizedTest
  @ValueSource(strings = { "  made-up-short-value-of-31-chars  ", "  " + REFUSED_VALUE + "\n" })
  void surroundingWhiteSpaceDoesNotMakeASecretUsable(String value) {
    String message = refusal(value, value, "HS256");
    assertTrue(message.contains(PLATFORM_MESSAGE));
    assertTrue(message.contains(JITSI_MESSAGE));
    assertFalse(message.contains("white space"));
  }

  @Test
  void aUsableJitsiSecretWithSurroundingWhiteSpaceIsAccepted() {
    assertDoesNotThrow(check(environment(OWN_VALUE, "\t" + OWN_VALUE + " \n", "HS256"))::check);
  }

  @ParameterizedTest
  @ValueSource(strings = { OWN_VALUE + "\n", " " + OWN_VALUE, "\t" + OWN_VALUE + " " })
  void aPlatformSecretSurroundedByWhiteSpaceIsRefused(String value) {
    assertEquals("The call service cannot start: remove the white space around EXO_JWT_SECRET.",
                 refusal(value, OWN_VALUE, "HS256"));
  }

  @ParameterizedTest
  @ValueSource(strings = { "", "none", "RS256", "PS512", "ES256", "HmacSHA256", "HS256 " })
  void anotherSignatureAlgorithmIsRefused(String algorithm) {
    String message = refusal(OWN_VALUE, OWN_VALUE, algorithm);
    assertEquals("The call service cannot start: " + ALGORITHM_MESSAGE + ".", message);
  }

  @Test
  void theSecretsAndTheAlgorithmAreNamedInOneMessage() {
    String message = refusal("", "", "RS256");
    assertEquals("The call service cannot start: " + PLATFORM_MESSAGE + "; " + JITSI_MESSAGE + "; " + ALGORITHM_MESSAGE + ".",
                 message);
  }

  @Test
  void bothSecretsComeFromTheEnvironment() throws IOException {
    Properties properties = new Properties();
    try (InputStream stream = new ClassPathResource("application.properties").getInputStream()) {
      properties.load(stream);
    }
    assertEquals("${EXO_JWT_SECRET:}", properties.getProperty(PLATFORM_PROPERTY));
    assertEquals("${JWT_APP_SECRET:}", properties.getProperty(JITSI_PROPERTY));
  }

  private static String jitsiMessage(int minimum) {
    return "set JWT_APP_SECRET to a new random value of at least " + minimum
        + " characters, and the secret of the Jitsi server to the same value";
  }

  private String refusal(String platformSecret, String jitsiSecret, String algorithm) {
    RequiredSecretsCheck check = check(environment(platformSecret, jitsiSecret, algorithm));
    return assertThrows(RequiredSecretsException.class, check::check).getMessage();
  }

  private MockEnvironment environment(String platformSecret, String jitsiSecret, String algorithm) {
    return new MockEnvironment().withProperty(PLATFORM_PROPERTY, platformSecret)
                                .withProperty(JITSI_PROPERTY, jitsiSecret)
                                .withProperty("signature.algorithm", algorithm);
  }

  private RequiredSecretsCheck check(MockEnvironment environment) {
    RequiredSecretsCheck check = new RequiredSecretsCheck(List.of(sha256(REFUSED_VALUE), sha256(OTHER_REFUSED)));
    check.setEnvironment(environment);
    return check;
  }

  private static String sha256(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

}
