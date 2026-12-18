package uz.testgenerator.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class RegisterForm {

    @NotBlank(message = "Ismingizni kiriting.")
    @Size(max = 150, message = "Ism juda uzun.")
    private String fullName;

    @NotBlank(message = "Emailni kiriting.")
    @Email(message = "Email noto‘g‘ri ko‘rinishda.")
    @Size(max = 255, message = "Email juda uzun.")
    private String email;

    @NotBlank(message = "Parolni kiriting.")
    @Size(min = 8, max = 72, message = "Parol kamida 8 belgidan iborat bo‘lsin.")
    private String password;

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
