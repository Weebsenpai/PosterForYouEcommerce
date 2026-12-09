package com.pfy.review;

import java.util.Arrays;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.pfy.common.ApiException;
import com.pfy.common.PageResult;
import com.pfy.product.ProductService;
import com.pfy.security.AuthUser;
import com.pfy.security.Role;
import com.pfy.user.UserRepository;

@Service
public class ReviewService {

    private final ReviewRepository reviews;
    private final UserRepository users;
    private final ProductService products;

    public ReviewService(ReviewRepository reviews, UserRepository users, ProductService products) {
        this.reviews = reviews;
        this.users = users;
        this.products = products;
    }

    public PageResult<ReviewDto> list(long productId, Integer page, Integer limit) {
        return reviews.list(productId, PageResult.page(page), PageResult.limit(limit, 10, 50));
    }

    @Transactional
    public ReviewDto create(AuthUser user, long productId, ReviewDto.Create req) {
        products.get(productId, user); // 404 if missing / hidden
        if (!reviews.hasDeliveredPurchase(user.id(), productId)) {
            throw ApiException.forbidden("You can review a poster once your order for it has been delivered");
        }
        String name = users.findById(user.id()).orElseThrow(() -> ApiException.unauthorized("Account no longer exists")).name();
        long id;
        try {
            id = reviews.insert(productId, user.id(), name, req.rating(), req.comment().trim());
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("You have already reviewed this poster");
        }
        reviews.addToAggregate(productId, req.rating());
        products.invalidate();
        return reviews.findById(id).orElseThrow();
    }

    public static final int MAX_PHOTOS = 3;
    public static final int MAX_PHOTO_BYTES = 700_000;

    /** Attaches one photo to the caller's own review. The file type is decided from its first bytes, never from what the client claims. */
    @Transactional
    public String addPhoto(AuthUser user, long reviewId, MultipartFile file) {
        ReviewDto r = reviews.findById(reviewId).orElseThrow(() -> ApiException.notFound("Review not found"));
        if (!Long.toString(user.id()).equals(r.userId())) throw ApiException.forbidden("You can only add photos to your own review");
        if (reviews.photoCount(reviewId) >= MAX_PHOTOS) throw ApiException.conflict("A review can have up to " + MAX_PHOTOS + " photos");
        byte[] data;
        try {
            data = file.getBytes();
        } catch (java.io.IOException e) {
            throw ApiException.badRequest("Could not read the photo");
        }
        if (data.length == 0 || data.length > MAX_PHOTO_BYTES) throw ApiException.badRequest("Photo must be under " + MAX_PHOTO_BYTES / 1000 + " KB");
        String type = sniff(data);
        if (type == null) throw ApiException.badRequest("Photo must be a JPEG, PNG or WebP image");
        return Long.toString(reviews.addPhoto(reviewId, type, data));
    }

    public ReviewRepository.Photo photo(long id) {
        return reviews.photo(id).orElseThrow(() -> ApiException.notFound("Photo not found"));
    }

    static String sniff(byte[] d) {
        if (d.length > 12 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (d.length > 12 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length > 12 && Arrays.equals(Arrays.copyOfRange(d, 0, 4), new byte[] {'R', 'I', 'F', 'F'})
                && Arrays.equals(Arrays.copyOfRange(d, 8, 12), new byte[] {'W', 'E', 'B', 'P'})) return "image/webp";
        return null;
    }

    @Transactional
    public void delete(AuthUser user, long reviewId) {
        ReviewDto r = reviews.findById(reviewId).orElseThrow(() -> ApiException.notFound("Review not found"));
        if (!user.is(Role.ADMIN) && !Long.toString(user.id()).equals(r.userId())) {
            throw ApiException.forbidden("You can only delete your own review");
        }
        if (reviews.delete(reviewId)) {
            reviews.removeFromAggregate(Long.parseLong(r.productId()), r.rating());
            products.invalidate();
        }
    }
}
