package com.loanflow.loan.controller;

import com.loanflow.loan.dto.LoanApplicationRequest;
import com.loanflow.loan.dto.LoanApplicationResponse;
import com.loanflow.loan.dto.LoanReviewResultRequest;
import com.loanflow.loan.service.LoanApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "LoanApplication", description = "대출 신청 등록·조회·취소·심사 시작·심사 결과 API")
public class LoanApplicationController {

    private final LoanApplicationService loanApplicationService;

    public LoanApplicationController(LoanApplicationService loanApplicationService) {
        this.loanApplicationService = loanApplicationService;
    }

    @PostMapping("/loan-applications")
    @Operation(summary = "대출 신청 등록", description = "대출 신청을 SUBMITTED 상태로 등록합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "등록 성공",
                    content = @Content(schema = @Schema(implementation = LoanApplicationResponse.class))),
            @ApiResponse(responseCode = "400", description = "요청 값 검증 실패"),
            @ApiResponse(responseCode = "401", description = "인증 실패"),
            @ApiResponse(responseCode = "404", description = "고객을 찾을 수 없음")
    })
    public ResponseEntity<LoanApplicationResponse> registerApplication(
            @Valid @RequestBody LoanApplicationRequest request) {
        LoanApplicationResponse response = loanApplicationService.registerApplication(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/loan-applications/{applicationId}")
    @Operation(summary = "대출 신청 단건 조회", description = "신청 ID로 대출 신청을 조회합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공",
                    content = @Content(schema = @Schema(implementation = LoanApplicationResponse.class))),
            @ApiResponse(responseCode = "401", description = "인증 실패"),
            @ApiResponse(responseCode = "404", description = "신청을 찾을 수 없음")
    })
    public LoanApplicationResponse getApplication(@PathVariable Long applicationId) {
        return loanApplicationService.getApplication(applicationId);
    }

    @GetMapping("/customers/{customerId}/loan-applications")
    @Operation(summary = "고객별 대출 신청 목록 조회", description = "고객의 대출 신청 목록을 반환합니다. 없으면 빈 배열입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공",
                    content = @Content(array = @ArraySchema(
                            schema = @Schema(implementation = LoanApplicationResponse.class)))),
            @ApiResponse(responseCode = "401", description = "인증 실패"),
            @ApiResponse(responseCode = "404", description = "고객을 찾을 수 없음")
    })
    public List<LoanApplicationResponse> getCustomerApplications(@PathVariable Long customerId) {
        return loanApplicationService.getCustomerApplications(customerId);
    }

    @DeleteMapping("/loan-applications/{applicationId}")
    @Operation(summary = "대출 신청 취소", description = "SUBMITTED 상태의 신청만 취소할 수 있습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "취소 성공",
                    content = @Content(schema = @Schema(implementation = LoanApplicationResponse.class))),
            @ApiResponse(responseCode = "401", description = "인증 실패"),
            @ApiResponse(responseCode = "404", description = "신청을 찾을 수 없음"),
            @ApiResponse(responseCode = "409", description = "취소할 수 없는 상태")
    })
    public LoanApplicationResponse cancelApplication(@PathVariable Long applicationId) {
        return loanApplicationService.cancelApplication(applicationId);
    }

    @PostMapping("/loan-applications/{applicationId}/review")
    @Operation(summary = "대출 심사 시작",
            description = "SUBMITTED 또는 SUPPLEMENT_REQUESTED 상태의 신청을 UNDER_REVIEW로 변경합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "심사 시작 성공",
                    content = @Content(schema = @Schema(implementation = LoanApplicationResponse.class))),
            @ApiResponse(responseCode = "401", description = "인증 실패"),
            @ApiResponse(responseCode = "404", description = "신청을 찾을 수 없음"),
            @ApiResponse(responseCode = "409", description = "심사를 시작할 수 없는 상태")
    })
    public LoanApplicationResponse startReview(@PathVariable Long applicationId) {
        return loanApplicationService.startReview(applicationId);
    }

    @PostMapping("/loan-applications/{applicationId}/result")
    @Operation(summary = "대출 심사 결과 등록",
            description = "UNDER_REVIEW 상태의 신청에 APPROVED, REJECTED, SUPPLEMENT_REQUESTED 결과를 등록합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "결과 등록 성공",
                    content = @Content(schema = @Schema(implementation = LoanApplicationResponse.class))),
            @ApiResponse(responseCode = "400", description = "요청 값 검증 실패"),
            @ApiResponse(responseCode = "401", description = "인증 실패"),
            @ApiResponse(responseCode = "404", description = "신청을 찾을 수 없음"),
            @ApiResponse(responseCode = "409", description = "결과를 등록할 수 없는 상태")
    })
    public LoanApplicationResponse submitReviewResult(
            @PathVariable Long applicationId,
            @Valid @RequestBody LoanReviewResultRequest request) {
        return loanApplicationService.submitReviewResult(applicationId, request);
    }
}
