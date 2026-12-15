package com.speakingcoach;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
@Repository
public class AccountRepository {
 public record Account(long id, String name, String email, String passwordHash, String role) {}
 private final JdbcTemplate db;
 public AccountRepository(JdbcTemplate db) { this.db = db; }
 public Optional<Account> findByEmail(String email) {
  return db.query("SELECT * FROM app_user WHERE email = ?",(rs,n)->new Account(rs.getLong("id"),rs.getString("name"),rs.getString("email"),rs.getString("password_hash"),rs.getString("role")),email).stream().findFirst();
 }
 public Account create(String name, String email, String hash, String role) {
  db.update("INSERT INTO app_user(name,email,password_hash,role) VALUES (?,?,?,?)",name,email,hash,role);
  return findByEmail(email).orElseThrow();
 }
}
