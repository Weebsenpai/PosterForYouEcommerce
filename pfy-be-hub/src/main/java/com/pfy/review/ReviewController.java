package com.pfy.review;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.common.PageResult;
import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class ReviewController {

    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/products/{productId}/reviews")
    public PageResult<ReviewDto> list(@PathVariable long productId, @RequestParam(required = false) Integer page,
                                      @RequestParam(required = false) Integer limit) {
        return reviews.list(productId, page, limit);
    }

    @Requires({Role.BUYER})
    @PostMapping("/products/{productId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewDto create(AuthUser user, @PathVariable long productId, @Valid @RequestBody ReviewDto.Create req) {
        return reviews.create(user, productId, req);
    }

    @Requires({Role.BUYER})
    @PostMapping(value = "/reviews/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public java.util.Map<String, String> addPhoto(AuthUser user, @PathVariable long id, @RequestParam("file") MultipartFile file) {
        return java.util.Map.of("id", reviews.addPhoto(user, id, file));
    }

    /** Public: the photos are shown on the poster page. Stored bytes are served with their sniffed type and nosniff. */
    @GetMapping("/review-photos/{id}")
    public ResponseEntity<byte[]> photo(@PathVariable long id) {
        ReviewRepository.Photo p = reviews.photo(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(p.contentType()))
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(30)).cachePublic().immutable()).body(p.data());
    }

    @Requires
    @DeleteMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(AuthUser user, @PathVariable long id) {
        reviews.delete(user, id);
    }
}
