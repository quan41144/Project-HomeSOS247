package com.homesos247.user;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class UserStaffServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(UserStaffServiceApplication.class, args);
	}

}
