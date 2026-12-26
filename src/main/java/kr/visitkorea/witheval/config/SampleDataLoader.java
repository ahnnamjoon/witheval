package kr.visitkorea.witheval.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration
public class SampleDataLoader {

  @Bean
  @Order(100)
  ApplicationRunner seedTestCases(SampleDataSeeder seeder) {
    return args -> seeder.seedAll();
  }
}