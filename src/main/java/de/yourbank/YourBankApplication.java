package de.yourbank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class YourBankApplication {
    public static void main(String[] args) {
        SpringApplication.run(YourBankApplication.class, args);
    }
}
