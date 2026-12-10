package dev.telemetry.backend.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

	private static final String OPERATOR = "operator";

	private static final String DEVICE = "device";

	@Bean
	OpenAPI telemetryOpenApi() {
		return new OpenAPI()
			.info(new Info().title("Telemetry API").version("v1").description("Contract: docs/api.md"))
			.components(new Components()
				.addSecuritySchemes(OPERATOR, new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic"))
				.addSecuritySchemes(DEVICE,
						new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("API key")));
	}

	@Bean
	OperationCustomizer securityByPath() {
		return (operation, handlerMethod) -> {
			boolean device = handlerMethod.getBeanType().getSimpleName().endsWith("IngestController");
			return operation.addSecurityItem(new SecurityRequirement().addList(device ? DEVICE : OPERATOR));
		};
	}
}
