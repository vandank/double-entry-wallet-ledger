package com.example.demo;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController//Under the hood @RestController registers the class as a bean. Spring MVC's DispatcherServlet receives each request and routes the GET /ping to our method. Jackson converts the returned Map into JSON
public class PingController {
    @GetMapping("/ping")
    public Map<String, String> ping(){
        return Map.of("status", "wallet service is alive.");
    }
}
