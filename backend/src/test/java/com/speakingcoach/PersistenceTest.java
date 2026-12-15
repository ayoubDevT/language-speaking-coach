package com.speakingcoach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@Transactional
class PersistenceTest {
 @Autowired AccountRepository accounts;
 @Autowired ExerciseRepository exercises;
 @Autowired JdbcTemplate db;
 @Test void storesAccountsAndEnforcesUniqueEmails() {
  var saved = accounts.create("Alice","persistence@example.com","test-hash","STUDENT");
  assertEquals(saved.id(),accounts.findByEmail(saved.email()).orElseThrow().id());
  assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->accounts.create("Duplicate",saved.email(),"hash","STUDENT"));
 }
 @Test void seedIsVersionedAndBilingual() {
  assertEquals(6,exercises.findAll().size());
  assertEquals(4L, db.queryForObject("SELECT COUNT(*) FROM \"flyway_schema_history\" WHERE \"success\" = true AND \"version\" IS NOT NULL",Long.class));
 }
}
