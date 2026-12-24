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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.SignatureAlgorithm;

/**
 * Stops the start of the service when one of its two secrets or the signature
 * algorithm is not usable. It runs before any bean is created, hence before any
 * request is answered.
 */
@Component
public class RequiredSecretsCheck implements BeanFactoryPostProcessor, EnvironmentAware {

  /** The signature algorithms of the Jitsi tokens. */
  private static final List<SignatureAlgorithm> ALGORITHMS = List.of(SignatureAlgorithm.HS256,
                                                                     SignatureAlgorithm.HS384,
                                                                     SignatureAlgorithm.HS512);

  /** The minimal length in bytes of a secret. */
  private static final int    MIN_BYTES             = 32;

  /** SHA-256 of the values that are not accepted as a secret. */
  private static final List<String> REFUSED_VALUES_SHA256 =
                                                          List.of("fbec54cbe3e2fd8d4893b3e681e50d10be9bacf9798c810b5ec0fd960542446c",
                                                                  "80f58b2beb96cebaeee61b9c9af5746457494034703a3cf356b28e60e1e07dfc",
                                                                  "059ad5e40ec22575e696893fdbaca768594b74f66e58337f0b3ea103f34a6208");

  private final List<String>  refusedValuesSha256;

  private Environment         environment;

  public RequiredSecretsCheck() {
    this(REFUSED_VALUES_SHA256);
  }

  RequiredSecretsCheck(List<String> refusedValuesSha256) {
    this.refusedValuesSha256 = refusedValuesSha256;
  }

  @Override
  public void setEnvironment(Environment environment) {
    this.environment = environment;
  }

  @Override
  public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
    check();
  }

  /**
   * Checks the two secrets and the signature algorithm.
   *
   * @throws RequiredSecretsException naming every variable to set
   */
  void check() {
    List<String> refused = new ArrayList<>();
    // The platform signs what this secret verifies: its algorithm follows its length
    if (!isUsable("exo.jwt.secret", MIN_BYTES)) {
      refused.add(instruction("EXO_JWT_SECRET", MIN_BYTES, "webconferencing.jitsi.external.secret of the platform"));
    } else if (isSurroundedByWhiteSpace("exo.jwt.secret")) {
      // The platform trims its value, this service uses it as set
      refused.add("remove the white space around EXO_JWT_SECRET");
    }
    Optional<SignatureAlgorithm> algorithm = jitsiAlgorithm();
    int jitsiMinBytes = algorithm.map(value -> value.getMinKeyLength() / Byte.SIZE).orElse(MIN_BYTES);
    if (!isUsable("jitsi.jwt.secret", jitsiMinBytes)) {
      refused.add(instruction("JWT_APP_SECRET", jitsiMinBytes, "the secret of the Jitsi server"));
    }
    if (algorithm.isEmpty()) {
      refused.add("set SIGNATURE_ALGORITHM to HS256, HS384 or HS512");
    }
    if (!refused.isEmpty()) {
      throw new RequiredSecretsException("The call service cannot start: " + String.join("; ", refused) + ".");
    }
  }

  private boolean isUsable(String property, int minBytes) {
    // Surrounding white space adds nothing to a secret: a blank value is too short.
    String value = resolve(property).strip();
    return !value.startsWith("${")
        && value.getBytes(StandardCharsets.UTF_8).length >= minBytes
        && !refusedValuesSha256.contains(sha256(value));
  }

  private boolean isSurroundedByWhiteSpace(String property) {
    String value = resolve(property);
    return !value.equals(value.strip());
  }

  private String resolve(String property) {
    // Lenient resolution: an unresolved placeholder stays as text
    return environment.resolvePlaceholders("${" + property + "}");
  }

  /**
   * The configured algorithm, its name read as {@link TokenService} reads it.
   */
  private Optional<SignatureAlgorithm> jitsiAlgorithm() {
    String name = environment.getProperty("signature.algorithm");
    return ALGORITHMS.stream().filter(algorithm -> algorithm.getValue().equalsIgnoreCase(name)).findFirst();
  }

  private static String instruction(String variable, int minBytes, String otherSide) {
    return "set " + variable + " to a new random value of at least " + minBytes + " characters, and " + otherSide
        + " to the same value";
  }

  private static String sha256(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }

}
