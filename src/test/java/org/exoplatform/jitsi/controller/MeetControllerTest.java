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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;
import org.springframework.util.DigestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class MeetControllerTest {

  @Test
  void theCallPageLoadsItsScriptsUnderTheVersionOfTheirContent() throws Exception {
    Model model = new ConcurrentModel();
    assertEquals("call", new MeetController().call(model.addAttribute("appUrl", "https://jitsi.example.org"), "call-1"));
    Matcher script = Pattern.compile("src=\"\\.\\./js/common\\.js\\?v=([0-9a-f]{32})\"").matcher(render(model.asMap()));
    assertTrue(script.find());
    String digests = DigestUtils.md5DigestAsHex(script("common.js")) + DigestUtils.md5DigestAsHex(script("call.js"));
    assertEquals(DigestUtils.md5DigestAsHex(digests.getBytes(StandardCharsets.UTF_8)), script.group(1));
    assertTrue(new String(script("common.js"), StandardCharsets.UTF_8).contains("/jitsi/js/call.js?\" + scriptsVersion"));
  }

  private byte[] script(String name) throws IOException {
    return new ClassPathResource("public/js/" + name).getContentAsByteArray();
  }

  private String render(Map<String, Object> variables) {
    ClassLoaderTemplateResolver templates = new ClassLoaderTemplateResolver();
    templates.setPrefix("templates/");
    templates.setSuffix(".html");
    SpringTemplateEngine engine = new SpringTemplateEngine();
    engine.setTemplateResolver(templates);
    return engine.process("call", new Context(null, variables));
  }
}
