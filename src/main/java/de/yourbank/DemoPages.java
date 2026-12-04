package de.yourbank;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Profile("render")
@Controller
class DemoPages {
    @GetMapping("/")
    String demo() {
        return "forward:/index.html";
    }

    @GetMapping("/freigabe")
    String oldApprovalPage() {
        return "redirect:/";
    }

    @GetMapping("/healthz")
    ResponseEntity<Void> health() {
        return ResponseEntity.ok().build();
    }
}
