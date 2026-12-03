package com.fooddelivery.customer.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
public class StaticResourceConfig implements WebMvcConfigurer {
  private final String profileDirectory;

  public StaticResourceConfig(@Value("${app.upload.profile-directory}") String profileDirectory) {
    this.profileDirectory = profileDirectory;
  }

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/uploads/profiles/**")
        .addResourceLocations(
            java.nio.file.Path.of(profileDirectory).toAbsolutePath().toUri().toString());
  }
}
