package de.yourbank;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {
    @Bean
    UserDetailsService demoUsers(DemoCustomers customers, @Value("${yourbank.bank-password}") String bankPassword) {
        var encoder = new BCryptPasswordEncoder();
        var demo = User.withUsername(DemoCustomers.DEMO).password("{bcrypt}" + encoder.encode(bankPassword)).roles("CUSTOMER").build();
        return input -> {
            String username = DemoCustomers.normalize(input);
            if (DemoCustomers.DEMO.equals(username)) return User.withUserDetails(demo).build();
            String hash = customers.passwordHash(username);
            if (hash == null) throw new UsernameNotFoundException("Unbekannter Anmeldename.");
            return User.withUsername(username).password(hash).roles("CUSTOMER").build();
        };
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, DemoCustomers customers) throws Exception {
        return http
            .authorizeHttpRequests(requests -> requests
                .requestMatchers("/", "/freigabe", "/index.html", "/assets/**", "/healthz",
                    "/api/session", "/api/login", "/api/register", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/api/cards/link").hasRole("CUSTOMER")
                .requestMatchers("/api/banking/**").access((authentication, request) -> {
                    var auth = authentication.get();
                    boolean customer = auth.getAuthorities().stream()
                        .anyMatch(authority -> authority.getAuthority().equals("ROLE_CUSTOMER"));
                    return new AuthorizationDecision(customer && customers.canUseBanking(auth.getName()));
                })
                .anyRequest().denyAll())
            .formLogin(login -> login.loginProcessingUrl("/api/login")
                .successHandler((request, response, auth) -> response.setStatus(204))
                .failureHandler((request, response, error) -> response.setStatus(401)))
            .logout(logout -> logout.logoutUrl("/api/logout")
                .logoutSuccessHandler((request, response, auth) -> response.setStatus(204)))
            .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, error) -> response.setStatus(401)))
            .requestCache(cache -> cache.disable())
            .build();
    }
}
