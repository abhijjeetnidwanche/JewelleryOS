package com.Genexa.JewelleryOS_backend.common;

import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path frontendDir = Paths.get("..", "JewelleryOS-Each-Page-Separate", "JewelleryOS-Each-Page-Separate")
            .toAbsolutePath()
            .normalize();
        registry.addResourceHandler("/**")
            .addResourceLocations("classpath:/static/", frontendDir.toUri().toString());
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/new-sale.html");
    }
}
