package com.lifotronic.coa;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class Coa1Application {

    public static void main(String[] args) {
        SpringApplication.run(Coa1Application.class, args);
    }

}
