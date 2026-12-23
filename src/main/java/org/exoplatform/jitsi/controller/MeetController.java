package org.exoplatform.jitsi.controller;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * The Class MeetController used to handle Jitsi calls.
 */
@Controller
@RequestMapping("meet")
public class MeetController {

  /** The log. */
  private Logger log = LoggerFactory.getLogger(this.getClass());

  /** The app url. */
  @Value("${jitsi.app.url}")
  private String appUrl;

  /** The version of the scripts of the call page, which changes with their content. */
  private final String scriptsVersion;

  /**
   * Instantiates a new meet controller.
   *
   * @throws IOException when a script of the call page cannot be read
   * @throws NoSuchAlgorithmException never, every Java platform has SHA-256
   */
  public MeetController() throws IOException, NoSuchAlgorithmException {
    MessageDigest digest = MessageDigest.getInstance("SHA-256");
    for (String script : List.of("common.js", "call.js")) {
      digest.update(new ClassPathResource("public/js/" + script).getContentAsByteArray());
    }
    this.scriptsVersion = HexFormat.of().formatHex(digest.digest());
  }

  /**
   * This endpoint returns Jitsi Call Page.
   *
   * @param model the model
   * @param meetId the meet id
   * @return the string
   */
  @GetMapping("/{meetId}")
  public String call(Model model, @PathVariable("meetId") String meetId) {
    if (log.isDebugEnabled()) {
      log.debug("Handled call page request with meetId: {}", meetId);
    }
    model.addAttribute("appUrl", appUrl);
    model.addAttribute("scriptsVersion", scriptsVersion);
    return "call";
  }

}
