package com.loanflow.common.config;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 테스트 전용 엔드포인트.
 * 운영 코드에는 포함되지 않으며, Security 인증 성공 여부를 검증할 때만 사용한다.
 */
@RestController
public class SecuritySmokeController {

    @GetMapping("/api/security-smoke")
    public ResponseEntity<String> smoke() {
        return ResponseEntity.ok("ok");
    }
}
