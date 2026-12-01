package vn.rikkei.cinemabox.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateCustomerRequest(
        @NotBlank(message = "fullName không được để trống")
        @Size(min = 2, max = 80, message = "fullName phải từ 2 đến 80 ký tự")
        String fullName,
        @NotBlank(message = "email không được để trống")
        @Email(message = "email không đúng định dạng")
        @Size(max = 150, message = "email tối đa 150 ký tự")
        String email,
        @Pattern(regexp = "0[0-9]{9}", message = "phone phải gồm đúng 10 chữ số và bắt đầu bằng 0")
        String phone,
        @Pattern(regexp = "STANDARD|GOLD", message = "memberLevel chỉ nhận STANDARD hoặc GOLD")
        String memberLevel
) {
    public CreateCustomerRequest {
        fullName = fullName == null ? null : fullName.trim();
    }
}