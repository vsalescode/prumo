package dev.prumo;

import org.springframework.boot.SpringApplication;

public class TestPrumoApiApplication {

	public static void main(String[] args) {
		SpringApplication.from(PrumoApiApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
