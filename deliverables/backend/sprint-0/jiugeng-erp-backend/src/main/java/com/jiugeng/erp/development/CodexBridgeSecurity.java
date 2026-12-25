package com.jiugeng.erp.development;

import com.jiugeng.erp.iam.CodexDelegation;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/** Exact POST path only. A delegate is deliberately not an ERP session. */
@Configuration
@Profile("!mock")
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
class CodexBridgeSecurity {
    static final String PATH="/api/v1/development/codex/bridge";
    @Bean @Order(1)
    SecurityFilterChain codexBridge(HttpSecurity http, CodexDelegation grants) throws Exception {
        var filter = new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                    FilterChain chain) throws ServletException, IOException {
                var grant = grants.authenticate(request.getHeader("Authorization"));
                if (grant.isEmpty()) {
                    response.setStatus(401);
                    return;
                }
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    grant.get(), null, List.of(new SimpleGrantedAuthority("codex.task"))));
                chain.doFilter(request,response);
            }
        };
        return http.securityMatcher(PATH).csrf(c -> c.disable())
            .sessionManagement(m -> m.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.POST,PATH).hasAuthority("codex.task")
                .anyRequest().denyAll())
            .addFilterBefore(filter,UsernamePasswordAuthenticationFilter.class).build();
    }
}
