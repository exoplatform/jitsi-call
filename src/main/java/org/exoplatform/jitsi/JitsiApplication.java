package org.exoplatform.jitsi;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * The Class JitsiApplication.
 */
@SpringBootApplication(exclude = { SecurityAutoConfiguration.class,
                                    UserDetailsServiceAutoConfiguration.class,
                                    SecurityFilterAutoConfiguration.class,
                                    ServletWebSecurityAutoConfiguration.class })
@EnableScheduling
public class JitsiApplication {

  /** The secret. */
  @Value("${exo.jwt.secret}")
  private String secret;

  /**
   * The main method.
   *
   * @param args the arguments
   */
  public static void main(String[] args) {
    SpringApplication.run(JitsiApplication.class, args);
  }

  /**
   * Token auth filter for /api/ endpoints. The call page (/meet/) holds nothing
   * private and is served to anyone: it gets its token from the platform.
   *
   * @return the filter registration bean
   */
  @Bean
  public FilterRegistrationBean<TokenAuthenticationFilter> tokenAuthFilter() {
    FilterRegistrationBean<TokenAuthenticationFilter> registrationBean = new FilterRegistrationBean<>();
    registrationBean.setFilter(new TokenAuthenticationFilter(secret));
    registrationBean.addUrlPatterns("/api/*");
    return registrationBean;
  }

}
