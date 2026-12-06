package com.distributedsnippetservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class SnippetServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(SnippetServiceApplication.class, args);
    }
}
