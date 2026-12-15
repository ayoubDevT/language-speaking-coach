package com.speakingcoach;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.*;
import org.springframework.security.web.csrf.*;
@Configuration
public class SecurityConfig {
 @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
 @Bean UserDetailsService users(AccountRepository accounts) {
  return email -> accounts.findByEmail(email).map(a -> User.withUsername(a.email()).password(a.passwordHash()).roles(a.role()).build()).orElseThrow(() -> new UsernameNotFoundException("Identifiants invalides"));
 }
 @Bean AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder encoder) {
  var provider = new DaoAuthenticationProvider(users); provider.setPasswordEncoder(encoder); return new ProviderManager(provider);
 }
 @Bean SecurityContextRepository contextRepository() { return new HttpSessionSecurityContextRepository(); }
 @Bean CsrfTokenRepository csrfRepository() { return new HttpSessionCsrfTokenRepository(); }
 @Bean SecurityFilterChain security(HttpSecurity http, SecurityContextRepository contexts, CsrfTokenRepository csrf) throws Exception {
  return http.securityContext(c -> c.securityContextRepository(contexts))
   .csrf(c -> c.csrfTokenRepository(csrf))
   .authorizeHttpRequests(a -> a
    .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
    .requestMatchers("/api/health", "/api/auth/csrf", "/api/auth/register", "/api/auth/login").permitAll()
    .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/exercises").permitAll()
    .requestMatchers("/api/teacher/**").hasRole("TEACHER")
    .requestMatchers("/api/classes", "/api/classes/**", "/api/progress").hasRole("STUDENT")
    .requestMatchers("/api/analysis/**", "/api/sessions", "/api/sessions/**").hasRole("STUDENT")
    .anyRequest().authenticated())
   .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> res.sendError(401)).accessDeniedHandler((req,res,ex) -> res.sendError(403)))
   .logout(l -> l.logoutUrl("/api/auth/logout").invalidateHttpSession(true).deleteCookies("JSESSIONID").logoutSuccessHandler((req,res,auth) -> res.setStatus(204)))
   .build();
 }
}
