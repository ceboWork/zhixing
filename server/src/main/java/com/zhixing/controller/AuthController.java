package com.zhixing.controller;

import com.zhixing.common.R;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.security.UserContext;
import com.zhixing.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public R<Vo.Auth> register(@Valid @RequestBody Req.Register req) {
        return R.ok(authService.register(req));
    }

    @PostMapping("/login")
    public R<Vo.Auth> login(@RequestBody Req.Login req) {
        return R.ok(authService.login(req));
    }

    @GetMapping("/me")
    public R<Vo.Auth> me() {
        return R.ok(authService.me());
    }

    @PostMapping("/password")
    public R<Void> changePassword(@RequestBody Req.Password req) {
        authService.changePassword(UserContext.requireUserId(), req.getOldPassword(), req.getNewPassword());
        return R.ok();
    }
}
