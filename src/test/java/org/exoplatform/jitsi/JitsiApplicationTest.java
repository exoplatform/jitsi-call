package org.exoplatform.jitsi;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = { "exo.jwt.secret=made-up-platform-value-for-tests-only",
                               "jitsi.jwt.secret=made-up-jitsi-value-for-tests-only" })
class JitsiApplicationTest {

	@Test
	void contextLoads() {
	}

}
