package kr.visitkorea.witheval.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SampleDataLoader {

    @Bean
    CommandLineRunner seedTestCases(SampleDataSeeder seeder) {
        return args -> seeder.seedAll();
    }
}