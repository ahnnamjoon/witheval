package kr.visitkorea.witheval;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class WithEvalApplication {

    public static void main(String[] args) {
        SpringApplication.run(WithEvalApplication.class, args);
    }
}