package com.homesos247.payment.config;

import com.homesos247.common.security.InternalTokenAuthFilter;
import com.homesos247.common.security.SecurityErrorResponseWriter;
import com.homesos247.common.security.TraceIdFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableScheduling
public class SecurityConfig {

    @Bean
    public InternalTokenAuthFilter internalTokenAuthFilter(
            @Value("${app.security.internal-service-token}") String internalToken) {
        return new InternalTokenAuthFilter(internalToken);
    }

    @Bean
    public FilterRegistrationBean<InternalTokenAuthFilter> internalTokenAuthFilterRegistration(
            InternalTokenAuthFilter internalTokenAuthFilter) {
        FilterRegistrationBean<InternalTokenAuthFilter> registration =
                new FilterRegistrationBean<>(internalTokenAuthFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<TraceIdFilter> traceIdFilterRegistration() {
        FilterRegistrationBean<TraceIdFilter> registration = new FilterRegistrationBean<>(new TraceIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            InternalTokenAuthFilter internalTokenAuthFilter) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/metrics/**",
                                "/actuator/prometheus",
                                "/internal/**",
                                // Webhook công khai qua Gateway (Gateway vẫn gắn X-Internal-Token và strip X-User-*;
                                // payment-service tự xác thực chữ ký/HMAC của provider).
                                "/api/v1/webhooks/**"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                SecurityErrorResponseWriter.writeUnauthorized(response))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                SecurityErrorResponseWriter.writeForbidden(response)))
                .addFilterBefore(internalTokenAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
