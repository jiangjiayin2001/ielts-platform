package com.ielts.platform.business.vocabulary.api;

import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyNotebookDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyProgressDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyTodayDataDto;
import com.ielts.platform.business.vocabulary.service.VocabularyService;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Student vocabulary endpoints (T33). Access is restricted to ROLE_STUDENT by
 * {@code SecurityPaths.VOCABULARY_PREFIX} and again in {@link VocabularyService} (defense in
 * depth). No endpoint accepts a learner id: ownership always comes from the access token.
 */
@RestController
@RequestMapping("/api/v1/vocabulary")
public class VocabularyController {

    private final VocabularyService vocabularyService;

    public VocabularyController(VocabularyService vocabularyService) {
        this.vocabularyService = vocabularyService;
    }

    @GetMapping("/today")
    public ResponseEntity<ApiResponse<VocabularyTodayDataDto>> getToday(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getToday(limit)));
    }

    @PostMapping("/{wordId}/review")
    public ResponseEntity<ApiResponse<VocabularyReviewDataDto>> reviewWord(
            @PathVariable("wordId") String wordId,
            @Valid @RequestBody VocabularyReviewRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.reviewWord(wordId, request)));
    }

    @GetMapping("/progress")
    public ResponseEntity<ApiResponse<VocabularyProgressDataDto>> getProgress() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getProgress()));
    }

    @PostMapping("/favorites")
    public ResponseEntity<ApiResponse<VocabularyFavoriteDto>> addFavorite(
            @Valid @RequestBody VocabularyFavoriteRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.addFavorite(request)));
    }

    @DeleteMapping("/favorites/{wordId}")
    public ResponseEntity<Void> removeFavorite(@PathVariable("wordId") String wordId) {
        vocabularyService.removeFavorite(wordId);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @GetMapping("/favorites")
    public ResponseEntity<ApiResponse<VocabularyFavoriteListDataDto>> listFavorites(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getFavorites(limit)));
    }

    @GetMapping("/notebook")
    public ResponseEntity<ApiResponse<VocabularyNotebookDataDto>> getNotebook(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(vocabularyService.getNotebook(limit)));
    }
}
