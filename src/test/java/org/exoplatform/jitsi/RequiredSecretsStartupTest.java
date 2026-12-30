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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class RequiredSecretsStartupTest {

  @Test
  void theServiceDoesNotStartAndSaysWhatToSet(CapturedOutput output) {
    String[] args = { "--server.port=0",
        "--exo.jwt.secret=short-platform-value",
        "--jitsi.jwt.secret=${SOME_VARIABLE_THAT_IS_NOT_SET_ANYWHERE}" };
    assertThrows(RequiredSecretsException.class, () -> SpringApplication.run(JitsiApplication.class, args));
    String log = output.getAll();
    assertTrue(log.contains("APPLICATION FAILED TO START"));
    assertTrue(log.contains("set EXO_JWT_SECRET to a new random value of at least 32 characters"));
    assertTrue(log.contains("set JWT_APP_SECRET to a new random value of at least 32 characters"));
    assertFalse(log.contains("short-platform-value"));
    assertFalse(log.contains("SOME_VARIABLE_THAT_IS_NOT_SET_ANYWHERE"));
  }

}
