package dev.prumo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PrumoApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(PrumoApiApplication.class, args);
	}

}
