package io.github.youho.cafe24review;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class Cafe24ReviewApplication {

  public static void main(String[] args) {
    SpringApplication.run(Cafe24ReviewApplication.class, args);
  }
}
