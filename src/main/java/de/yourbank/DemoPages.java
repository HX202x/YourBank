package de.yourbank;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Profile("render")
@Controller
class DemoPages {
    @GetMapping({"/", "/freigabe"})
    String demo() {
        return "forward:/index.html";
    }

    @GetMapping("/healthz")
    ResponseEntity<Void> health() {
        return ResponseEntity.ok().build();
    }
}
