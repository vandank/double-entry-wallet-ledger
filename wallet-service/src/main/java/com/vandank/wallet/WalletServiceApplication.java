package com.vandank.wallet;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class WalletServiceApplication {

    public static void main(String[] args) {
		// Run the whole app on utc. this must happen BEFORE Spring starts,
		//because the PostgreSQL driver reads the JVM time zone when it connects.pingController
		TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
		SpringApplication.run(WalletServiceApplication.class, args);
	}

}
