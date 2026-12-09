package com.pfy.user;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;

import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.user.AuthDtos.AuthResponse;
import com.pfy.user.AuthDtos.ChangePasswordRequest;
import com.pfy.user.AuthDtos.ForgotRequest;
import com.pfy.user.AuthDtos.LoginRequest;
import com.pfy.user.AuthDtos.ResetRequest;
import com.pfy.user.AuthDtos.RegisterRequest;
import com.pfy.user.AuthDtos.UpdateProfileRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    /** Always 204, whether or not the email exists, so this cannot be used to discover accounts. */
    @PostMapping("/forgot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgot(@Valid @RequestBody ForgotRequest req) {
        auth.forgotPassword(req.email());
    }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody ResetRequest req) {
        auth.resetPassword(req.token(), req.newPassword());
    }

    @Requires
    @GetMapping("/me")
    public UserDto me(AuthUser user) {
        return auth.me(user.id());
    }

    @Requires
    @PutMapping("/me")
    public UserDto updateMe(AuthUser user, @Valid @RequestBody UpdateProfileRequest req) {
        return auth.updateProfile(user.id(), req);
    }

    @Requires
    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(AuthUser user, @Valid @RequestBody ChangePasswordRequest req) {
        auth.changePassword(user.id(), req);
    }
}
