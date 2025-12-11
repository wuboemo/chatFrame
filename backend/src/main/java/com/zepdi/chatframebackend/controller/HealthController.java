// backend\src\main\java\com\zepdi\chatframebackend\controller\HealthController.java

package com.zepdi.chatframebackend.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    @GetMapping("/fastgptApi/health")
    public String health() {
        return "OKK";
    }
}