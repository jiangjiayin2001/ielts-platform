package com.ielts.platform.business.writing.api;

import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.web.ApiResponse;
import com.ielts.platform.business.writing.dto.ReviseWritingReviewRequest;
import com.ielts.platform.business.writing.dto.SubmitWritingReviewRequest;
import com.ielts.platform.business.writing.dto.SubmitWritingReviewResponseDto;
import com.ielts.platform.business.writing.dto.WritingComparisonDto;
import com.ielts.platform.business.writing.dto.WritingReviewListDataDto;
import com.ielts.platform.business.writing.dto.WritingReviewStatusDataDto;
import com.ielts.platform.business.writing.service.WritingReviewService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/writing")
public class WritingReviewController {

    private final WritingReviewService writingReviewService;

    public WritingReviewController(WritingReviewService writingReviewService) {
        this.writingReviewService = writingReviewService;
    }

    @PostMapping("/reviews")
    public ResponseEntity<ApiResponse<SubmitWritingReviewResponseDto>> submitReview(
            @RequestBody SubmitWritingReviewRequest request,
            HttpServletRequest httpRequest
    ) {
        WritingReviewService.SubmitOutcome outcome =
                writingReviewService.submit(request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(outcome.created() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(outcome.response()));
    }

    @GetMapping("/reviews/{id}")
    public ResponseEntity<ApiResponse<WritingReviewStatusDataDto>> getReview(
            @PathVariable("id") String id
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(writingReviewService.getReview(id)));
    }

    @GetMapping("/reviews")
    public ResponseEntity<ApiResponse<WritingReviewListDataDto>> listReviews(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(writingReviewService.list(limit)));
    }

    @PostMapping("/reviews/{id}/revise")
    public ResponseEntity<ApiResponse<SubmitWritingReviewResponseDto>> reviseReview(
            @PathVariable("id") String id,
            @RequestBody ReviseWritingReviewRequest request,
            HttpServletRequest httpRequest
    ) {
        WritingReviewService.SubmitOutcome outcome =
                writingReviewService.revise(id, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(outcome.created() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(outcome.response()));
    }

    @GetMapping("/reviews/{id}/comparison")
    public ResponseEntity<ApiResponse<WritingComparisonDto>> getComparison(
            @PathVariable("id") String id
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(writingReviewService.comparison(id)));
    }
}
