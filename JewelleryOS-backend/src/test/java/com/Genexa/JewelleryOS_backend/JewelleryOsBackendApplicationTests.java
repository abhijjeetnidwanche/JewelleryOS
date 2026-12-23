package com.Genexa.JewelleryOS_backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
class JewelleryOsBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
