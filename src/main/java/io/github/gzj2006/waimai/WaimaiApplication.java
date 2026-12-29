package io.github.gzj2006.waimai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class WaimaiApplication {
    public static void main(String[] args) {
        SpringApplication.run(WaimaiApplication.class, args);
    }
}
