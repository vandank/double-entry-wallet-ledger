package com.vandank.wallet;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Liveness check. Under the hood, @RestController registers this class as a bean; Spring MVC's
 * DispatcherServlet routes GET /ping to the method, and Jackson turns the returned Map into JSON.
 */
@Tag(name = "Health", description = "Is the service up?")
@SecurityRequirements
@RestController
public class PingController {

    @GetMapping("/ping")
    public Map<String, String> ping() {
        return Map.of("status", "wallet service is alive.");
    }
}
