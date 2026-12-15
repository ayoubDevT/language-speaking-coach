package com.speakingcoach;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.authentication.*;
import org.springframework.security.core.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.csrf.*;
import java.util.Locale;
@RestController
@RequestMapping("/api/auth")
public class AuthController {
 public record Registration(@NotBlank @Size(max=100) String name, @NotBlank @Email @Size(max=254) String email, @NotNull @Size(min=12,max=72) String password) {}
 public record Login(@NotBlank @Size(max=254) String email, @NotBlank @Size(max=72) String password, @Pattern(regexp="STUDENT|TEACHER") String role) {}
 public record Profile(long id,String name,String email,String role) {}
 private final AccountRepository accounts; private final PasswordEncoder encoder; private final AuthenticationManager manager; private final SecurityContextRepository contexts; private final CsrfTokenRepository csrf;
 public AuthController(AccountRepository accounts, PasswordEncoder encoder, AuthenticationManager manager, SecurityContextRepository contexts, CsrfTokenRepository csrf) {
  this.accounts=accounts;this.encoder=encoder;this.manager=manager;this.contexts=contexts;this.csrf=csrf;
 }
 static String normalize(String email) { return email.strip().toLowerCase(Locale.ROOT); }
 static Profile profile(AccountRepository.Account a) { return new Profile(a.id(),a.name(),a.email(),a.role()); }
 @GetMapping("/csrf") public CsrfToken csrf(CsrfToken token) { return token; }
 @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
 public Profile register(@Valid @RequestBody Registration input) {
  if(input.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Mot de passe trop long (72 octets maximum).");
  try {return profile(accounts.create(input.name().strip(),normalize(input.email()),encoder.encode(input.password()),"STUDENT"));}
  catch(org.springframework.dao.DuplicateKeyException e) {throw new ResponseStatusException(HttpStatus.CONFLICT,"Adresse déjà utilisée.");}
 }
 @PostMapping("/login") public Profile login(@Valid @RequestBody Login input, HttpServletRequest request,HttpServletResponse response) {
  if(input.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  Authentication auth;
  try { auth=manager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(normalize(input.email()),input.password())); }
  catch(AuthenticationException e) {throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Identifiants invalides.");}
  var account=accounts.findByEmail(auth.getName()).orElseThrow();
  if(input.role()!=null && !input.role().equals(account.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Ce compte ne correspond pas à l’espace choisi.");
  new ChangeSessionIdAuthenticationStrategy().onAuthentication(auth,request,response);
  var context=SecurityContextHolder.createEmptyContext();context.setAuthentication(auth);SecurityContextHolder.setContext(context);contexts.saveContext(context,request,response);
  csrf.saveToken(null,request,response);
  return profile(account);
 }
 @GetMapping("/me") public Profile me(Authentication auth) {return profile(accounts.findByEmail(auth.getName()).orElseThrow());}
}
