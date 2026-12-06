package com.atiqaessayouti.inventoryservice;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
@Configuration @EnableWebSecurity
public class SecurityConfig {
  @Bean JwtAuthenticationConverter jwtConverter() {
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setPrincipalClaimName("preferred_username");
    converter.setJwtGrantedAuthoritiesConverter(jwt -> {
      Map<String,Object> realm = jwt.getClaimAsMap("realm_access");
      Collection<GrantedAuthority> result = new ArrayList<>();
      if (realm != null && realm.get("roles") instanceof Collection<?> roles) {
        for (Object role : roles) if (role instanceof String r) result.add(new SimpleGrantedAuthority("ROLE_" + r));
      }
      return result;
    });
    return converter;
  }
  private OAuth2TokenValidator<Jwt> validator(String issuer) {
    return new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer), jwt ->
      jwt.getAudience().contains("microservices-api") ? OAuth2TokenValidatorResult.success() :
      OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","Audience incorrecte",null)));
  }
  @Bean JwtDecoder jwtDecoder(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
      @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwks) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
    decoder.setJwtValidator(validator(issuer)); return decoder;
  }
  @Bean SecurityFilterChain security(HttpSecurity http, JwtAuthenticationConverter converter) throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable)
      .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll()
        .requestMatchers(HttpMethod.GET,"/api/**").hasAnyRole("USER","ADMIN")
        .requestMatchers("/api/**").hasRole("ADMIN").anyRequest().denyAll())
      .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter))).build();
  }
}
