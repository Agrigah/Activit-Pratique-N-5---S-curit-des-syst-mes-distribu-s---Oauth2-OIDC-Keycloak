package com.atiqaessayouti.gatewayservice;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
@Configuration @EnableWebFluxSecurity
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
  @Bean ReactiveJwtDecoder jwtDecoder(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
      @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwks) {
    NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwks).build();
    decoder.setJwtValidator(validator(issuer)); return decoder;
  }
  @Bean SecurityWebFilterChain security(ServerHttpSecurity http, JwtAuthenticationConverter converter) {
    return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
      .authorizeExchange(a -> a.pathMatchers("/actuator/health").permitAll()
        .pathMatchers(HttpMethod.GET,"/api/**").hasAnyRole("USER","ADMIN")
        .pathMatchers("/api/**").hasRole("ADMIN").anyExchange().denyAll())
      .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(new ReactiveJwtAuthenticationConverterAdapter(converter))))
      .build();
  }
}
