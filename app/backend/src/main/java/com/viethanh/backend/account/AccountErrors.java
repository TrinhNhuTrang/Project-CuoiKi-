package com.viethanh.backend.account;
@org.springframework.web.bind.annotation.RestControllerAdvice(assignableTypes={AccountController.class,OAuthController.class})
public class AccountErrors {
    @org.springframework.web.bind.annotation.ExceptionHandler({
        org.springframework.http.converter.HttpMessageNotReadableException.class,
        org.springframework.web.bind.MissingRequestValueException.class
    })
    public org.springframework.http.ResponseEntity<java.util.Map<String,String>> malformed() {
        return org.springframework.http.ResponseEntity.badRequest().body(java.util.Map.of("message", "Yêu cầu thiếu dữ liệu hoặc JSON không hợp lệ"));
    }
    @org.springframework.web.bind.annotation.ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public org.springframework.http.ResponseEntity<java.util.Map<String,String>> invalid(org.springframework.web.server.ResponseStatusException e){return org.springframework.http.ResponseEntity.status(e.getStatusCode()).body(java.util.Map.of("message",e.getReason()==null?"Yêu cầu chưa hoàn tất":e.getReason()));}
    @org.springframework.web.bind.annotation.ExceptionHandler(Exception.class)
    public org.springframework.http.ResponseEntity<java.util.Map<String,String>> failure(Exception e){return org.springframework.http.ResponseEntity.status(500).body(java.util.Map.of("message","Máy chủ chưa xử lý được yêu cầu. Vui lòng thử lại."));}
}
