package dev.telemetry.backend;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = { "SUPABASE_DB_HOST=aws-1-eu-west-1.pooler.supabase.com",
		"SUPABASE_DB_USERNAME=postgres.ref", "SUPABASE_DB_PASSWORD=secret" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("prod")
class ProdProfileTests {

	@Autowired
	Environment environment;

	@Test
	void buildsSupabaseUrlWithTlsAndSmallPool() {
		assertThat(environment.getProperty("spring.datasource.url"))
			.isEqualTo("jdbc:postgresql://aws-1-eu-west-1.pooler.supabase.com:5432/postgres?sslmode=require");
		assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("postgres.ref");
		assertThat(environment.getProperty("spring.datasource.hikari.maximum-pool-size")).isEqualTo("5");
		assertThat(environment.getProperty("spring.flyway.clean-disabled")).isEqualTo("true");
	}
}
