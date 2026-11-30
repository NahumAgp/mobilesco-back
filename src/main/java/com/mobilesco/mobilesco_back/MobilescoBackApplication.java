package com.mobilesco.mobilesco_back;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MobilescoBackApplication {

	public static void main(String[] args) {
		SpringApplication.run(MobilescoBackApplication.class, args);
	}

}
