package com.speakingcoach;
import java.util.Map;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
@RestControllerAdvice
public class ValidationErrors {
 @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
 @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
 public Map<String,String> uploadTooLarge() {return Map.of("message","Enregistrement trop volumineux (20 Mo maximum).");}
 // Never include or log rejected values: authentication DTOs contain passwords.
 @ExceptionHandler(MethodArgumentNotValidException.class)
 @ResponseStatus(HttpStatus.BAD_REQUEST)
 public Map<String,String> invalid(MethodArgumentNotValidException error) {
  return Map.of("message","Champs invalides. Vérifiez les valeurs et les limites indiquées.");
 }
}
