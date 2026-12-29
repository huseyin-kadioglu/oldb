package org.hk.flixly;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class FlixlyApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(FlixlyApplication.class);
		app.addInitializers(context -> EnvironmentCheck.verify(context.getEnvironment()));
		app.run(args);
	}

}
